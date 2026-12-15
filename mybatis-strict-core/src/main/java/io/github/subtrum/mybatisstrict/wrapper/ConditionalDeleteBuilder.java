package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.DeleteSpec;

/**
 * Conditional delete-guard builder obtained after adding at least one non-key predicate to
 * {@link DeleteBuilder}.
 *
 * <p>Additional non-key predicates may be chained, and {@link #build()} freezes the builder into an
 * immutable {@link DeleteCondition}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class ConditionalDeleteBuilder<E> extends AbstractConditions<E, ConditionalDeleteBuilder<E>> {
    ConditionalDeleteBuilder(BuilderState<E> state) {
        super(state);
    }

    @Override
    void validateConditionField(FieldMetadata field) {
        DeleteBuilder.rejectKeyField(field);
    }

    @Override
    ConditionalDeleteBuilder<E> next() {
        return this;
    }

    /**
     * Freezes the builder and produces an immutable {@link DeleteCondition} carrying all declared
     * guard predicates.
     *
     * @return immutable conditional delete guard token
     */
    public DeleteCondition<E> build() {
        mutable();
        var spec = new DeleteSpec<>(getEntityType(), getConditions());
        freeze();
        return new DeleteCondition<>(spec);
    }
}
