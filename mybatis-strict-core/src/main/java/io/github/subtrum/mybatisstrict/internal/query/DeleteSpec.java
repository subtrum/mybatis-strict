package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import java.util.List;
import java.util.Objects;

public final class DeleteSpec<E> {
    private final Class<E> entityType;
    private final List<Condition> conditions;

    public DeleteSpec(Class<E> entityType, List<Condition> conditions) {
        if (entityType == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("entityType must not be null");
        }
        if (conditions == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("conditions must not be null");
        }
        List<Condition> copied = List.copyOf(conditions);
        EntityMetadata meta = EntityMetadata.forProperties(entityType);
        for (Condition condition : copied) {
            FieldMetadata field = meta.getField(condition.getProperty());
            if (field.isId() || field.isPartitionKey()) {
                throw StrictErrorCode.MS_Q_0004.illegalArgument(
                        "Delete condition cannot target key field: " + field.getProperty());
            }
        }
        this.entityType = entityType;
        this.conditions = copied;
    }

    public Class<E> getEntityType() {
        return entityType;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        DeleteSpec<?> that = (DeleteSpec<?>) other;
        return Objects.equals(entityType, that.getEntityType()) && Objects.equals(conditions, that.getConditions());
    }

    @Override
    public int hashCode() {
        return Objects.hash(entityType, conditions);
    }

    @Override
    public String toString() {
        return "DeleteSpec[entityType=" + entityType + ", conditions=" + conditions + "]";
    }
}
