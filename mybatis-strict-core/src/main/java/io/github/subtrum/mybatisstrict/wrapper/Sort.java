package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * Ordering specification created with JavaBean getter method references.
 *
 * @param <E> persistent entity type being ordered
 */
public final class Sort<E> {
    private final boolean ascending;
    private final List<Getter<E, ?>> fields;

    private Sort(boolean ascending, List<Getter<E, ?>> fields) {
        this.ascending = ascending;
        this.fields = List.copyOf(fields);
    }

    /**
     * Creates an ascending sort specification across one or more entity fields.
     *
     * @param <E> persistent entity type
     * @param fields non-empty entity getter references ordered by priority
     * @return ascending sort specification
     */
    @SafeVarargs
    public static <E> Sort<E> asc(@NotEmpty Getter<E, ?>... fields) {
        return create(true, fields);
    }

    /**
     * Creates a descending sort specification across one or more entity fields.
     *
     * @param <E> persistent entity type
     * @param fields non-empty entity getter references ordered by priority
     * @return descending sort specification
     */
    @SafeVarargs
    public static <E> Sort<E> desc(@NotEmpty Getter<E, ?>... fields) {
        return create(false, fields);
    }

    @SafeVarargs
    private static <E> Sort<E> create(boolean ascending, Getter<E, ?>... fields) {
        if (fields == null || fields.length == 0) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Sort requires at least one field");
        }
        for (Getter<E, ?> field : fields) {
            if (field == null) {
                throw StrictErrorCode.MS_Q_0003.illegalArgument("Sort field must not be null");
            }
        }
        return new Sort<>(ascending, List.of(fields));
    }

    boolean isAscending() {
        return ascending;
    }

    List<Getter<E, ?>> getFields() {
        return fields;
    }
}
