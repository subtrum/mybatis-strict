package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;

final class InsertExecutor {
    private final StrictContext context;

    InsertExecutor(StrictContext context) {
        this.context = context;
    }

    int execute(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            List<?> rows,
            String mapperMethod)
            throws SQLException {
        validateRows(meta, rows);
        try {
            if (meta.getId().getStrategy() == IdStrategy.SNOWFLAKE) {
                for (Object row : rows) {
                    meta.getId().write(row, context.getGenerator().nextId());
                }
            }
            BoundSql bound = StatementSupport.bound(
                    context.getConfiguration(), context.getRenderer().insert(meta, rows), parameter);
            MappedStatement mapped =
                    StatementSupport.copy(statement, MybatisConstants.SUFFIX_INSERT, bound, statement.getResultMaps());
            int count = executor.update(mapped, parameter);
            StatementSupport.expect(mapperMethod, rows.size(), count);
            for (Object row : rows) {
                if (meta.getId().read(row) == null) {
                    throw StrictErrorCode.MS_R_0007.illegalState("Generated ID was not returned by the driver");
                }
            }
            return count;
        } catch (Throwable error) {
            clearIds(meta, rows);
            throw error;
        }
    }

    static void clearIds(EntityMetadata meta, List<?> rows) {
        for (Object row : rows) {
            if (row != null && meta.getType().isInstance(row)) {
                meta.getId().write(row, null);
            }
        }
    }

    private static void validateRows(EntityMetadata meta, List<?> rows) {
        if (rows == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("entities must not be null");
        }
        if (rows.size() > MybatisConstants.MAX_BATCH_SIZE) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("entities exceeds 200 entries");
        }
        validateAllRows(meta, rows);
    }

    static void validateAllRows(EntityMetadata meta, List<?> rows) {
        if (rows == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("entities must not be null");
        }
        if (rows.isEmpty()) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("entities must not be empty");
        }
        Set<Object> identities = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object row : rows) {
            validateRow(meta, row, identities);
        }
    }

    private static void validateRow(EntityMetadata meta, Object row, Set<Object> identities) {
        if (row == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("entities element must not be null");
        }
        if (!meta.getType().isInstance(row)) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("Wrong entity type");
        }
        if (!identities.add(row)) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("Same entity object appears more than once");
        }
        if (meta.getId().read(row) != null) {
            throw StrictErrorCode.MS_Q_0009.illegalArgument("ID must be null before insert");
        }
        if (meta.getPartition() != null && meta.getPartition().read(row) == null) {
            throw StrictErrorCode.MS_Q_0009.illegalArgument("partitionKey must not be null");
        }
        for (FieldMetadata field : meta.getFields()) {
            validateInsertField(field, row);
        }
    }

    private static void validateInsertField(FieldMetadata field, Object row) {
        if (field.isId()) {
            return;
        }
        Object value = field.read(row);
        if (field.isReadOnly()) {
            if (value != null) {
                throw StrictErrorCode.MS_Q_0009.illegalArgument(
                        "Read-only field must be null before insert: " + field.getProperty());
            }
            return;
        }
        if (!field.isNullable() && !field.isDbDefault() && value == null) {
            throw StrictErrorCode.MS_Q_0009.illegalArgument(
                    "Non-null field without DB default must not be null: " + field.getProperty());
        }
        if (value != null) {
            field.checkIntRange(value);
        }
    }
}
