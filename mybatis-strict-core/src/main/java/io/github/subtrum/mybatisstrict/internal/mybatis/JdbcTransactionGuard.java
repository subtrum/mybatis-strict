package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.apache.ibatis.transaction.TransactionException;

final class JdbcTransactionGuard implements TransactionGuard {
    @Override
    public void requireActive(DataSource source, Connection connection) throws SQLException {
        if (connection.getAutoCommit()) {
            throw new TransactionException("Writes require a caller-managed transaction; autoCommit is enabled");
        }
    }
}
