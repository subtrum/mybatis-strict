package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.DeleteSpec;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;

/**
 * Immutable additional delete-guard predicate token bound to an entity type, produced by
 * {@link DeleteBuilder#keyOnly()} or {@link ConditionalDeleteBuilder#build()}.
 *
 * <p>Always paired with mandatory primary key (and partition key on partitioned tables) parameters
 * on {@code IdMapper.deleteBy*} or {@code PartitionMapper.deleteBy*}. Instances are immutable and
 * may be safely reused across calls.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class DeleteCondition<E> extends AbstractRequest<DeleteSpec<E>> {
    static {
        QueryAccess.registerDelete(DeleteCondition.class, request -> ((DeleteCondition<?>) request).payload());
    }

    DeleteCondition(DeleteSpec<E> spec) {
        super(spec, "spec");
    }
}
