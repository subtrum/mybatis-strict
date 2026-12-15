package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.RowMapping;

/**
 * Full-entity conditional query builder obtained after adding at least one predicate to
 * {@link SelectBuilder}. Exposes {@code one}, {@code list}, {@code page}, {@code count}, and
 * {@code exists}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class ConditionalSelectBuilder<E> extends AbstractSelectBuilder<E, E, ConditionalSelectBuilder<E>> {
    ConditionalSelectBuilder(BuilderState<E> state, RowMapping<E, E> rowMapping) {
        super(state, rowMapping);
    }

    /**
     * Freezes the builder into a conditional {@code COUNT(*)} query token.
     *
     * @return immutable count query token
     */
    @SuppressWarnings("unchecked")
    public CountSelect<E> count() {
        return new CountSelect<>(finish(null, null, (Sort<E>[]) new Sort<?>[0]));
    }

    /**
     * Freezes the builder into a conditional existence check token ({@code SELECT 1 ... LIMIT 1}).
     *
     * @return immutable existence query token
     */
    @SuppressWarnings("unchecked")
    public ExistsSelect<E> exists() {
        return new ExistsSelect<>(finish(null, null, (Sort<E>[]) new Sort<?>[0]));
    }
}
