package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.page.Paging;
import java.util.List;
import java.util.Objects;

public final class QuerySpec<E, R> {
    public static final int MAX_LIST_LIMIT = 2000;

    private final Class<E> entityType;
    private final RowMapping<E, R> rowMapping;
    private final List<Condition> conditions;
    private final List<OrderSpec> ordering;
    private final Paging page;
    private final Integer limit;

    private QuerySpec(
            Class<E> entityType,
            RowMapping<E, R> rowMapping,
            List<Condition> conditions,
            List<OrderSpec> ordering,
            Paging page,
            Integer limit) {
        if (entityType == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("entityType must not be null");
        }
        if (rowMapping == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("rowMapping must not be null");
        }
        conditions = List.copyOf(conditions);
        ordering = List.copyOf(ordering);
        if (rowMapping.getEntityType() != entityType) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Projection entity mismatch");
        }
        if (page != null && limit != null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Cannot combine page() and limit");
        }
        if (limit != null && (limit < 1 || limit > MAX_LIST_LIMIT)) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument(
                    "limit must be between 1 and " + MAX_LIST_LIMIT + ": " + limit);
        }
        PartitionPolicy.requirePartition(EntityMetadata.forProperties(entityType), conditions);

        this.entityType = entityType;
        this.rowMapping = rowMapping;
        this.conditions = conditions;
        this.ordering = ordering;
        this.page = page;
        this.limit = limit;
    }

    public static <E, R> QuerySpec<E, R> conditional(
            Class<E> entityType,
            RowMapping<E, R> rowMapping,
            List<Condition> conditions,
            List<OrderSpec> ordering,
            Paging page,
            Integer limit) {
        if (conditions == null || conditions.isEmpty()) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Query requires at least one condition");
        }
        return new QuerySpec<>(entityType, rowMapping, conditions, ordering, page, limit);
    }

    public static <E, R> QuerySpec<E, R> unfiltered(
            Class<E> entityType, RowMapping<E, R> rowMapping, List<OrderSpec> ordering, Paging page, Integer limit) {
        return new QuerySpec<>(entityType, rowMapping, List.of(), ordering, page, limit);
    }

    public Class<E> getEntityType() {
        return entityType;
    }

    public RowMapping<E, R> getRowMapping() {
        return rowMapping;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    public List<OrderSpec> getOrdering() {
        return ordering;
    }

    public Paging getPage() {
        return page;
    }

    public Integer getLimit() {
        return limit;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        QuerySpec<?, ?> that = (QuerySpec<?, ?>) other;
        return Objects.equals(entityType, that.getEntityType())
                && Objects.equals(rowMapping, that.getRowMapping())
                && Objects.equals(conditions, that.getConditions())
                && Objects.equals(ordering, that.getOrdering())
                && Objects.equals(page, that.getPage())
                && Objects.equals(limit, that.getLimit());
    }

    @Override
    public int hashCode() {
        return Objects.hash(entityType, rowMapping, conditions, ordering, page, limit);
    }

    @Override
    public String toString() {
        return "QuerySpec[entityType="
                + entityType
                + ", rowMapping="
                + rowMapping
                + ", conditions="
                + conditions
                + ", ordering="
                + ordering
                + ", page="
                + page
                + ", limit="
                + limit
                + "]";
    }
}
