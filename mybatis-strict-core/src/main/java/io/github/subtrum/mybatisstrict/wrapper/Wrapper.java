package io.github.subtrum.mybatisstrict.wrapper;

import jakarta.validation.constraints.NotNull;

/**
 * Entry point for building type-safe, immutable query, update, and key-bound delete-condition
 * specifications using unbound JavaBean getter method references (such as
 * {@code UserEntity::getStatus}).
 *
 * <p>Every builder is single-use and freezes permanently once branched or terminated. Queries must
 * either declare at least one predicate or explicitly acknowledge an unfiltered scan via
 * {@code noWhere()} (non-partitioned entities only); updates always require {@code SET},
 * {@code WHERE}, and expected row count; delete conditions require at least one non-key predicate
 * or explicit {@code keyOnly()}.
 */
public final class Wrapper {
    private Wrapper() {}

    /**
     * Creates a full-entity query builder returning {@code E} rows.
     *
     * @param <E> persistent entity type annotated with {@code @DbTable}
     * @param type entity class
     * @return unfiltered entity query builder
     */
    public static <E> SelectBuilder<E> ofSelect(@NotNull Class<E> type) {
        return new SelectBuilder<>(type);
    }

    /**
     * Creates a row projection builder selecting entity columns matching JavaBean {@code rowType}.
     *
     * @param <E> persistent entity type annotated with {@code @DbTable}
     * @param <R> projected read-only row JavaBean type
     * @param type entity class
     * @param rowType projected row class
     * @return unfiltered row projection query builder
     */
    public static <E, R> RowSelectBuilder<E, R> ofSelect(@NotNull Class<E> type, @NotNull Class<R> rowType) {
        return new RowSelectBuilder<>(type, rowType);
    }

    /**
     * Creates a dynamic partial-column projection builder requiring {@link PartSelectBuilder#select}.
     *
     * @param <E> persistent entity type annotated with {@code @DbTable}
     * @param type entity class
     * @return partial projection entry builder
     */
    public static <E> PartSelectBuilder<E> ofPartSelect(@NotNull Class<E> type) {
        return new PartSelectBuilder<>(type);
    }

    /**
     * Creates an update builder requiring explicit {@code SET}, {@code WHERE}, and expected row count.
     *
     * @param <E> persistent entity type annotated with {@code @DbTable}
     * @param type entity class
     * @return conditional update builder
     */
    public static <E> UpdateBuilder<E> ofUpdate(@NotNull Class<E> type) {
        return new UpdateBuilder<>(type);
    }

    /**
     * Creates a key-bound delete-condition builder requiring either at least one non-key
     * {@code WHERE} predicate ({@code build()}) or explicit {@link DeleteBuilder#keyOnly()}.
     *
     * @param <E> persistent entity type annotated with {@code @DbTable}
     * @param type entity class
     * @return delete-condition entry builder
     */
    public static <E> DeleteBuilder<E> ofDelete(@NotNull Class<E> type) {
        return new DeleteBuilder<>(type);
    }
}
