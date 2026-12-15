package io.github.subtrum.mybatisstrict.mapper;

import io.github.subtrum.mybatisstrict.wrapper.DeleteCondition;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/**
 * Operations keyed by the {@code Long} ID of a non-partitioned entity.
 *
 * @param <E> the mapped {@code @DbTable} entity type
 */
public interface IdMapper<E> extends EntityMapper<E> {
    /**
     * Loads a single entity by primary key.
     *
     * @param id non-null primary key
     * @return the matching entity, or {@code null} when absent
     */
    @Nullable
    E selectById(@NotNull Long id);

    /**
     * Loads a required single entity by primary key, raising {@code RecordNotFoundException}
     * ({@code MS-R-0001}, preserved in the cause chain of {@code PersistenceException} /
     * {@code MyBatisSystemException}) when absent.
     *
     * @param id non-null primary key
     * @return the non-null matching entity
     */
    @NotNull
    E selectRequiredById(@NotNull Long id);

    /**
     * Loads up to 200 entities by primary key. Returns existing rows only; result order is
     * unspecified.
     *
     * @param ids non-empty set of up to 200 non-null IDs
     * @return non-null list of found entities
     */
    @NotNull
    List<@NotNull E> selectByIdsMax200(@NotEmpty @Size(max = 200) Set<@NotNull Long> ids);

    /**
     * Loads entities by primary key in consecutive batches of up to 200 IDs.
     *
     * @param ids non-empty set of non-null IDs
     * @return non-null list of found entities
     */
    @NotNull
    List<@NotNull E> selectByIdsSplit(@NotEmpty Set<@NotNull Long> ids);

    /**
     * Deletes a single row by primary key and explicit delete guard condition, asserting that
     * exactly one row is deleted.
     *
     * @param id non-null primary key
     * @param condition non-null additional delete condition (or {@code Wrapper.ofDelete(E.class).keyOnly()})
     */
    void deleteById(@NotNull Long id, @NotNull DeleteCondition<E> condition);

    /**
     * Deletes up to 200 rows by primary key and explicit delete guard condition, asserting that the
     * JDBC delete count equals {@code ids.size()}.
     *
     * @param ids non-empty set of up to 200 non-null IDs
     * @param condition non-null additional delete condition (or {@code Wrapper.ofDelete(E.class).keyOnly()})
     */
    void deleteByIdsMax200(@NotEmpty @Size(max = 200) Set<@NotNull Long> ids, @NotNull DeleteCondition<E> condition);

    /**
     * Deletes rows by primary key and explicit delete guard condition in consecutive batches of up
     * to 200 IDs in the caller's transaction, asserting each batch count and stopping at the first
     * failure.
     *
     * @param ids non-empty set of non-null IDs
     * @param condition non-null additional delete condition (or {@code Wrapper.ofDelete(E.class).keyOnly()})
     */
    void deleteByIdsSplit(@NotEmpty Set<@NotNull Long> ids, @NotNull DeleteCondition<E> condition);
}
