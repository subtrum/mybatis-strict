package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.apache.ibatis.mapping.ResultFlag;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.session.Configuration;

final class ResultMappings {
    private final Configuration configuration;
    private final ConcurrentHashMap<Key, ResultMap> cache = new ConcurrentHashMap<>();

    ResultMappings(Configuration configuration) {
        this.configuration = configuration;
    }

    ResultMap scalar(Class<?> type) {
        Key key = new Key(type, type, List.of());
        return cache.computeIfAbsent(key, this::createScalar);
    }

    private ResultMap createScalar(Key key) {
        Class<?> type = key.getTarget();
        String id = "strict:scalar:" + type.getName();
        return new ResultMap.Builder(configuration, id, type, List.of()).build();
    }

    ResultMap forSelect(EntityMetadata entity, RowMapping<?, ?> rowMapping) {
        List<String> properties = rowMapping.getProperties();
        if (properties.isEmpty()) {
            properties =
                    entity.getFields().stream().map(FieldMetadata::getProperty).collect(Collectors.toList());
        }
        Class<?> target = rowMapping.getResultType();
        if (rowMapping.getMode() == RowMapping.Mode.PART) {
            target = Map.class;
        }
        Key key = new Key(entity.getType(), target, properties);
        return cache.computeIfAbsent(key, missing -> create(missing, entity));
    }

    private ResultMap create(Key key, EntityMetadata entity) {
        List<ResultMapping> mappings = new ArrayList<>();
        for (String property : key.getProperties()) {
            var field = entity.getField(property);
            var mapping = new ResultMapping.Builder(configuration, property, property, field.getType());
            if (field.isId()) {
                mapping.flags(List.of(ResultFlag.ID));
            }
            mappings.add(mapping.build());
        }
        return new ResultMap.Builder(configuration, "strict:" + key, key.getTarget(), mappings, false).build();
    }

    private static final class Key {
        private final Class<?> entity;
        private final Class<?> target;
        private final List<String> properties;

        private Key(Class<?> entity, Class<?> target, List<String> properties) {
            this.entity = entity;
            this.target = target;
            this.properties = properties;
        }

        Class<?> getEntity() {
            return entity;
        }

        Class<?> getTarget() {
            return target;
        }

        List<String> getProperties() {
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
            Key that = (Key) other;
            return Objects.equals(entity, that.getEntity())
                    && Objects.equals(target, that.getTarget())
                    && Objects.equals(properties, that.getProperties());
        }

        @Override
        public int hashCode() {
            return Objects.hash(entity, target, properties);
        }

        @Override
        public String toString() {
            return "Key[" + "entity=" + entity + ", target=" + target + ", properties=" + properties + "]";
        }
    }
}
