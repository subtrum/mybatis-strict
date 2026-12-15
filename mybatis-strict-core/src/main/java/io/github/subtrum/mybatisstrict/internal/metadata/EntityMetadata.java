package io.github.subtrum.mybatisstrict.internal.metadata;

import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class EntityMetadata {
    private static final Pattern VALID_TABLE = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final ClassValue<EntityMetadata> PROPERTY_CACHE = new ClassValue<>() {
        @Override
        protected EntityMetadata computeValue(Class<?> type) {
            return new EntityMetadata(type, false, false);
        }
    };

    private final Class<?> type;
    private final String table;
    private final List<FieldMetadata> fields;
    private final Map<String, FieldMetadata> properties;
    private final FieldMetadata id;
    private final FieldMetadata partition;

    public EntityMetadata(Class<?> type, boolean underscore) {
        this(type, underscore, true);
    }

    /** Resolves Java properties for a wrapper before a Mapper Configuration is available. */
    public static EntityMetadata forProperties(Class<?> type) {
        return PROPERTY_CACHE.get(type);
    }

    private EntityMetadata(Class<?> type, boolean underscore, boolean resolveColumns) {
        this.type = type;
        this.table = resolveTable(type);
        validateConcreteBean(type);
        Map<String, FieldMetadata> found = collectFields(type, underscore, resolveColumns);
        this.fields = List.copyOf(found.values());
        this.properties = Map.copyOf(found);
        this.id = resolveId(type, this.fields);
        this.partition = resolvePartition(type, this.fields, this.id);
    }

    private static String resolveTable(Class<?> type) {
        DbTable mapping = type.getAnnotation(DbTable.class);
        if (mapping == null) {
            throw StrictErrorCode.MS_B_0005.illegalArgument("Missing @DbTable: " + type.getName());
        }
        String table = mapping.value();
        if (!VALID_TABLE.matcher(table).matches()) {
            throw StrictErrorCode.MS_B_0005.illegalArgument("Invalid table name: " + table);
        }
        return table;
    }

    private static void validateConcreteBean(Class<?> type) {
        if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
            throw StrictErrorCode.MS_B_0005.illegalArgument("Entity must be a mutable JavaBean: " + type);
        }
        try {
            if (!type.getDeclaredConstructor().trySetAccessible()) {
                throw StrictErrorCode.MS_B_0005.illegalArgument(
                        "Entity constructor is inaccessible: " + type.getName());
            }
        } catch (NoSuchMethodException e) {
            throw StrictErrorCode.MS_B_0005.illegalArgument("Entity requires a no-argument constructor: " + type, e);
        }
    }

    private static Map<String, FieldMetadata> collectFields(Class<?> type, boolean underscore, boolean resolveColumns) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
            hierarchy.add(0, c);
        }
        Map<String, FieldMetadata> found = new LinkedHashMap<>();
        Set<String> columns = new HashSet<>();
        for (Class<?> c : hierarchy) {
            for (Field f : c.getDeclaredFields()) {
                processDeclaredField(f, underscore, resolveColumns, found, columns);
            }
        }
        return found;
    }

    private static void processDeclaredField(
            Field f,
            boolean underscore,
            boolean resolveColumns,
            Map<String, FieldMetadata> found,
            Set<String> columns) {
        if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) {
            if (FieldMetadata.hasAnyMappingAnnotation(f)) {
                throw StrictErrorCode.MS_B_0006.illegalArgument(
                        "Mapping annotations cannot target static/synthetic fields: " + f);
            }
            return;
        }
        if (Modifier.isFinal(f.getModifiers()) || Modifier.isTransient(f.getModifiers())) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("All entity fields must be persistent and writable: " + f);
        }
        FieldMetadata field;
        if (resolveColumns) {
            field = new FieldMetadata(f, underscore);
        } else {
            field = FieldMetadata.forProperty(f);
        }
        if (found.putIfAbsent(field.getProperty(), field) != null) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Shadowed entity field: " + f);
        }
        if (resolveColumns && !columns.add(field.getColumn().toLowerCase(Locale.ROOT))) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Duplicate column: " + f);
        }
    }

    private static FieldMetadata resolveId(Class<?> type, List<FieldMetadata> fields) {
        List<FieldMetadata> ids = fields.stream().filter(FieldMetadata::isId).collect(Collectors.toList());
        if (ids.size() != 1) {
            throw StrictErrorCode.MS_B_0007.illegalArgument("Exactly one @DbId required: " + type);
        }
        FieldMetadata id = ids.get(0);
        if (id.getType() != Long.class || id.isPrimitive()) {
            throw StrictErrorCode.MS_B_0007.illegalArgument(
                    String.format("@DbId must be Long: %s.%s", type.getName(), id.getProperty()));
        }
        return id;
    }

    private static FieldMetadata resolvePartition(Class<?> type, List<FieldMetadata> fields, FieldMetadata id) {
        List<FieldMetadata> partitions =
                fields.stream().filter(FieldMetadata::isPartitionKey).collect(Collectors.toList());
        if (partitions.size() > 1) {
            throw StrictErrorCode.MS_B_0007.illegalArgument("At most one @DbPartitionKey: " + type);
        }
        if (partitions.isEmpty()) {
            return null;
        }
        FieldMetadata partition = partitions.get(0);
        if (partition == id) {
            throw StrictErrorCode.MS_B_0007.illegalArgument("@DbId and @DbPartitionKey must be distinct fields");
        }
        return partition;
    }

    public Class<?> getType() {
        return type;
    }

    public String getTable() {
        return table;
    }

    public List<FieldMetadata> getFields() {
        return fields;
    }

    public FieldMetadata getId() {
        return id;
    }

    public FieldMetadata getPartition() {
        return partition;
    }

    public FieldMetadata getField(String property) {
        FieldMetadata f = properties.get(property);
        if (f == null) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument(
                    String.format("Unknown mapped property %s.%s", type.getName(), property));
        }
        return f;
    }

    public void requireField(String property) {
        getField(property);
    }
}
