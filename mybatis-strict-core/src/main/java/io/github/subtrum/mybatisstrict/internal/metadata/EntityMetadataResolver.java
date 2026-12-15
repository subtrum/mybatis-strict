package io.github.subtrum.mybatisstrict.internal.metadata;

import java.util.concurrent.ConcurrentHashMap;

public final class EntityMetadataResolver {
    private final boolean underscore;
    private final ConcurrentHashMap<Class<?>, EntityMetadata> cache = new ConcurrentHashMap<>();

    public EntityMetadataResolver(boolean underscore) {
        this.underscore = underscore;
    }

    public EntityMetadata resolve(Class<?> type) {
        return cache.computeIfAbsent(type, t -> new EntityMetadata(t, underscore));
    }
}
