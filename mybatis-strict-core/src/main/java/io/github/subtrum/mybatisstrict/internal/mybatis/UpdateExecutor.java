package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.UpdateSpec;
import io.github.subtrum.mybatisstrict.wrapper.ExpectedUpdate;
import java.sql.SQLException;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;

final class UpdateExecutor {
    private final StrictContext context;

    UpdateExecutor(StrictContext context) {
        this.context = context;
    }

    int execute(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            ExpectedUpdate<?> update,
            String mapperMethod)
            throws SQLException {
        UpdateSpec<?> spec = QueryAccess.updateSpec(update);
        StatementSupport.same(meta, spec.getEntityType());
        BoundSql bound = StatementSupport.bound(
                context.getConfiguration(), context.getRenderer().update(meta, spec), update);
        MappedStatement mapped = StatementSupport.copy(statement, ":update", bound, statement.getResultMaps());
        int count = executor.update(mapped, update);
        StatementSupport.expect(mapperMethod, spec.getExpectedRows(), count);
        return count;
    }
}
