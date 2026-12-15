package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.PartitionPolicy;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.internal.query.RowMappingResolver;
import java.util.List;

/**
 * Unfiltered projection query builder for read-only {@code Row} or {@link Part} results.
 *
 * <p>Callers must either add at least one predicate to obtain a
 * {@link ConditionalRowSelectBuilder}, or explicitly acknowledge a full-table scan scope via
 * {@link #noWhere()} (non-partitioned entities only) to obtain a {@link NoWhereSelectBuilder}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 * @param <R> projected result type ({@link Part} or concrete mutable JavaBean Row)
 */
public final class RowSelectBuilder<E, R> extends AbstractConditions<E, ConditionalRowSelectBuilder<E, R>> {
    private final RowMapping<E, R> rowMapping;

    RowSelectBuilder(Class<E> type, Class<R> rowType) {
        super(type);
        this.rowMapping = RowMappingResolver.row(type, rowType);
    }

    RowSelectBuilder(BuilderState<E> state, RowMapping<E, R> rowMapping) {
        super(state);
        this.rowMapping = rowMapping;
    }

    /**
     * Explicitly acknowledges querying without a {@code WHERE} clause, returning a terminal-only
     * projection builder that exposes bounded {@code list} and {@code page}.
     *
     * <p>Forbidden on partitioned entities annotated with {@code @DbPartitionKey}.
     *
     * @return single-use terminal projection builder with no {@code WHERE} clause
     */
    public NoWhereSelectBuilder<E, R> noWhere() {
        getState().mutable();
        PartitionPolicy.requirePartition(getState().getMetadata(), List.of());
        return new NoWhereSelectBuilder<>(getState().branch(), rowMapping);
    }

    @Override
    ConditionalRowSelectBuilder<E, R> next() {
        return new ConditionalRowSelectBuilder<>(getState().branch(), rowMapping);
    }
}
