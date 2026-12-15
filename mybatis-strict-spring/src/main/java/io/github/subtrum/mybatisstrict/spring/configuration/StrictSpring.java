package io.github.subtrum.mybatisstrict.spring.configuration;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.mapper.EntityMapper;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spring.transaction.SpringTransactionGuard;
import java.util.Set;
import org.apache.ibatis.session.SqlSessionFactory;

/**
 * Programmatic registration entry point for plain Spring applications (without Spring Boot
 * auto-configuration). Installs {@link SpringTransactionGuard} and executes final startup
 * validation.
 */
public final class StrictSpring {
    private static final SpringTransactionGuard TRANSACTION_GUARD = new SpringTransactionGuard();

    private StrictSpring() {}

    /**
     * Registers all mappers on {@code factory} with Spring JDBC transaction enforcement and validates
     * contracts.
     *
     * @param factory the target MyBatis {@link SqlSessionFactory}
     * @param generator the ID generator used for {@code IdStrategy.SNOWFLAKE} entities
     */
    public static void register(SqlSessionFactory factory, IdGenerator generator) {
        var configuration = factory.getConfiguration();
        var registeredMappers = configuration.getMapperRegistry().getMappers();
        Set<Class<?>> baseMappers = Set.of(IdMapper.class, PartitionMapper.class, EntityMapper.class);
        Class<?>[] mappers = registeredMappers.stream()
                .filter(mapper -> !baseMappers.contains(mapper))
                .toArray(Class<?>[]::new);
        StrictMybatis.register(configuration, generator, TRANSACTION_GUARD, mappers);
        StrictMybatis.validate(configuration);
    }
}
