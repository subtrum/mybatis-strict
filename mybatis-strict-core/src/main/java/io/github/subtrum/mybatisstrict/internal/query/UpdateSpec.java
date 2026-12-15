package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class UpdateSpec<E> {
    private final Class<E> entityType;
    private final List<Condition> conditions;
    private final Map<String, Object> assignments;
    private final int expectedRows;

    public UpdateSpec(
            Class<E> entityType, List<Condition> conditions, Map<String, Object> assignments, int expectedRows) {
        if (entityType == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("entityType must not be null");
        }
        conditions = List.copyOf(conditions);
        assignments = Collections.unmodifiableMap(new LinkedHashMap<>(assignments));
        if (expectedRows < 1) {
            throw StrictErrorCode.MS_Q_0005.illegalArgument("expect must be >= 1");
        }
        if (conditions.isEmpty() || assignments.isEmpty()) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("UPDATE requires SET and WHERE");
        }
        EntityMetadata meta = EntityMetadata.forProperties(entityType);
        PartitionPolicy.requirePartition(meta, conditions);
        for (var assignment : assignments.entrySet()) {
            String property = assignment.getKey();
            var field = meta.getField(property);
            if (field.isId() || field.isPartitionKey()) {
                throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot update key field: " + property);
            }
            if (field.isReadOnly()) {
                throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot update read-only field: " + property);
            }
            Object value = assignment.getValue();
            if (value == null) {
                if (!field.isNullable()) {
                    throw StrictErrorCode.MS_Q_0005.illegalArgument("Cannot set non-null field to null: " + property);
                }
            } else {
                field.check(value);
            }
        }
        this.entityType = entityType;
        this.conditions = conditions;
        this.assignments = assignments;
        this.expectedRows = expectedRows;
    }

    public Class<E> getEntityType() {
        return entityType;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    public Map<String, Object> getAssignments() {
        return assignments;
    }

    public int getExpectedRows() {
        return expectedRows;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        UpdateSpec<?> that = (UpdateSpec<?>) other;
        return expectedRows == that.getExpectedRows()
                && Objects.equals(entityType, that.getEntityType())
                && Objects.equals(conditions, that.getConditions())
                && Objects.equals(assignments, that.getAssignments());
    }

    @Override
    public int hashCode() {
        return Objects.hash(entityType, conditions, assignments, expectedRows);
    }

    @Override
    public String toString() {
        return "UpdateSpec[entityType="
                + entityType
                + ", conditions="
                + conditions
                + ", assignments="
                + assignments
                + ", expectedRows="
                + expectedRows
                + "]";
    }
}
