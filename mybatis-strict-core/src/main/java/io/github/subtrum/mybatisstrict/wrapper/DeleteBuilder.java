package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.DeleteSpec;
import java.util.List;

/**
 * Single-use entry builder for key-bound delete guard predicates returned by
 * {@link Wrapper#ofDelete(Class)}.
 *
 * <p>Callers must either append at least one non-key {@code WHERE} predicate ({@code eq}, {@code ne},
 * {@code in}, {@code isNull}, etc.) to obtain a {@link ConditionalDeleteBuilder} exposing
 * {@link ConditionalDeleteBuilder#build()}, or explicitly call {@link #keyOnly()} to produce an
 * immutable {@link DeleteCondition} without additional predicates beyond the mandatory key(s).
 *
 * <p>Targeting {@code @DbId} or {@code @DbPartitionKey} columns is forbidden because keys are always
 * enforced directly by {@code IdMapper.deleteBy*} and {@code PartitionMapper.deleteBy*}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class DeleteBuilder<E> extends AbstractConditions<E, ConditionalDeleteBuilder<E>> {
    DeleteBuilder(Class<E> type) {
        super(type);
    }

    static void rejectKeyField(FieldMetadata field) {
        if (field.isId() || field.isPartitionKey()) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(
                    "Delete condition cannot target key field: " + field.getProperty());
        }
    }

    @Override
    void validateConditionField(FieldMetadata field) {
        rejectKeyField(field);
    }

    /**
     * Explicitly acknowledges deleting solely by the mandatory primary key (and partition key on
     * partitioned tables) without extra guard predicates, freezing this builder into an immutable
     * {@link DeleteCondition}.
     *
     * @return immutable key-only delete condition token
     */
    public DeleteCondition<E> keyOnly() {
        mutable();
        var spec = new DeleteSpec<>(getEntityType(), List.of());
        freeze();
        return new DeleteCondition<>(spec);
    }

    @Override
    ConditionalDeleteBuilder<E> next() {
        return new ConditionalDeleteBuilder<>(getState().branch());
    }
}
