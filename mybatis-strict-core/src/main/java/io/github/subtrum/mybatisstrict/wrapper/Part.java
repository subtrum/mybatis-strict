package io.github.subtrum.mybatisstrict.wrapper;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;

/**
 * Dynamic read-only column view returned by {@link Wrapper#ofPartSelect(Class)}. Reading an
 * unselected property throws an exception.
 *
 * @param <E> persistent entity type whose columns were projected
 */
public interface Part<E> {
    /**
     * Returns the selected column value, or {@code null} if the selected column holds SQL NULL.
     *
     * @param <V> property value type
     * @param getter entity JavaBean getter identifying a selected column
     * @return column value, or {@code null} when SQL NULL
     */
    <V> @Nullable V get(@NotNull Getter<E, V> getter);

    /**
     * Returns the non-null value of a selected column, throwing an exception if the column was not
     * selected or holds SQL NULL.
     *
     * @param <V> property value type
     * @param getter entity JavaBean getter identifying a selected non-null column
     * @return non-null column value
     */
    <V> @NotNull V getRequired(@NotNull Getter<E, V> getter);
}
