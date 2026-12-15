package io.github.subtrum.mybatisstrict.internal.mybatis;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.mapping.MappedStatement;

final class SplitExecutor {
    private static final Log LOG = LogFactory.getLog(SplitExecutor.class);

    private SplitExecutor() {}

    static Object execute(
            StrictContext context,
            Executor executor,
            MappedStatement statement,
            Object parameter,
            StrictContext.Entry entry,
            String mapperMethod,
            FrameworkExecution frameworkExecution)
            throws SQLException {
        FrameworkOperation operation = entry.getOperation();
        SplitInput input = extractInput(operation, entry, parameter);
        prevalidateInput(operation, entry, input);
        String batchOperation = operation.getBatchTarget().getMethodName();
        String namespace = statement.getId().substring(0, statement.getId().lastIndexOf('.') + 1);
        String batchId = namespace + batchOperation;
        MappedStatement batchStatement = context.getConfiguration().getMappedStatement(batchId);
        StrictContext.Entry batchEntry = context.getEntry(batchId);
        BatchOperation executeBatch = batch -> {
            Object batchValues = buildBatchParameter(operation, entry, input, batch);
            return frameworkExecution.execute(executor, batchStatement, batchValues, batchEntry, mapperMethod);
        };
        if (operation == FrameworkOperation.SELECT_BY_IDS_SPLIT) {
            return executeSelectBatches(mapperMethod, input.values(), executeBatch);
        }
        if (operation == FrameworkOperation.INSERT_LIST_SPLIT) {
            return executeInsertBatches(mapperMethod, entry, input.values(), executeBatch);
        }
        return executeWriteBatches(mapperMethod, input.values(), executeBatch);
    }

    private static SplitInput extractInput(FrameworkOperation operation, StrictContext.Entry entry, Object parameter) {
        if (operation == FrameworkOperation.INSERT_LIST_SPLIT) {
            return new SplitInput((List<?>) parameter, null);
        }
        KeyArguments keyArgs = KeyArguments.from(operation, entry.getEntity(), parameter);
        return new SplitInput(keyArgs.ids(), keyArgs);
    }

    private static void prevalidateInput(FrameworkOperation operation, StrictContext.Entry entry, SplitInput input) {
        if (operation == FrameworkOperation.INSERT_LIST_SPLIT) {
            InsertExecutor.validateAllRows(entry.getEntity(), input.values());
            return;
        }
        KeyArguments keyArgs = input.keyArgs();
        if (operation == FrameworkOperation.DELETE_BY_IDS_SPLIT) {
            KeyExecutor.validateDeleteCondition(entry.getEntity(), keyArgs.deleteCondition());
        }
        KeyExecutor.validateKeys(entry.getEntity(), keyArgs.partitionKey(), keyArgs.ids());
    }

    private static Object buildBatchParameter(
            FrameworkOperation operation, StrictContext.Entry entry, SplitInput input, List<?> batch) {
        if (operation == FrameworkOperation.INSERT_LIST_SPLIT) {
            return batch;
        }
        return input.keyArgs().toBatchParameter(operation, entry.getEntity(), batch);
    }

    private static List<Object> executeSelectBatches(String mapperMethod, List<?> values, BatchOperation operation)
            throws SQLException {
        logStart(mapperMethod, values.size());
        List<Object> rows = new ArrayList<>();
        for (int from = 0; from < values.size(); from += MybatisConstants.MAX_BATCH_SIZE) {
            List<?> batch = slice(values, from);
            logBatch(mapperMethod, from, batch.size());
            rows.addAll((List<?>) operation.execute(batch));
        }
        logDebug("Completed split operation: mapper=%s, returnedRows=%s", mapperMethod, rows.size());
        return rows;
    }

    private static int executeInsertBatches(
            String mapperMethod, StrictContext.Entry entry, List<?> values, BatchOperation operation)
            throws SQLException {
        logStart(mapperMethod, values.size());
        int affectedRows = 0;
        int completedCount = 0;
        try {
            for (int from = 0; from < values.size(); from += MybatisConstants.MAX_BATCH_SIZE) {
                List<?> batch = slice(values, from);
                logBatch(mapperMethod, from, batch.size());
                affectedRows = Math.addExact(affectedRows, (Integer) operation.execute(batch));
                completedCount += batch.size();
            }
        } catch (Throwable error) {
            // Only clear IDs of earlier completed batches; InsertExecutor already cleared any IDs it assigned
            // in the failing batch without touching pre-existing caller IDs rejected by validation.
            if (completedCount > 0) {
                InsertExecutor.clearIds(entry.getEntity(), values.subList(0, completedCount));
            }
            throw error;
        }
        logDebug("Completed split operation: mapper=%s, affectedRows=%s", mapperMethod, affectedRows);
        return affectedRows;
    }

    private static int executeWriteBatches(String mapperMethod, List<?> values, BatchOperation operation)
            throws SQLException {
        logStart(mapperMethod, values.size());
        int affectedRows = 0;
        for (int from = 0; from < values.size(); from += MybatisConstants.MAX_BATCH_SIZE) {
            List<?> batch = slice(values, from);
            logBatch(mapperMethod, from, batch.size());
            affectedRows = Math.addExact(affectedRows, (Integer) operation.execute(batch));
        }
        logDebug("Completed split operation: mapper=%s, affectedRows=%s", mapperMethod, affectedRows);
        return affectedRows;
    }

    private static List<?> slice(List<?> values, int from) {
        return values.subList(from, Math.min(from + MybatisConstants.MAX_BATCH_SIZE, values.size()));
    }

    private static void logStart(String mapperMethod, int inputSize) {
        logDebug(
                "Starting split operation: mapper=%s, inputSize=%s, maxBatchSize=%s",
                mapperMethod, inputSize, MybatisConstants.MAX_BATCH_SIZE);
    }

    private static void logBatch(String mapperMethod, int from, int batchSize) {
        if (!LOG.isTraceEnabled()) {
            return;
        }
        int batchNumber = from / MybatisConstants.MAX_BATCH_SIZE + 1;
        LOG.trace(String.format(
                "Executing split batch: mapper=%s, batch=%s, inputSize=%s", mapperMethod, batchNumber, batchSize));
    }

    private static void logDebug(String format, Object... args) {
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format(format, args));
        }
    }

    private record SplitInput(List<?> values, KeyArguments keyArgs) {}

    @FunctionalInterface
    private interface BatchOperation {
        Object execute(List<?> batch) throws SQLException;
    }

    @FunctionalInterface
    interface FrameworkExecution {
        Object execute(
                Executor executor,
                MappedStatement statement,
                Object parameter,
                StrictContext.Entry entry,
                String mapperMethod)
                throws SQLException;
    }
}
