package io.github.subtrum.mybatisstrict.spring.transaction;

import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.apache.ibatis.transaction.TransactionException;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Stateless {@link TransactionGuard} implementation that verifies a write connection participates in
 * an active caller-managed Spring local JDBC transaction bound to the target {@link DataSource}.
 */
public final class SpringTransactionGuard implements TransactionGuard {
    /** Creates a new Spring JDBC transaction guard. */
    public SpringTransactionGuard() {}

    @Override
    public void requireActive(DataSource source, Connection connection) throws SQLException {
        if (source == null
                || connection == null
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || !new TransactionProbe(source).active()
                || !DataSourceUtils.isConnectionTransactional(connection, source)) {
            throw new TransactionException(
                    "Write connection must participate in the caller's Spring JDBC transaction for this DataSource");
        }
    }

    /**
     * Uses Spring's own existing-transaction check without beginning, committing, rolling back, or
     * caching references to {@link DataSource} instances.
     */
    private static final class TransactionProbe extends DataSourceTransactionManager {
        private static final long serialVersionUID = 1L;

        TransactionProbe(DataSource source) {
            super(source);
        }

        boolean active() {
            return isExistingTransaction(doGetTransaction());
        }
    }
}
