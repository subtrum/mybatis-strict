package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.reflection.DefaultReflectorFactory;
import org.apache.ibatis.reflection.MetaClass;
import org.apache.ibatis.reflection.ReflectorFactory;

public final class RowMappingResolver {
    private static final ReflectorFactory REFLECTOR_FACTORY = new DefaultReflectorFactory();
    private static final ClassValue<ClassValue<RowMapping<?, ?>>> MODEL_CACHE = new ClassValue<>() {
        @Override
        protected ClassValue<RowMapping<?, ?>> computeValue(Class<?> entityType) {
            EntityMetadata entity = EntityMetadata.forProperties(entityType);
            return new ClassValue<>() {
                @Override
                protected RowMapping<?, ?> computeValue(Class<?> resultType) {
                    return buildModelMapping(entity, entityType, resultType);
                }
            };
        }
    };

    private RowMappingResolver() {}

    @SuppressWarnings("unchecked")
    public static <E, R> RowMapping<E, R> row(Class<E> type, Class<R> resultType) {
        if (type == null) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("entityType must not be null");
        }
        if (resultType == null) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("resultType must not be null");
        }
        return (RowMapping<E, R>) MODEL_CACHE.get(type).get(resultType);
    }

    private static <E, R> RowMapping<E, R> buildModelMapping(
            EntityMetadata entity, Class<E> type, Class<R> resultType) {
        validateResultType(resultType);
        Map<String, Class<?>> fields = collectResultFields(resultType);
        validateProjectedFields(entity, resultType, fields);
        return new RowMapping<>(type, resultType, RowMapping.Mode.ROW, List.copyOf(fields.keySet()));
    }

    private static void validateResultType(Class<?> resultType) {
        if (resultType.isInterface() || Modifier.isAbstract(resultType.getModifiers())) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("Result model must be concrete");
        }
        try {
            if (!resultType.getDeclaredConstructor().trySetAccessible()) {
                throw StrictErrorCode.MS_B_0014.illegalArgument(
                        "Result JavaBean constructor is inaccessible: " + resultType.getName());
            }
        } catch (NoSuchMethodException e) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("Result JavaBean requires a no-argument constructor", e);
        }
    }

    private static Map<String, Class<?>> collectResultFields(Class<?> resultType) {
        Map<String, Class<?>> fields = new LinkedHashMap<>();
        for (Class<?> c = resultType; c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) {
                    continue;
                }
                if (Modifier.isFinal(f.getModifiers())) {
                    throw StrictErrorCode.MS_B_0014.illegalArgument("Result field must not be final: " + f);
                }
                if (fields.putIfAbsent(f.getName(), f.getType()) != null) {
                    throw StrictErrorCode.MS_B_0014.illegalArgument("Shadowed result field: " + f);
                }
            }
        }
        if (fields.isEmpty()) {
            throw StrictErrorCode.MS_B_0014.illegalArgument("Result model has no fields");
        }
        return fields;
    }

    private static void validateProjectedFields(
            EntityMetadata entity, Class<?> resultType, Map<String, Class<?>> fields) {
        MetaClass access = MetaClass.forClass(resultType, REFLECTOR_FACTORY);
        for (var entry : fields.entrySet()) {
            String property = entry.getKey();
            Class<?> declaredType = entry.getValue();
            String location = resultType.getName() + "." + property;
            FieldMetadata source = entity.getField(property);
            if (source.getType() != FieldMetadata.box(declaredType)) {
                throw StrictErrorCode.MS_B_0014.illegalArgument("Result field type mismatch: " + location);
            }
            if (!access.hasSetter(property)) {
                throw StrictErrorCode.MS_B_0014.illegalArgument("Result property is not writable: " + location);
            }
            Class<?> writeType = access.getSetterType(property);
            if (!FieldMetadata.box(writeType).isAssignableFrom(source.getType())) {
                throw StrictErrorCode.MS_B_0014.illegalArgument(String.format(
                        "Result setter type mismatch: %s accepts %s, but the entity supplies %s",
                        location, writeType.getTypeName(), source.getType().getTypeName()));
            }
            if (!source.isPrimitive() && (declaredType.isPrimitive() || writeType.isPrimitive())) {
                throw StrictErrorCode.MS_B_0014.illegalArgument(
                        "Nullable entity property cannot be projected to a primitive: " + location);
            }
        }
    }
}
