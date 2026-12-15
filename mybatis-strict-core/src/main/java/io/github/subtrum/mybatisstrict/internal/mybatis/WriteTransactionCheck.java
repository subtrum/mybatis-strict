package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import org.apache.ibatis.executor.BatchExecutor;
import org.apache.ibatis.executor.CachingExecutor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.ReuseExecutor;
import org.apache.ibatis.executor.SimpleExecutor;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.transaction.TransactionException;

final class WriteTransactionCheck {
    private static final Log LOG = LogFactory.getLog(WriteTransactionCheck.class);

    private final StrictContext context;

    WriteTransactionCheck(StrictContext context) {
        this.context = context;
    }

    void execute(MappedStatement statement, Executor executor) throws SQLException {
        // MyBatis represents data-changing statements with RETURNING as dirty SELECTs.
        if (statement.getSqlCommandType() == SqlCommandType.SELECT && !statement.isDirtySelect()) {
            return;
        }
        requireImmediate(executor);
        Connection connection = executor.getTransaction().getConnection();
        try {
            context.getTransactions()
                    .requireActive(context.getConfiguration().getEnvironment().getDataSource(), connection);
        } catch (TransactionException error) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Rejected write without the required transaction: " + statement.getId());
            }
            throw new TransactionException(
                    StrictErrorCode.MS_R_0003.format(statement.getId() + ": " + error.getMessage()), error);
        }
    }

    private static void requireImmediate(Executor executor) {
        if (executor instanceof SimpleExecutor || executor instanceof ReuseExecutor) {
            return;
        }
        if (executor instanceof BatchExecutor) {
            throw StrictErrorCode.MS_R_0004.illegalArgument("ExecutorType.BATCH is not supported");
        }
        Object target = executor;
        while (true) {
            if (Proxy.isProxyClass(target.getClass()) && Proxy.getInvocationHandler(target) instanceof Plugin plugin) {
                target = SystemMetaObject.forObject(plugin).getValue("target");
                continue;
            }
            if (target instanceof CachingExecutor) {
                target = SystemMetaObject.forObject(target).getValue("delegate");
                continue;
            }
            break;
        }
        if (target instanceof BatchExecutor) {
            throw StrictErrorCode.MS_R_0004.illegalArgument("ExecutorType.BATCH is not supported");
        }
    }
}
