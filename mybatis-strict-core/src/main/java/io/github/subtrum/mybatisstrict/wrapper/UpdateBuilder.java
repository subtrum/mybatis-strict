package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import jakarta.validation.constraints.NotNull;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Single-use entry builder for updates returned by {@link Wrapper#ofUpdate(Class)}.
 *
 * <p>Enforces SQL clause ordering at compile time: callers must declare at least one {@code SET}
 * assignment ({@link #set(Getter, Object)} or {@link #setNull(Getter)}) to obtain an
 * {@link AssignedUpdateBuilder}, then add at least one {@code WHERE} predicate to obtain a
 * {@link ConditionalUpdateBuilder} exposing {@code expect} / {@code expectOne}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class UpdateBuilder<E> {
    private final BuilderState<E> state;

    UpdateBuilder(Class<E> type) {
        this.state = new BuilderState<>(type);
    }

    /**
     * Assigns the first validated non-null value to a writable non-key entity column.
     *
     * @param <V> property value type
     * @param field entity getter referencing a writable non-key column
     * @param value non-null replacement value
     * @return update builder ready for additional assignments or {@code WHERE} predicates
     */
    public <V> AssignedUpdateBuilder<E> set(@NotNull Getter<E, V> field, @NotNull V value) {
        Map<String, Object> assignments = new LinkedHashMap<>();
        assign(state, assignments, field, value, false);
        return new AssignedUpdateBuilder<>(state.branch(), assignments);
    }

    /**
     * Assigns SQL NULL explicitly to a writable nullable non-key property.
     *
     * @param field entity getter referencing a nullable non-key column
     * @return update builder ready for additional assignments or {@code WHERE} predicates
     */
    public AssignedUpdateBuilder<E> setNull(@NotNull Getter<E, ?> field) {
        Map<String, Object> assignments = new LinkedHashMap<>();
        assign(state, assignments, field, null, true);
        return new AssignedUpdateBuilder<>(state.branch(), assignments);
    }

    static <E> void assign(
            BuilderState<E> state,
            Map<String, Object> assignments,
            Getter<E, ?> getter,
            Object value,
            boolean nullValue) {
        state.mutable();
        var f = state.field(getter);
        if (f.isId() || f.isPartitionKey()) {
            throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot update key: " + f.getProperty());
        }
        if (f.isReadOnly()) {
            throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot update read-only field: " + f.getProperty());
        }
        if (nullValue && !f.isNullable()) {
            throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot set non-null field to null: " + f.getProperty());
        }
        if (assignments.containsKey(f.getProperty())) {
            throw StrictErrorCode.MS_Q_0005.illegalArgument("Duplicate SET: " + f.getProperty());
        }
        if (!nullValue) {
            f.check(value);
        }
        assignments.put(f.getProperty(), value);
    }
}
