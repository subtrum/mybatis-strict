package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.dialect.DialectResolver;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.validation.SchemaValidator;
import io.github.subtrum.mybatisstrict.internal.validation.StartupErrors;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import io.github.subtrum.mybatisstrict.wrapper.ExpectedUpdate;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.apache.ibatis.binding.MapperMethod.ParamMap;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

@Intercepts({
    @Signature(
            type = Executor.class,
            method = "update",
            args = {MappedStatement.class, Object.class}),
    @Signature(
            type = Executor.class,
            method = "query",
            args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
    @Signature(
            type = Executor.class,
            method = "queryCursor",
            args = {MappedStatement.class, Object.class, RowBounds.class})
})
final class StrictInterceptor implements Interceptor {
    private static final Log LOG = LogFactory.getLog(StrictInterceptor.class);

    private final StrictContext context;
    private final MapperContractRegistrar registrar;
    private final XmlBindingValidator xmlValidator;
    private final InsertExecutor inserts;
    private final SelectExecutor selects;
    private final UpdateExecutor updates;
    private final KeyExecutor keys;
    private final XmlPageExecutor xmlPages;
    private final WriteTransactionCheck writeTransactions;

    StrictInterceptor(Configuration configuration, IdGenerator generator, TransactionGuard transactions) {
        try (Connection connection =
                configuration.getEnvironment().getDataSource().getConnection()) {
            context = new StrictContext(configuration, DialectResolver.detect(connection), generator, transactions);
        } catch (SQLException e) {
            throw StrictErrorCode.MS_B_0004.illegalState("Cannot identify target database", e);
        }
        registrar = new MapperContractRegistrar(context);
        xmlValidator = new XmlBindingValidator(context);
        inserts = new InsertExecutor(context);
        selects = new SelectExecutor(context);
        updates = new UpdateExecutor(context);
        keys = new KeyExecutor(context);
        xmlPages = new XmlPageExecutor(context);
        writeTransactions = new WriteTransactionCheck(context);
    }

    void registerMapper(Class<?> mapper) {
        registrar.register(mapper);
        if (context.markRegistered(mapper) && LOG.isDebugEnabled()) {
            LOG.debug("Registered Mapper contract: " + mapper.getName());
        }
    }

    void validate(StartupErrors errors) {
        xmlValidator.validate(context.getRegisteredMappers(), errors);
        SchemaValidator.validate(
                context.getConfiguration(), context.getDialect(), context.getValidatedEntities(), errors);
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format(
                    "Validated mybatis-strict mappings: mappers=%s, frameworkStatements=%s",
                    context.getRegisteredMappers().size(), context.getEntryCount()));
        }
    }

    boolean usesTransactionGuard(Class<? extends TransactionGuard> type) {
        return context.getTransactions().getClass() == type;
    }

    boolean usesIdGenerator(IdGenerator generator) {
        return context.getGenerator() == generator;
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        MappedStatement statement = (MappedStatement) invocation.getArgs()[0];
        Object parameter = invocation.getArgs()[1];
        Executor executor = (Executor) invocation.getTarget();
        var entry = context.getEntry(statement.getId());
        Method method = resolveMethod(statement.getId(), entry);
        if (method != null) {
            context.getBoundaryValidator().validate(method, parameter);
        }
        writeTransactions.execute(statement, executor);
        // Validate cursor calls above, then let MyBatis manage cursor creation and lifecycle.
        if (invocation.getMethod().getName().equals("queryCursor")) {
            return invocation.proceed();
        }
        if (entry != null) {
            Object argument = unwrapCollection(parameter);
            return executeFramework(executor, statement, argument, entry, statement.getId());
        }
        if (method != null && method.getReturnType() == Page.class) {
            return xmlPages.execute(executor, statement, parameter);
        }
        return invocation.proceed();
    }

    private Method resolveMethod(String statementId, StrictContext.Entry entry) {
        if (entry == null) {
            return context.getXmlMethod(statementId);
        }
        return entry.getMethod();
    }

    private static Object unwrapCollection(Object parameter) {
        // MyBatis wraps a lone List or Set in ParamMap. The generated statements use the
        // original argument and bind SQL values separately through BoundSql.
        if (parameter instanceof ParamMap<?> map && map.containsKey(MybatisConstants.PARAM_COLLECTION)) {
            return map.get(MybatisConstants.PARAM_COLLECTION);
        }
        return parameter;
    }

    private Object executeFramework(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            StrictContext.Entry entry,
            String mapperMethod)
            throws SQLException {
        FrameworkOperation op = entry.getOperation();
        EntityMetadata meta = entry.getEntity();
        return switch (op) {
            case INSERT_LIST_SPLIT, SELECT_BY_IDS_SPLIT, DELETE_BY_IDS_SPLIT ->
                SplitExecutor.execute(
                        context, executor, statement, parameter, entry, mapperMethod, this::executeFramework);
            case INSERT -> inserts.execute(executor, statement, parameter, meta, List.of(parameter), mapperMethod);
            case INSERT_LIST_MAX_200 ->
                inserts.execute(executor, statement, parameter, meta, (List<?>) parameter, mapperMethod);
            case UPDATE_BY -> updates.execute(executor, statement, meta, (ExpectedUpdate<?>) parameter, mapperMethod);
            case SELECT_BY_ID, SELECT_REQUIRED_BY_ID, DELETE_BY_ID, SELECT_BY_IDS_MAX_200, DELETE_BY_IDS_MAX_200 ->
                executeKeyOperation(executor, statement, parameter, meta, op, mapperMethod);
            case SELECT_REQUIRED_ONE_BY -> selects.executeRequired(executor, statement, meta, parameter, mapperMethod);
            case SELECT_ONE_BY, SELECT_LIST_BY, SELECT_PAGE_BY, EXISTS_BY, COUNT_BY ->
                selects.execute(executor, statement, meta, parameter, mapperMethod);
        };
    }

    private Object executeKeyOperation(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            FrameworkOperation op,
            String mapperMethod)
            throws SQLException {
        KeyArguments args = KeyArguments.from(op, meta, parameter);
        return switch (op) {
            case SELECT_BY_ID -> keys.selectOptionalByKey(executor, statement, parameter, meta, args, mapperMethod);
            case SELECT_BY_IDS_MAX_200 -> keys.selectByKeys(executor, statement, parameter, meta, args, mapperMethod);
            case SELECT_REQUIRED_BY_ID ->
                keys.selectRequiredByKey(executor, statement, parameter, meta, args, mapperMethod);
            case DELETE_BY_ID, DELETE_BY_IDS_MAX_200 ->
                keys.deleteByKeys(executor, statement, parameter, meta, args, mapperMethod);
            default -> throw StrictErrorCode.MS_R_0009.illegalState("Unexpected key operation: " + op);
        };
    }
}
