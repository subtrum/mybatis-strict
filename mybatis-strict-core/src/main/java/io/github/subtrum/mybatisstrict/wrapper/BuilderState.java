package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.lambda.LambdaResolver;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.Condition;
import java.util.ArrayList;
import java.util.List;

/** Shared mutable state for a single-use Wrapper builder chain. */
final class BuilderState<E> {
    private final Class<E> entityType;
    private final EntityMetadata metadata;
    private final List<Condition> conditions;
    private boolean built;

    BuilderState(Class<E> type) {
        if (type == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("entityType must not be null");
        }
        this.entityType = type;
        this.metadata = EntityMetadata.forProperties(type);
        this.conditions = new ArrayList<>();
    }

    private BuilderState(Class<E> entityType, EntityMetadata metadata, List<Condition> conditions) {
        this.entityType = entityType;
        this.metadata = metadata;
        this.conditions = conditions;
    }

    Class<E> getEntityType() {
        return entityType;
    }

    EntityMetadata getMetadata() {
        return metadata;
    }

    List<Condition> getConditions() {
        return conditions;
    }

    void mutable() {
        if (built) {
            throw StrictErrorCode.MS_Q_0002.illegalState("Builder already built");
        }
    }

    void freeze() {
        mutable();
        built = true;
    }

    BuilderState<E> branch() {
        freeze();
        return new BuilderState<>(entityType, metadata, new ArrayList<>(conditions));
    }

    FieldMetadata field(Getter<E, ?> getter) {
        mutable();
        return metadata.getField(LambdaResolver.property(entityType, getter));
    }
}
