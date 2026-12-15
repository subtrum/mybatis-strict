package io.github.subtrum.mybatisstrict;

import io.github.subtrum.mybatisstrict.internal.mybatis.StrictEngine;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import org.apache.ibatis.session.Configuration;

/**
 * Bootstrap entry point for {@code mybatis-strict}.
 *
 * <p>Registers local Mapper contracts and installs the strict execution engine; call
 * {@link #validate(Configuration)} after loading all Mapper XML and before opening sessions.
 */
public final class StrictMybatis {
    private StrictMybatis() {}

    /**
     * Registers local mapper interfaces using the default {@link io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator}
     * and native JDBC transaction guard.
     *
     * @param configuration MyBatis configuration instance
     * @param mappers mapper interfaces to register
     */
    public static void register(Configuration configuration, Class<?>... mappers) {
        StrictEngine.registerWithDefaultGenerator(configuration, mappers);
    }

    /**
     * Registers local mapper interfaces using a custom {@link IdGenerator} and the native JDBC
     * transaction guard.
     *
     * @param configuration MyBatis configuration instance
     * @param generator ID generator used for framework inserts
     * @param mappers mapper interfaces to register
     */
    public static void register(Configuration configuration, IdGenerator generator, Class<?>... mappers) {
        StrictEngine.register(configuration, generator, StrictEngine.defaultTransactionGuard(), mappers);
    }

    /**
     * Registers local mapper interfaces using custom {@link IdGenerator} and {@link TransactionGuard}
     * SPI implementations.
     *
     * @param configuration MyBatis configuration instance
     * @param generator ID generator used for framework inserts
     * @param guard transaction guard enforcing active transactions on write operations
     * @param mappers mapper interfaces to register
     */
    public static void register(
            Configuration configuration, IdGenerator generator, TransactionGuard guard, Class<?>... mappers) {
        StrictEngine.register(configuration, generator, guard, mappers);
    }

    /**
     * Runs final startup validation for all registered mappers, XML statement bindings, and live
     * database schema compatibility.
     *
     * @param configuration MyBatis configuration instance
     */
    public static void validate(Configuration configuration) {
        StrictEngine.validate(configuration);
    }
}
