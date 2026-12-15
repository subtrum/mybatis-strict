package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.PartitionPolicy;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import java.util.List;

/**
 * Unfiltered full-entity query builder returned by {@link Wrapper#ofSelect(Class)}.
 *
 * <p>Callers must either add at least one predicate ({@code eq}, {@code in}, {@code likePrefix},
 * etc.) to obtain a {@link ConditionalSelectBuilder}, or explicitly acknowledge a full-table scan
 * scope via {@link #noWhere()} (non-partitioned entities only) to obtain a
 * {@link NoWhereSelectBuilder}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class SelectBuilder<E> extends AbstractConditions<E, ConditionalSelectBuilder<E>> {
    private final RowMapping<E, E> rowMapping;

    SelectBuilder(Class<E> type) {
        super(type);
        this.rowMapping = new RowMapping<>(type, type, RowMapping.Mode.ENTITY, List.of());
    }

    /**
     * Explicitly acknowledges querying without a {@code WHERE} clause, returning a terminal-only
     * builder that exposes bounded {@code list} and {@code page}.
     *
     * <p>Forbidden on partitioned entities annotated with {@code @DbPartitionKey}.
     *
     * @return single-use terminal builder with no {@code WHERE} clause
     */
    public NoWhereSelectBuilder<E, E> noWhere() {
        getState().mutable();
        PartitionPolicy.requirePartition(getState().getMetadata(), List.of());
        return new NoWhereSelectBuilder<>(getState().branch(), rowMapping);
    }

    @Override
    ConditionalSelectBuilder<E> next() {
        return new ConditionalSelectBuilder<>(getState().branch(), rowMapping);
    }
}
