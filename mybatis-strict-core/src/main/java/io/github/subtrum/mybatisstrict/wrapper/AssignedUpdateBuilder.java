package io.github.subtrum.mybatisstrict.wrapper;

import jakarta.validation.constraints.NotNull;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Intermediate update builder obtained after declaring at least one {@code SET} assignment on
 * {@link UpdateBuilder}.
 *
 * <p>Callers may append additional {@link #set(Getter, Object)} / {@link #setNull(Getter)}
 * assignments, then must add at least one {@code WHERE} predicate to transition to
 * {@link ConditionalUpdateBuilder} before invoking {@code expect} / {@code expectOne}.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class AssignedUpdateBuilder<E> extends AbstractConditions<E, ConditionalUpdateBuilder<E>> {
    private final Map<String, Object> assignments;

    AssignedUpdateBuilder(BuilderState<E> state, Map<String, Object> assignments) {
        super(state);
        this.assignments = assignments;
    }

    /**
     * Assigns an additional validated non-null value to a writable non-key entity column.
     *
     * @param <V> property value type
     * @param field entity getter referencing a writable non-key column
     * @param value non-null replacement value
     * @return this builder for chaining
     */
    public <V> AssignedUpdateBuilder<E> set(@NotNull Getter<E, V> field, @NotNull V value) {
        UpdateBuilder.assign(getState(), assignments, field, value, false);
        return this;
    }

    /**
     * Assigns SQL NULL explicitly to an additional writable nullable non-key property.
     *
     * @param field entity getter referencing a nullable non-key column
     * @return this builder for chaining
     */
    public AssignedUpdateBuilder<E> setNull(@NotNull Getter<E, ?> field) {
        UpdateBuilder.assign(getState(), assignments, field, null, true);
        return this;
    }

    @Override
    ConditionalUpdateBuilder<E> next() {
        return new ConditionalUpdateBuilder<>(getState().branch(), new LinkedHashMap<>(assignments));
    }
}
