package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadataResolver;
import io.github.subtrum.mybatisstrict.internal.sql.SqlRenderer;
import io.github.subtrum.mybatisstrict.internal.validation.BoundaryValidator;
import io.github.subtrum.mybatisstrict.internal.validation.ReadResultValidator;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.session.Configuration;

/** Runtime state and metadata registry owned by one MyBatis Configuration. */
final class StrictContext {
    private static final Log LOG = LogFactory.getLog(StrictContext.class);

    private final Configuration configuration;
    private final EntityMetadataResolver metadata;
    private final Dialect dialect;
    private final SqlRenderer renderer;
    private final ResultMappings results;
    private final BoundaryValidator boundaryValidator;
    private final ReadResultValidator readResults;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Map<String, Method> xmlMethods = new ConcurrentHashMap<>();
    private final Map<String, Class<?>> declaredPageTypes = new ConcurrentHashMap<>();
    private final Map<String, Class<?>> statementPageTypes = new ConcurrentHashMap<>();
    private final Set<Class<?>> registered = ConcurrentHashMap.newKeySet();
    private final Map<Class<?>, EntityMetadata> validatedEntities = new ConcurrentHashMap<>();
    private final IdGenerator generator;
    private final TransactionGuard transactions;

    StrictContext(Configuration configuration, Dialect dialect, IdGenerator generator, TransactionGuard transactions) {
        this.configuration = configuration;
        this.dialect = dialect;
        this.generator = generator;
        this.transactions = transactions;
        this.metadata = new EntityMetadataResolver(configuration.isMapUnderscoreToCamelCase());
        this.renderer = new SqlRenderer(dialect);
        this.results = new ResultMappings(configuration);
        this.boundaryValidator = new BoundaryValidator(configuration);
        this.readResults = new ReadResultValidator(configuration);
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format(
                    "Initialized mybatis-strict runtime: dialect=%s, executor=%s, transactionGuard=%s, idGenerator=%s",
                    dialect.getClass().getSimpleName(),
                    configuration.getDefaultExecutorType(),
                    transactions.getClass().getSimpleName(),
                    generator.getClass().getName()));
        }
    }

    Configuration getConfiguration() {
        return configuration;
    }

    Dialect getDialect() {
        return dialect;
    }

    SqlRenderer getRenderer() {
        return renderer;
    }

    ResultMappings getResults() {
        return results;
    }

    BoundaryValidator getBoundaryValidator() {
        return boundaryValidator;
    }

    ReadResultValidator getReadResults() {
        return readResults;
    }

    IdGenerator getGenerator() {
        return generator;
    }

    TransactionGuard getTransactions() {
        return transactions;
    }

    Entry getEntry(String statementId) {
        return entries.get(statementId);
    }

    boolean hasEntry(String statementId) {
        return entries.containsKey(statementId);
    }

    void recordEntry(String statementId, Entry entry) {
        entries.put(statementId, entry);
    }

    int getEntryCount() {
        return entries.size();
    }

    Method getXmlMethod(String statementId) {
        return xmlMethods.get(statementId);
    }

    void recordXmlMethod(String statementId, Method method) {
        xmlMethods.putIfAbsent(statementId, method);
    }

    void recordDeclaredPageType(Class<?> mapper, Method method, Class<?> elementType) {
        declaredPageTypes.put(mapper.getName() + "." + method.getName(), elementType);
    }

    Class<?> getDeclaredPageType(Class<?> mapper, Method method) {
        return declaredPageTypes.get(mapper.getName() + "." + method.getName());
    }

    void bindStatementPageType(String statementId, Class<?> elementType) {
        Class<?> previous = statementPageTypes.putIfAbsent(statementId, elementType);
        if (previous != null && previous != elementType) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(
                    "Conflicting Page result types for inherited statement: " + statementId);
        }
    }

    Class<?> getPageType(String statementId) {
        return statementPageTypes.get(statementId);
    }

    boolean markRegistered(Class<?> mapper) {
        return registered.add(mapper);
    }

    Set<Class<?>> getRegisteredMappers() {
        return registered;
    }

    Collection<EntityMetadata> getValidatedEntities() {
        return validatedEntities.values();
    }

    EntityMetadata validateEntity(Class<?> type) {
        EntityMetadata existing = validatedEntities.get(type);
        if (existing != null) {
            return existing;
        }
        EntityMetadata meta = metadata.resolve(type);
        EntityAccessValidator.validate(configuration, meta);
        validatedEntities.put(type, meta);
        return meta;
    }

    static final class Entry {
        private final EntityMetadata entity;
        private final FrameworkOperation operation;
        private final Method method;

        Entry(EntityMetadata entity, FrameworkOperation operation, Method method) {
            this.entity = entity;
            this.operation = operation;
            this.method = method;
        }

        EntityMetadata getEntity() {
            return entity;
        }

        FrameworkOperation getOperation() {
            return operation;
        }

        Method getMethod() {
            return method;
        }
    }
}
