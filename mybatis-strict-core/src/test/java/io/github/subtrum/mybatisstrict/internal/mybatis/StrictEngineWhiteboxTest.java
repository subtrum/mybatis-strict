package io.github.subtrum.mybatisstrict.internal.mybatis;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;

class StrictEngineWhiteboxTest {
    @Test
    void rejectsDuplicateStrictInterceptorInstallation() {
        var dataSource = new UnpooledDataSource(
                "org.h2.Driver", "jdbc:h2:mem:strict_whitebox;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), dataSource));
        StrictMybatis.register(configuration);
        configuration.addInterceptor(
                new StrictInterceptor(configuration, new SnowflakeIdGenerator(2), new JdbcTransactionGuard()));
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(configuration));
    }

    @Test
    void rejectsMismatchedIdGeneratorOnDuplicateRegistration() {
        var dataSource = new UnpooledDataSource(
                "org.h2.Driver",
                "jdbc:h2:mem:strict_whitebox_idgen;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                "");
        var configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), dataSource));
        var first = new SnowflakeIdGenerator(1);
        var second = new SnowflakeIdGenerator(2);
        StrictMybatis.register(configuration, first);
        assertDoesNotThrow(() -> StrictMybatis.register(configuration, first));
        assertThrows(IllegalArgumentException.class, () -> StrictMybatis.register(configuration, second));
    }

    @Test
    void reusesInstalledGeneratorOnDefaultDuplicateRegistration() {
        var dataSource = new UnpooledDataSource(
                "org.h2.Driver", "jdbc:h2:mem:strict_whitebox_lazy;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), dataSource));
        assertDoesNotThrow(() -> StrictMybatis.register(configuration));
        assertDoesNotThrow(() -> StrictMybatis.register(configuration));
    }
}
