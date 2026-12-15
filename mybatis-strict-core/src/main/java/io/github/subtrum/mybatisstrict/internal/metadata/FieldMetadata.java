package io.github.subtrum.mybatisstrict.internal.metadata;

import io.github.subtrum.mybatisstrict.annotation.BinaryKind;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.FloatSize;
import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.annotation.StringKind;
import io.github.subtrum.mybatisstrict.annotation.TextSize;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.regex.Pattern;

/** Immutable metadata and reflective accessor for a single persistent entity field. */
public final class FieldMetadata {
    public enum ColumnKind {
        ID,
        STRING,
        TEXT,
        JSON,
        INT,
        DECIMAL,
        FLOAT,
        BOOL,
        TIME,
        BINARY
    }

    private static final Pattern CAMEL_BOUNDARY = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern VALID_COLUMN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final Field field;
    private final String column;
    private final ColumnKind kind;
    private final int length;
    private final int precision;
    private final int scale;
    private final StringKind stringKind;
    private final TextSize textSize;
    private final IntSize intSize;
    private final FloatSize floatSize;
    private final BinaryKind binaryKind;
    private final boolean nullable;
    private final boolean dbDefault;
    private final boolean readOnly;
    private final boolean partitionKey;
    private final IdStrategy strategy;

    public FieldMetadata(Field field, boolean underscore) {
        this(field, ColumnSpecResolver.resolve(field), underscore, true);
    }

    static FieldMetadata forProperty(Field field) {
        return new FieldMetadata(field, ColumnSpecResolver.resolve(field), false, false);
    }

    private FieldMetadata(Field field, ColumnSpec spec, boolean underscore, boolean resolveColumnName) {
        this.field = field;
        this.kind = spec.getKind();
        this.length = spec.getLength();
        this.precision = spec.getPrecision();
        this.scale = spec.getScale();
        this.stringKind = spec.getStringKind();
        this.textSize = spec.getTextSize();
        this.intSize = spec.getIntSize();
        this.floatSize = spec.getFloatSize();
        this.binaryKind = spec.getBinaryKind();
        this.nullable = spec.isNullable();
        this.dbDefault = spec.isDbDefault();
        this.readOnly = spec.isReadOnly();
        this.partitionKey = field.isAnnotationPresent(DbPartitionKey.class);
        this.strategy = spec.getStrategy();
        if (resolveColumnName) {
            this.column = resolveColumn(field, spec.getColumnOverride(), underscore);
        } else {
            this.column = null;
        }
        if (!field.trySetAccessible()) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Cannot access " + field);
        }
    }

    static boolean hasAnyMappingAnnotation(Field field) {
        return ColumnSpecResolver.hasAnyMappingAnnotation(field);
    }

    private static String resolveColumn(Field field, String columnOverride, boolean underscore) {
        String column;
        if (columnOverride != null && !columnOverride.isEmpty()) {
            column = columnOverride;
        } else if (underscore) {
            column = CAMEL_BOUNDARY.matcher(field.getName()).replaceAll("$1_$2").toLowerCase(Locale.ROOT);
        } else {
            column = field.getName();
        }
        if (!VALID_COLUMN.matcher(column).matches()) {
            throw StrictErrorCode.MS_B_0006.illegalArgument(
                    String.format("Invalid column name for %s: %s", field, column));
        }
        return column;
    }

    public <A extends Annotation> A[] annotations(Class<A> type) {
        return field.getAnnotationsByType(type);
    }

    public String getProperty() {
        return field.getName();
    }

    public String getColumn() {
        if (column == null) {
            throw StrictErrorCode.MS_R_0009.illegalState(
                    "Column name is unavailable on property-only FieldMetadata: " + field.getName());
        }
        return column;
    }

    public ColumnKind getKind() {
        return kind;
    }

    public int getLength() {
        return length;
    }

    public int getPrecision() {
        return precision;
    }

    public int getScale() {
        return scale;
    }

    public IntSize getIntSize() {
        return intSize;
    }

    public FloatSize getFloatSize() {
        return floatSize;
    }

    public BinaryKind getBinaryKind() {
        return binaryKind;
    }

    public Class<?> getType() {
        return box(field.getType());
    }

    public boolean isPrimitive() {
        return field.getType().isPrimitive();
    }

    public boolean isId() {
        return kind == ColumnKind.ID;
    }

    public boolean isPartitionKey() {
        return partitionKey;
    }

    public boolean isNullable() {
        return nullable;
    }

    public boolean isDbDefault() {
        return dbDefault;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public IdStrategy getStrategy() {
        return strategy;
    }

    public Object read(Object bean) {
        try {
            return field.get(bean);
        } catch (IllegalAccessException e) {
            throw StrictErrorCode.MS_R_0009.illegalState("Cannot read field " + field, e);
        }
    }

    public void write(Object bean, Object value) {
        try {
            field.set(bean, value);
        } catch (IllegalAccessException e) {
            throw StrictErrorCode.MS_R_0009.illegalState("Cannot write field " + field, e);
        }
    }

    public void check(Object value) {
        if (value == null) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(getProperty() + " must not be null");
        }
        if (!getType().isInstance(value)) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument("Wrong value type for " + field);
        }
        checkIntRange(value);
    }

    public void checkIntRange(Object value) {
        if (kind != ColumnKind.INT || !(value instanceof Number number)) {
            return;
        }
        long numericValue = number.longValue();
        if (intSize == IntSize.TINY && (numericValue < Byte.MIN_VALUE || numericValue > Byte.MAX_VALUE)) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(String.format(
                    "@DbInt(TINY) value out of signed 8-bit range [-128, 127] for %s: %d",
                    getProperty(), numericValue));
        }
        if (intSize == IntSize.SMALL && (numericValue < Short.MIN_VALUE || numericValue > Short.MAX_VALUE)) {
            throw StrictErrorCode.MS_Q_0004.illegalArgument(String.format(
                    "@DbInt(SMALL) value out of signed 16-bit range [-32768, 32767] for %s: %d",
                    getProperty(), numericValue));
        }
    }

    public static Class<?> box(Class<?> t) {
        if (!t.isPrimitive()) {
            return t;
        }
        if (t == int.class) {
            return Integer.class;
        }
        if (t == long.class) {
            return Long.class;
        }
        if (t == boolean.class) {
            return Boolean.class;
        }
        if (t == byte.class) {
            return Byte.class;
        }
        if (t == short.class) {
            return Short.class;
        }
        if (t == char.class) {
            return Character.class;
        }
        if (t == float.class) {
            return Float.class;
        }
        if (t == double.class) {
            return Double.class;
        }
        return Void.class;
    }

    public Annotation[] getAnnotations() {
        return field.getAnnotations();
    }

    public StringKind getStringKind() {
        return stringKind;
    }

    public TextSize getTextSize() {
        return textSize;
    }
}
