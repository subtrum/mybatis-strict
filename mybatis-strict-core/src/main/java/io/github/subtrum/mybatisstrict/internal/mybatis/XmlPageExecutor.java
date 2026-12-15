package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.dialect.RenderedSql;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;

final class XmlPageExecutor {
    private static final Pattern TRAILING_SEMICOLON = Pattern.compile(";\\s*$");

    private final StrictContext context;
    private final Map<String, List<ResultMap>> inferredResultMaps = new ConcurrentHashMap<>();

    XmlPageExecutor(StrictContext context) {
        this.context = context;
    }

    List<?> execute(Executor executor, MappedStatement statement, Object parameter) throws SQLException {
        if (statement.isDirtySelect() || statement.getSqlCommandType() != SqlCommandType.SELECT) {
            throw StrictErrorCode.MS_B_0012.illegalArgument("Automatic paging only supports SELECT queries");
        }
        Paging page = extractPaging(parameter);
        BoundSql original = statement.getBoundSql(parameter);
        String sql = TRAILING_SEMICOLON.matcher(original.getSql().strip()).replaceFirst("");
        // Count the output of the original query so JOIN, GROUP BY and DISTINCT keep their meaning.
        long total = executeCount(executor, statement, parameter, original, sql);
        if (total == 0L || page.getOffset() >= total) {
            return StatementSupport.pageResult(statement.getId(), page, total, List.of());
        }
        RenderedSql pageQuery = context.getDialect().paginate(sql + "\n", page.getPageSize(), page.getOffset());
        BoundSql limited = StatementSupport.modified(context.getConfiguration(), original, pageQuery);
        MappedStatement pageStatement =
                StatementSupport.copy(statement, MybatisConstants.SUFFIX_PAGE, limited, xmlPageResultMaps(statement));
        List<?> rows = executor.query(pageStatement, parameter, RowBounds.DEFAULT, null);
        return StatementSupport.pageResult(statement.getId(), page, total, rows);
    }

    private static Paging extractPaging(Object parameter) {
        if (!(parameter instanceof Map<?, ?> map)) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("_page parameter map is required");
        }
        Object raw = map.get("_page");
        if (raw == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("_page must not be null");
        }
        if (!(raw instanceof Paging page)) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("_page must be a Paging");
        }
        return page;
    }

    private long executeCount(
            Executor executor, MappedStatement statement, Object parameter, BoundSql original, String sql)
            throws SQLException {
        String countSql = "SELECT COUNT(*) FROM (\n" + sql + "\n) strict_count";
        BoundSql count =
                StatementSupport.modified(context.getConfiguration(), original, new RenderedSql(countSql, List.of()));
        List<ResultMap> countMaps = List.of(context.getResults().scalar(Long.class));
        MappedStatement countStatement =
                StatementSupport.copy(statement, MybatisConstants.SUFFIX_TOTAL, count, countMaps);
        List<?> counts = executor.query(countStatement, parameter, RowBounds.DEFAULT, null);
        return ((Number) counts.get(0)).longValue();
    }

    private List<ResultMap> xmlPageResultMaps(MappedStatement statement) {
        List<ResultMap> maps = statement.getResultMaps();
        // Explicit XML mappings describe the rows. An inferred Page map needs its element type.
        if (!maps.isEmpty() && maps.get(0).getType() != Page.class) {
            return maps;
        }
        String id = statement.getId();
        return inferredResultMaps.computeIfAbsent(id, statementId -> {
            Class<?> resultType = context.getPageType(statementId);
            if (resultType == null) {
                throw StrictErrorCode.MS_R_0009.illegalState("Missing Page element type for statement "
                        + statementId
                        + "; call StrictMybatis.validate(configuration) before executing XML Page queries");
            }
            Configuration configuration = context.getConfiguration();
            var element = new ResultMap.Builder(
                    configuration, statementId + MybatisConstants.SUFFIX_ELEMENT, resultType, List.of(), true);
            return List.of(element.build());
        });
    }
}
