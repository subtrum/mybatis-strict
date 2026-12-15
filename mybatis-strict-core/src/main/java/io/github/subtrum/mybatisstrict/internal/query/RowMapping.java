package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.List;
import java.util.Objects;

/** Describes how each projected row is mapped from an Entity table. */
public final class RowMapping<E, R> {
    public enum Mode {
        ENTITY,
        PART,
        ROW
    }

    private final Class<E> entityType;
    private final Class<R> resultType;
    private final Mode mode;
    private final List<String> properties;

    public RowMapping(Class<E> entityType, Class<R> resultType, Mode mode, List<String> properties) {
        if (entityType == null) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("entityType must not be null");
        }
        if (resultType == null) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("resultType must not be null");
        }
        if (mode == null) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("mode must not be null");
        }
        this.entityType = entityType;
        this.resultType = resultType;
        this.mode = mode;
        this.properties = List.copyOf(properties);
    }

    public Class<E> getEntityType() {
        return entityType;
    }

    public Class<R> getResultType() {
        return resultType;
    }

    public Mode getMode() {
        return mode;
    }

    public List<String> getProperties() {
        return properties;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        RowMapping<?, ?> that = (RowMapping<?, ?>) other;
        return Objects.equals(entityType, that.getEntityType())
                && Objects.equals(resultType, that.getResultType())
                && mode == that.getMode()
                && Objects.equals(properties, that.getProperties());
    }

    @Override
    public int hashCode() {
        return Objects.hash(entityType, resultType, mode, properties);
    }

    @Override
    public String toString() {
        return mode + ":" + resultType.getName() + ":" + properties;
    }
}
