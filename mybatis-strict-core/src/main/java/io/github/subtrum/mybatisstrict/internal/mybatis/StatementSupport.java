package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.exception.StrictPersistenceException;
import io.github.subtrum.mybatisstrict.exception.UnexpectedRowCountException;
import io.github.subtrum.mybatisstrict.internal.dialect.RenderedSql;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.session.Configuration;

final class StatementSupport {
    private static final Log LOG = LogFactory.getLog(StatementSupport.class);

    private StatementSupport() {}

    static BoundSql bound(Configuration configuration, RenderedSql rendered, Object parameter) {
        List<ParameterMapping> mappings = new ArrayList<>();
        int index = 0;
        for (var binding : rendered.getParameters()) {
            String name = MybatisConstants.STRICT_PARAM_PREFIX + index++;
            var mapping = new ParameterMapping.Builder(configuration, name, binding.getJavaType());
            mappings.add(mapping.build());
        }
        BoundSql bound = new BoundSql(configuration, rendered.getSql(), mappings, parameter);
        index = 0;
        for (var binding : rendered.getParameters()) {
            bound.setAdditionalParameter(MybatisConstants.STRICT_PARAM_PREFIX + index++, binding.getValue());
        }
        return bound;
    }

    static BoundSql modified(Configuration configuration, BoundSql original, RenderedSql rendered) {
        List<ParameterMapping> mappings = new ArrayList<>(original.getParameterMappings());
        int index = 0;
        for (var parameter : rendered.getParameters()) {
            String name = MybatisConstants.PAGE_PARAM_PREFIX + index++;
            var mapping = new ParameterMapping.Builder(configuration, name, parameter.getJavaType());
            mappings.add(mapping.build());
        }
        BoundSql bound = new BoundSql(configuration, rendered.getSql(), mappings, original.getParameterObject());
        // Dynamic XML stores foreach items and bind variables separately from the input object.
        original.getAdditionalParameters().forEach(bound::setAdditionalParameter);
        index = 0;
        for (var parameter : rendered.getParameters()) {
            bound.setAdditionalParameter(MybatisConstants.PAGE_PARAM_PREFIX + index++, parameter.getValue());
        }
        return bound;
    }

    // Keep the registered statement shared across calls. Give each derived query its own cache key.
    static MappedStatement copy(MappedStatement original, String suffix, BoundSql bound, List<ResultMap> maps) {
        return new MappedStatement.Builder(
                        original.getConfiguration(),
                        original.getId() + suffix,
                        p -> bound,
                        original.getSqlCommandType())
                .resource(original.getResource())
                .parameterMap(original.getParameterMap())
                .cache(original.getCache())
                .resultOrdered(original.isResultOrdered())
                .resultSets(joinNames(original.getResultSets()))
                .statementType(original.getStatementType())
                .resultSetType(original.getResultSetType())
                .fetchSize(original.getFetchSize())
                .timeout(original.getTimeout())
                .resultMaps(maps)
                .useCache(false)
                .flushCacheRequired(original.isFlushCacheRequired())
                .keyGenerator(original.getKeyGenerator())
                .keyProperty(joinNames(original.getKeyProperties()))
                .keyColumn(joinNames(original.getKeyColumns()))
                .databaseId(original.getDatabaseId())
                .lang(original.getLang())
                .dirtySelect(original.isDirtySelect())
                .build();
    }

    private static String joinNames(String[] names) {
        if (names == null) {
            return null;
        }
        return String.join(",", names);
    }

    static void same(EntityMetadata meta, Class<?> type) {
        if (meta.getType() != type) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("Wrapper entity does not match Mapper entity");
        }
    }

    static void expect(String mapperMethod, int expected, int actual) {
        if (expected == actual) {
            return;
        }
        String message = StrictErrorCode.MS_R_0002.format(String.format(
                "%s: expected %s row(s), JDBC returned %s; caller must roll back", mapperMethod, expected, actual));
        LOG.warn(message);
        throw new UnexpectedRowCountException(StrictErrorCode.MS_R_0002.getCode(), message, expected, actual);
    }

    static <R> List<Page<R>> pageResult(String mapperMethod, Paging request, long total, List<R> rows) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) == null) {
                throw new StrictPersistenceException(
                        StrictErrorCode.MS_R_0009.getCode(),
                        StrictErrorCode.MS_R_0009.format(mapperMethod
                                + ": Page query returned null record at index "
                                + i
                                + "; filter NULL values or map to a Row JavaBean"));
            }
        }
        int pageNo = request.getPageNo();
        int pageSize = request.getPageSize();
        var page = new Page<>(rows, total, pageNo, pageSize);
        if (LOG.isDebugEnabled()) {
            LOG.debug(String.format(
                    "Completed page query: mapper=%s, pageNo=%s, pageSize=%s, total=%s, returnedRows=%s",
                    mapperMethod, pageNo, pageSize, total, rows.size()));
        }
        // MapperMethod expects one result from selectOne. That result is the Page container.
        return List.of(page);
    }
}
