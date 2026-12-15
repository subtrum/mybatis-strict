package io.github.subtrum.mybatisstrict.spi;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * SPI verifying that write operations execute inside an active transaction rather than JDBC
 * auto-commit mode.
 */
public interface TransactionGuard {
    /**
     * Asserts that an active transaction covers the given data source and JDBC connection.
     *
     * @param dataSource active MyBatis environment data source, if available
     * @param connection active JDBC connection used by the executor
     * @throws SQLException if checking JDBC transaction state fails
     */
    void requireActive(DataSource dataSource, Connection connection) throws SQLException;
}
