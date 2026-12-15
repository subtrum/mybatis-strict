package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.RowMapping;

/**
 * Conditional projection query builder obtained after adding at least one predicate to
 * {@link RowSelectBuilder}. Exposes {@code one}, {@code list}, and {@code page}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 * @param <R> projected result type (read-only Row JavaBean or {@link Part})
 */
public final class ConditionalRowSelectBuilder<E, R>
        extends AbstractSelectBuilder<E, R, ConditionalRowSelectBuilder<E, R>> {
    ConditionalRowSelectBuilder(BuilderState<E> state, RowMapping<E, R> rowMapping) {
        super(state, rowMapping);
    }
}
