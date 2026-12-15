package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.internal.dialect.RenderedSql;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.wrapper.CountSelect;
import io.github.subtrum.mybatisstrict.wrapper.ExistsSelect;
import io.github.subtrum.mybatisstrict.wrapper.OneSelect;
import io.github.subtrum.mybatisstrict.wrapper.PageSelect;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.session.RowBounds;

final class SelectExecutor {
    private final StrictContext context;

    SelectExecutor(StrictContext context) {
        this.context = context;
    }

    Object execute(
            Executor executor, MappedStatement statement, EntityMetadata meta, Object request, String mapperMethod)
            throws SQLException {
        QuerySpec<?, ?> query = QueryAccess.querySpec(request);
        StatementSupport.same(meta, query.getEntityType());
        if (request instanceof CountSelect<?>) {
            return executeCount(executor, statement, meta, query, request);
        }
        if (request instanceof ExistsSelect<?>) {
            return executeExists(executor, statement, meta, query, request);
        }
        if (request instanceof PageSelect<?, ?>) {
            return executePage(executor, statement, meta, query, request, mapperMethod);
        }
        if (request instanceof OneSelect<?, ?>) {
            return fetchOneRow(executor, statement, meta, query, request, mapperMethod);
        }
        return executeList(executor, statement, meta, query, request, mapperMethod);
    }

    Object executeRequired(
            Executor executor, MappedStatement statement, EntityMetadata meta, Object request, String mapperMethod)
            throws SQLException {
        QuerySpec<?, ?> query = QueryAccess.querySpec(request);
        StatementSupport.same(meta, query.getEntityType());
        List<?> rows = fetchOneRow(executor, statement, meta, query, request, mapperMethod);
        if (rows.isEmpty()) {
            throw new RecordNotFoundException(
                    StrictErrorCode.MS_R_0001.getCode(),
                    StrictErrorCode.MS_R_0001.format(mapperMethod + ": record not found"));
        }
        return rows;
    }

    private List<?> executeCount(
            Executor executor, MappedStatement statement, EntityMetadata meta, QuerySpec<?, ?> query, Object request)
            throws SQLException {
        return executeQuery(
                executor,
                statement,
                request,
                context.getRenderer().countRows(meta, query),
                context.getResults().scalar(Long.class),
                MybatisConstants.SUFFIX_AGGREGATE);
    }

    private List<?> executeExists(
            Executor executor, MappedStatement statement, EntityMetadata meta, QuerySpec<?, ?> query, Object request)
            throws SQLException {
        return executeQuery(
                executor,
                statement,
                request,
                context.getRenderer().existsRow(meta, query),
                context.getResults().scalar(Boolean.class),
                MybatisConstants.SUFFIX_AGGREGATE);
    }

    private List<?> executePage(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            QuerySpec<?, ?> query,
            Object request,
            String mapperMethod)
            throws SQLException {
        List<?> counts = executeQuery(
                executor,
                statement,
                request,
                context.getRenderer().countRows(meta, query),
                context.getResults().scalar(Long.class),
                MybatisConstants.SUFFIX_COUNT);
        long total = ((Number) counts.get(0)).longValue();
        if (total == 0L || query.getPage().getOffset() >= total) {
            return StatementSupport.pageResult(mapperMethod, query.getPage(), total, List.of());
        }
        List<?> rows = fetchManyRows(
                executor, statement, meta, query, request, context.getRenderer().selectRows(meta, query), mapperMethod);
        return StatementSupport.pageResult(mapperMethod, query.getPage(), total, rows);
    }

    private List<?> executeList(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            QuerySpec<?, ?> query,
            Object request,
            String mapperMethod)
            throws SQLException {
        return fetchManyRows(
                executor, statement, meta, query, request, context.getRenderer().selectRows(meta, query), mapperMethod);
    }

    private List<?> fetchOneRow(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            QuerySpec<?, ?> query,
            Object request,
            String mapperMethod)
            throws SQLException {
        List<?> rows = executeProjectionQuery(
                executor, statement, meta, query, request, context.getRenderer().selectOne(meta, query));
        if (rows.size() > 1) {
            throw new TooManyResultsException(
                    StrictErrorCode.MS_R_0005.format(mapperMethod + ": expected at most 1 row, found: " + rows.size()));
        }
        context.getReadResults().validate(mapperMethod, meta, query.getRowMapping(), rows);
        return wrapProjectionResult(query, rows);
    }

    private List<?> fetchManyRows(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            QuerySpec<?, ?> query,
            Object request,
            RenderedSql sql,
            String mapperMethod)
            throws SQLException {
        List<?> rows = executeProjectionQuery(executor, statement, meta, query, request, sql);
        context.getReadResults().validate(mapperMethod, meta, query.getRowMapping(), rows);
        return wrapProjectionResult(query, rows);
    }

    private List<?> executeProjectionQuery(
            Executor executor,
            MappedStatement statement,
            EntityMetadata meta,
            QuerySpec<?, ?> query,
            Object request,
            RenderedSql sql)
            throws SQLException {
        return executeQuery(
                executor,
                statement,
                request,
                sql,
                context.getResults().forSelect(meta, query.getRowMapping()),
                MybatisConstants.SUFFIX_PROJECTION + query.getRowMapping());
    }

    private static List<?> wrapProjectionResult(QuerySpec<?, ?> query, List<?> rows) {
        if (query.getRowMapping().getMode() == RowMapping.Mode.PART) {
            return parts(query, rows);
        }
        return rows;
    }

    private List<?> executeQuery(
            Executor executor,
            MappedStatement statement,
            Object parameter,
            RenderedSql sql,
            ResultMap result,
            String suffix)
            throws SQLException {
        BoundSql bound = StatementSupport.bound(context.getConfiguration(), sql, parameter);
        return executor.query(
                StatementSupport.copy(statement, suffix, bound, List.of(result)), parameter, RowBounds.DEFAULT, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<?> parts(QuerySpec<?, ?> query, List<?> rows) {
        List<Object> parts = new ArrayList<>(rows.size());
        for (Object row : rows) {
            Map<String, Object> values = new LinkedHashMap<>();
            Map<?, ?> map = (Map<?, ?>) row;
            for (String property : query.getRowMapping().getProperties()) {
                values.put(property, map.get(property));
            }
            parts.add(new SelectedPart(query.getEntityType(), values));
        }
        return parts;
    }
}
