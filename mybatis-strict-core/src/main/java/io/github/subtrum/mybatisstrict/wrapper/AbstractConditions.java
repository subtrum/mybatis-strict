package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.Condition;
import io.github.subtrum.mybatisstrict.internal.query.Condition.Operator;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Shared base class supplying validated type-safe {@code WHERE} predicates for query and update
 * builders.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 * @param <S> fluent builder type returned after appending a predicate
 */
public abstract class AbstractConditions<E, S> {
    private final BuilderState<E> state;

    AbstractConditions(Class<E> type) {
        this(new BuilderState<>(type));
    }

    AbstractConditions(BuilderState<E> state) {
        this.state = state;
    }

    final BuilderState<E> getState() {
        return state;
    }

    final Class<E> getEntityType() {
        return state.getEntityType();
    }

    final List<Condition> getConditions() {
        return state.getConditions();
    }

    final void mutable() {
        state.mutable();
    }

    final void freeze() {
        state.freeze();
    }

    final FieldMetadata field(Getter<E, ?> getter) {
        FieldMetadata resolved = state.field(getter);
        validateConditionField(resolved);
        return resolved;
    }

    void validateConditionField(FieldMetadata field) {}

    abstract S next();

    private <V> S compare(Getter<E, V> getter, Operator operator, V value) {
        var f = field(getter);
        f.check(value);
        getConditions().add(new Condition(f.getProperty(), operator, List.of(value)));
        return next();
    }

    /**
     * Appends an equality predicate ({@code column = value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null comparison value
     * @return next fluent builder state
     */
    public <V> S eq(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.EQ, value);
    }

    /**
     * Appends an inequality predicate ({@code column <> value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null comparison value
     * @return next fluent builder state
     */
    public <V> S ne(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.NE, value);
    }

    /**
     * Appends a strictly-greater-than predicate ({@code column > value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null lower bound (exclusive)
     * @return next fluent builder state
     */
    public <V> S gt(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.GT, value);
    }

    /**
     * Appends a greater-than-or-equal predicate ({@code column >= value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null lower bound (inclusive)
     * @return next fluent builder state
     */
    public <V> S ge(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.GE, value);
    }

    /**
     * Appends a strictly-less-than predicate ({@code column < value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null upper bound (exclusive)
     * @return next fluent builder state
     */
    public <V> S lt(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.LT, value);
    }

    /**
     * Appends a less-than-or-equal predicate ({@code column <= value}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param value non-null upper bound (inclusive)
     * @return next fluent builder state
     */
    public <V> S le(@NotNull Getter<E, V> field, @NotNull V value) {
        return compare(field, Operator.LE, value);
    }

    /**
     * Appends an inclusive range predicate ({@code column BETWEEN start AND end}).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param start inclusive lower bound
     * @param end inclusive upper bound (must be {@code >= start} when comparable)
     * @return next fluent builder state
     */
    @SuppressWarnings("unchecked")
    public <V> S between(@NotNull Getter<E, V> field, @NotNull V start, @NotNull V end) {
        var f = field(field);
        f.check(start);
        f.check(end);
        if (start instanceof Comparable<?> comparableStart
                && ((Comparable<Object>) comparableStart).compareTo(end) > 0) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(
                    "BETWEEN start must be <= end for " + f.getProperty() + ": " + start + " > " + end);
        }
        getConditions().add(new Condition(f.getProperty(), Operator.BETWEEN, List.of(start, end)));
        return next();
    }

    private <V> S inValues(Getter<E, V> getter, Operator operator, Collection<V> values) {
        var f = field(getter);
        if (values == null) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument("IN collection must not be null");
        }
        if (values.isEmpty()) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument("IN collection must not be empty");
        }
        if (values.size() > 200) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument("IN collection exceeds 200 items");
        }
        List<Object> copied = new ArrayList<>(values.size());
        for (V value : values) {
            f.check(value);
            copied.add(value);
        }
        getConditions().add(new Condition(f.getProperty(), operator, copied));
        return next();
    }

    /**
     * Appends a bounded {@code IN (...)} membership predicate (1..200 non-null items).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param values non-empty collection of at most 200 non-null values
     * @return next fluent builder state
     */
    public <V> S in(@NotNull Getter<E, V> field, @NotEmpty @Size(max = 200) Collection<@NotNull V> values) {
        return inValues(field, Operator.IN, values);
    }

    /**
     * Appends a bounded {@code NOT IN (...)} exclusion predicate (1..200 non-null items).
     *
     * @param <V> property value type
     * @param field entity getter referencing the column
     * @param values non-empty collection of at most 200 non-null values
     * @return next fluent builder state
     */
    public <V> S notIn(@NotNull Getter<E, V> field, @NotEmpty @Size(max = 200) Collection<@NotNull V> values) {
        return inValues(field, Operator.NOT_IN, values);
    }

    /**
     * Appends an {@code IS NULL} predicate.
     *
     * @param field entity getter referencing the column
     * @return next fluent builder state
     */
    public S isNull(@NotNull Getter<E, ?> field) {
        var f = field(field);
        getConditions().add(new Condition(f.getProperty(), Operator.IS_NULL, List.of()));
        return next();
    }

    /**
     * Appends an {@code IS NOT NULL} predicate.
     *
     * @param field entity getter referencing the column
     * @return next fluent builder state
     */
    public S isNotNull(@NotNull Getter<E, ?> field) {
        var f = field(field);
        getConditions().add(new Condition(f.getProperty(), Operator.IS_NOT_NULL, List.of()));
        return next();
    }

    /**
     * Prefix match ({@code LIKE 'prefix%'}) that can use B-tree indexes. Full wildcard {@code like}
     * and suffix matching are intentionally not exposed to prevent unindexed scans.
     *
     * @param field entity getter referencing a {@code @DbString} or {@code @DbText} column
     * @param prefix non-empty prefix text (SQL wildcard characters are automatically escaped)
     * @return next fluent builder state
     */
    public S likePrefix(@NotNull Getter<E, String> field, @NotEmpty String prefix) {
        var f = field(field);
        if (f.getKind() != FieldMetadata.ColumnKind.STRING && f.getKind() != FieldMetadata.ColumnKind.TEXT) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(
                    "likePrefix requires a STRING or TEXT column: " + f.getProperty());
        }
        f.check(prefix);
        if (prefix.isEmpty()) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument("LIKE text cannot be empty");
        }
        String escaped = prefix.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        getConditions().add(new Condition(f.getProperty(), Operator.LIKE, List.of(escaped + "%")));
        return next();
    }
}
