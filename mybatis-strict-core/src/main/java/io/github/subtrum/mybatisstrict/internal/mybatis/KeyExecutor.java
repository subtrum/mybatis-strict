package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.DeleteSpec;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.RowBounds;

final class KeyExecutor {
    private final StrictContext context;

    KeyExecutor(StrictContext context) {
        this.context = context;
    }

    List<?> selectByKeys(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            KeyArguments args,
            String mapperMethod)
            throws SQLException {
        List<?> rows = queryByKeys(executor, statement, parameter, meta, args);
        context.getReadResults().validate(mapperMethod, meta, null, rows);
        return rows;
    }

    List<?> selectOptionalByKey(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            KeyArguments args,
            String mapperMethod)
            throws SQLException {
        List<?> rows = queryByKeys(executor, statement, parameter, meta, args);
        if (rows.size() > 1) {
            throw new TooManyResultsException(
                    StrictErrorCode.MS_R_0005.format(mapperMethod + ": expected at most 1 row, found: " + rows.size()));
        }
        context.getReadResults().validate(mapperMethod, meta, null, rows);
        return rows;
    }

    List<?> selectRequiredByKey(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            KeyArguments args,
            String mapperMethod)
            throws SQLException {
        List<?> rows = selectOptionalByKey(executor, statement, parameter, meta, args, mapperMethod);
        if (rows.isEmpty()) {
            throw new RecordNotFoundException(
                    StrictErrorCode.MS_R_0001.getCode(),
                    StrictErrorCode.MS_R_0001.format(mapperMethod + ": record not found"));
        }
        return rows;
    }

    int deleteByKeys(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            EntityMetadata meta,
            KeyArguments args,
            String mapperMethod)
            throws SQLException {
        DeleteSpec<?> spec = validateDeleteCondition(meta, args.deleteCondition());
        List<Long> ids = validateKeys(meta, args.partitionKey(), args.ids());
        BoundSql bound = StatementSupport.bound(
                context.getConfiguration(),
                context.getRenderer().deleteByIds(meta, args.partitionKey(), ids, spec.getConditions()),
                parameter);
        MappedStatement mapped =
                StatementSupport.copy(statement, MybatisConstants.SUFFIX_KEYS, bound, statement.getResultMaps());
        int count = executor.update(mapped, parameter);
        StatementSupport.expect(mapperMethod, ids.size(), count);
        return count;
    }

    private List<?> queryByKeys(
            Executor executor, MappedStatement statement, Object parameter, EntityMetadata meta, KeyArguments args)
            throws SQLException {
        List<Long> ids = validateKeys(meta, args.partitionKey(), args.ids());
        BoundSql bound = StatementSupport.bound(
                context.getConfiguration(),
                context.getRenderer().selectByIds(meta, args.partitionKey(), ids),
                parameter);
        MappedStatement mapped =
                StatementSupport.copy(statement, MybatisConstants.SUFFIX_KEYS, bound, statement.getResultMaps());
        return executor.query(mapped, parameter, RowBounds.DEFAULT, null);
    }

    static DeleteSpec<?> validateDeleteCondition(EntityMetadata meta, Object deleteCondition) {
        DeleteSpec<?> spec = QueryAccess.deleteSpec(deleteCondition);
        StatementSupport.same(meta, spec.getEntityType());
        return spec;
    }

    static List<Long> validateKeys(EntityMetadata meta, Object partitionKey, List<?> keys) {
        if (meta.getPartition() != null) {
            meta.getPartition().check(partitionKey);
        }
        List<Long> ids = new ArrayList<>(keys.size());
        for (Object key : keys) {
            if (!(key instanceof Long id)) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument("ID must be Long");
            }
            ids.add(id);
        }
        return ids;
    }
}
