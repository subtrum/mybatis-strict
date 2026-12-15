package io.github.subtrum.mybatisstrict.internal.sql;

import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.dialect.RenderedSql;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.Condition;
import io.github.subtrum.mybatisstrict.internal.query.OrderSpec;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.UpdateSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public final class SqlRenderer {
    private final Dialect dialect;

    public SqlRenderer(Dialect dialect) {
        this.dialect = dialect;
    }

    public RenderedSql selectOne(EntityMetadata meta, QuerySpec<?, ?> query) {
        RenderedSql select = selectRows(meta, query);
        // Two rows are enough for MyBatis selectOne to detect multiple matches.
        return new RenderedSql(dialect.limit(select.getSql(), 2), select.getParameters());
    }

    public RenderedSql selectRows(EntityMetadata meta, QuerySpec<?, ?> query) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        String from = fromAndWhere(meta, query, parameters);
        return renderProjectedSelect(meta, query, from, parameters);
    }

    public RenderedSql countRows(EntityMetadata meta, QuerySpec<?, ?> query) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        String from = fromAndWhere(meta, query, parameters);
        return new RenderedSql("SELECT COUNT(*)" + from, parameters);
    }

    public RenderedSql existsRow(EntityMetadata meta, QuerySpec<?, ?> query) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        String from = fromAndWhere(meta, query, parameters);
        return new RenderedSql(dialect.existsSql("SELECT 1" + from), parameters);
    }

    private String fromAndWhere(EntityMetadata meta, QuerySpec<?, ?> query, List<RenderedSql.Parameter> parameters) {
        return " FROM " + dialect.table(meta.getTable()) + where(meta, query.getConditions(), parameters);
    }

    private RenderedSql renderProjectedSelect(
            EntityMetadata meta, QuerySpec<?, ?> query, String from, List<RenderedSql.Parameter> parameters) {
        List<FieldMetadata> fields = meta.getFields();
        List<String> properties = query.getRowMapping().getProperties();
        if (!properties.isEmpty()) {
            fields = properties.stream().map(meta::getField).collect(Collectors.toList());
        }
        String sql = "SELECT " + selectColumns(fields) + from + orderBy(meta, query.getOrdering());
        var page = query.getPage();
        if (page != null) {
            var paged = dialect.paginate(sql, page.getPageSize(), page.getOffset());
            parameters.addAll(paged.getParameters());
            return new RenderedSql(paged.getSql(), parameters);
        }
        var limit = query.getLimit();
        if (limit != null) {
            return new RenderedSql(dialect.limit(sql, limit), parameters);
        }
        return new RenderedSql(sql, parameters);
    }

    public RenderedSql selectByIds(EntityMetadata meta, Object partitionKey, List<Long> ids) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        String from = dialect.table(meta.getTable()) + " WHERE " + keyPredicate(meta, partitionKey, ids, parameters);
        return new RenderedSql("SELECT " + selectColumns(meta.getFields()) + " FROM " + from, parameters);
    }

    public RenderedSql deleteByIds(
            EntityMetadata meta, Object partitionKey, List<Long> ids, List<Condition> extraConditions) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        String clause = keyPredicate(meta, partitionKey, ids, parameters);
        String extra = renderConditions(meta, extraConditions, parameters);
        if (!extra.isEmpty()) {
            clause = clause + " AND " + extra;
        }
        return new RenderedSql("DELETE FROM " + dialect.table(meta.getTable()) + " WHERE " + clause, parameters);
    }

    private String keyPredicate(
            EntityMetadata meta, Object partitionKey, List<Long> ids, List<RenderedSql.Parameter> parameters) {
        String id = column(meta.getId());
        FieldMetadata partition = meta.getPartition();
        if (partition == null) {
            for (Long key : ids) {
                parameters.add(new RenderedSql.Parameter(key, Long.class));
            }
            return id + " IN (" + placeholders(ids.size()) + ")";
        }
        parameters.add(new RenderedSql.Parameter(partitionKey, partition.getType()));
        for (Long key : ids) {
            parameters.add(new RenderedSql.Parameter(key, Long.class));
        }
        return column(partition) + " = ? AND " + id + " IN (" + placeholders(ids.size()) + ")";
    }

    public RenderedSql insert(EntityMetadata meta, List<?> rows) {
        List<FieldMetadata> insertable = new ArrayList<>();
        for (FieldMetadata field : meta.getFields()) {
            if (!field.isReadOnly()) {
                insertable.add(field);
            }
        }
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        List<String> tuples = new ArrayList<>(rows.size());
        for (Object row : rows) {
            tuples.add(renderInsertTuple(insertable, row, parameters));
        }
        String table = dialect.table(meta.getTable());
        String columns = insertable.stream().map(this::column).collect(Collectors.joining(", "));
        String sql = "INSERT INTO " + table + " (" + columns + ") VALUES " + String.join(", ", tuples);
        return new RenderedSql(sql, parameters);
    }

    private String renderInsertTuple(
            List<FieldMetadata> insertable, Object row, List<RenderedSql.Parameter> parameters) {
        List<String> values = new ArrayList<>(insertable.size());
        for (FieldMetadata field : insertable) {
            values.add(renderInsertValue(field, row, parameters));
        }
        return "(" + String.join(", ", values) + ")";
    }

    private String renderInsertValue(FieldMetadata field, Object row, List<RenderedSql.Parameter> parameters) {
        Object value = field.read(row);
        if (value != null) {
            parameters.add(new RenderedSql.Parameter(value, field.getType()));
            return valuePlaceholder(field);
        }
        if (field.isId() || field.isDbDefault()) {
            return "DEFAULT";
        }
        parameters.add(new RenderedSql.Parameter(null, field.getType()));
        return "?";
    }

    private String valuePlaceholder(FieldMetadata field) {
        if (field.getKind() == FieldMetadata.ColumnKind.JSON) {
            return dialect.jsonPlaceholder();
        }
        return "?";
    }

    public RenderedSql update(EntityMetadata meta, UpdateSpec<?> update) {
        List<RenderedSql.Parameter> parameters = new ArrayList<>();
        List<String> sets = new ArrayList<>();
        for (var assignment : update.getAssignments().entrySet()) {
            var field = meta.getField(assignment.getKey());
            Object value = assignment.getValue();
            if (value == null) {
                sets.add(column(field) + " = NULL");
                continue;
            }
            sets.add(column(field) + " = " + valuePlaceholder(field));
            parameters.add(new RenderedSql.Parameter(value, field.getType()));
        }
        String table = dialect.table(meta.getTable());
        String sql =
                "UPDATE " + table + " SET " + String.join(", ", sets) + where(meta, update.getConditions(), parameters);
        return new RenderedSql(sql, parameters);
    }

    private String selectColumns(List<FieldMetadata> fields) {
        return fields.stream()
                .map(f -> column(f) + " AS " + dialect.quote(f.getProperty()))
                .collect(Collectors.joining(", "));
    }

    private String column(FieldMetadata field) {
        return dialect.quote(field.getColumn());
    }

    private String orderBy(EntityMetadata meta, List<OrderSpec> ordering) {
        if (ordering.isEmpty()) {
            return "";
        }
        List<String> terms = new ArrayList<>();
        for (OrderSpec order : ordering) {
            terms.add(column(meta.getField(order.property())) + " "
                    + order.direction().name());
        }
        return " ORDER BY " + String.join(", ", terms);
    }

    private String where(EntityMetadata meta, List<Condition> conditions, List<RenderedSql.Parameter> parameters) {
        String rendered = renderConditions(meta, conditions, parameters);
        if (rendered.isEmpty()) {
            return "";
        }
        return " WHERE " + rendered;
    }

    private String renderConditions(
            EntityMetadata meta, List<Condition> conditions, List<RenderedSql.Parameter> parameters) {
        if (conditions.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (Condition condition : conditions) {
            FieldMetadata field = meta.getField(condition.getProperty());
            parts.add(conditionSql(field, column(field), condition));
            for (Object value : condition.getValues()) {
                parameters.add(new RenderedSql.Parameter(value, field.getType()));
            }
        }
        return String.join(" AND ", parts);
    }

    private String conditionSql(FieldMetadata field, String column, Condition condition) {
        String placeholder = valuePlaceholder(field);
        return switch (condition.getOperator()) {
            case IS_NULL -> column + " IS NULL";
            case IS_NOT_NULL -> column + " IS NOT NULL";
            case BETWEEN -> column + " BETWEEN " + placeholder + " AND " + placeholder;
            case IN -> column + " IN (" + placeholders(condition.getValues().size(), placeholder) + ")";
            case NOT_IN ->
                column + " NOT IN (" + placeholders(condition.getValues().size(), placeholder) + ")";
            case LIKE -> column + " LIKE ? ESCAPE '!'";
            default -> column + " " + comparison(condition.getOperator()) + " " + placeholder;
        };
    }

    private static String placeholders(int count) {
        return placeholders(count, "?");
    }

    private static String placeholders(int count, String placeholder) {
        return String.join(", ", Collections.nCopies(count, placeholder));
    }

    private String comparison(Condition.Operator operator) {
        return switch (operator) {
            case EQ -> "=";
            case NE -> "<>";
            case GT -> ">";
            case GE -> ">=";
            case LT -> "<";
            case LE -> "<=";
            default -> throw StrictErrorCode.MS_R_0009.illegalArgument("Not a comparison operator: " + operator);
        };
    }
}
