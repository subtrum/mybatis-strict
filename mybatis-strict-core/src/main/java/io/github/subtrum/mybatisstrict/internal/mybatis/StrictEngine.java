package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.validation.StartupErrors;
import io.github.subtrum.mybatisstrict.mapper.EntityMapper;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ExecutorType;

/**
 * Sole public entry point of the {@code internal.mybatis} engine, called by
 * {@link io.github.subtrum.mybatisstrict.StrictMybatis}.
 */
public final class StrictEngine {
    private StrictEngine() {}

    public static TransactionGuard defaultTransactionGuard() {
        return new JdbcTransactionGuard();
    }

    public static synchronized void registerWithDefaultGenerator(Configuration configuration, Class<?>... mappers) {
        checkConfiguration(configuration);
        if (mappers == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("mappers must not be null");
        }
        StrictInterceptor interceptor = interceptor(configuration);
        if (interceptor == null) {
            register(configuration, new SnowflakeIdGenerator(), defaultTransactionGuard(), mappers);
            return;
        }
        TransactionGuard guard = defaultTransactionGuard();
        if (!interceptor.usesTransactionGuard(guard.getClass())) {
            throw StrictErrorCode.MS_B_0003.illegalArgument("TransactionGuard does not match the installed runtime: "
                    + guard.getClass().getName());
        }
        registerMappers(interceptor, mappers);
    }

    public static synchronized void register(
            Configuration configuration, IdGenerator generator, TransactionGuard guard, Class<?>... mappers) {
        checkConfiguration(configuration);
        if (generator == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("generator must not be null");
        }
        if (guard == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("transactionGuard must not be null");
        }
        if (mappers == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("mappers must not be null");
        }
        StrictInterceptor interceptor = interceptor(configuration);
        if (interceptor == null) {
            interceptor = new StrictInterceptor(configuration, generator, guard);
            configuration.setReturnInstanceForEmptyRow(true);
            configuration.setCallSettersOnNulls(true);
            configuration.addInterceptor(interceptor);
        } else {
            if (!interceptor.usesIdGenerator(generator)) {
                throw StrictErrorCode.MS_B_0003.illegalArgument("IdGenerator does not match the installed runtime: "
                        + generator.getClass().getName());
            }
            if (!interceptor.usesTransactionGuard(guard.getClass())) {
                throw StrictErrorCode.MS_B_0003.illegalArgument(
                        "TransactionGuard does not match the installed runtime: "
                                + guard.getClass().getName());
            }
        }
        registerMappers(interceptor, mappers);
    }

    private static void registerMappers(StrictInterceptor target, Class<?>... mappers) {
        StartupErrors errors = new StartupErrors();
        for (Class<?> mapper : mappers) {
            if (mapper == null) {
                errors.fail("Mapper null", StrictErrorCode.MS_B_0011.illegalArgument("mapper must not be null"));
                continue;
            }
            errors.check("Mapper " + mapper.getName(), () -> target.registerMapper(mapper));
        }
        errors.throwIfAny();
    }

    public static synchronized void validate(Configuration configuration) {
        checkConfiguration(configuration);
        StrictInterceptor interceptor = interceptor(configuration);
        if (interceptor == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("Register mybatis-strict before final validation");
        }
        if (!configuration.isReturnInstanceForEmptyRow() || !configuration.isCallSettersOnNulls()) {
            throw StrictErrorCode.MS_B_0002.illegalArgument(
                    "returnInstanceForEmptyRow and callSettersOnNulls must remain enabled");
        }
        StartupErrors errors = new StartupErrors();
        var registeredMappers = configuration.getMapperRegistry().getMappers();
        List<Class<?>> mappers = registeredMappers.stream()
                .filter(StrictEngine::isBusinessMapper)
                .sorted(Comparator.comparing(Class::getName))
                .collect(Collectors.toList());
        for (Class<?> mapper : mappers) {
            errors.check("Mapper " + mapper.getName(), () -> interceptor.registerMapper(mapper));
        }
        interceptor.validate(errors);
        errors.throwIfAny();
    }

    private static boolean isBusinessMapper(Class<?> mapper) {
        return mapper != IdMapper.class && mapper != PartitionMapper.class && mapper != EntityMapper.class;
    }

    private static void checkConfiguration(Configuration configuration) {
        if (configuration == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("configuration must not be null");
        }
        if (configuration.getEnvironment() == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("MyBatis Environment must not be null");
        }
        if (configuration.getEnvironment().getDataSource() == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("MyBatis DataSource must not be null");
        }
        if (configuration.getDefaultExecutorType() == ExecutorType.BATCH) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("ExecutorType.BATCH is not supported");
        }
        if (strictInterceptors(configuration).size() > 1) {
            throw StrictErrorCode.MS_B_0002.illegalArgument(
                    "Only one StrictInterceptor may be installed per Configuration");
        }
    }

    private static StrictInterceptor interceptor(Configuration configuration) {
        List<StrictInterceptor> interceptors = strictInterceptors(configuration);
        if (interceptors.isEmpty()) {
            return null;
        }
        return interceptors.get(0);
    }

    private static List<StrictInterceptor> strictInterceptors(Configuration configuration) {
        return configuration.getInterceptors().stream()
                .filter(StrictInterceptor.class::isInstance)
                .map(StrictInterceptor.class::cast)
                .collect(Collectors.toList());
    }
}
