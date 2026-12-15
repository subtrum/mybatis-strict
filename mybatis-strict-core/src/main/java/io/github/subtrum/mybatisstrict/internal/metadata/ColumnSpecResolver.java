package io.github.subtrum.mybatisstrict.internal.metadata;

import io.github.subtrum.mybatisstrict.annotation.BinaryKind;
import io.github.subtrum.mybatisstrict.annotation.DbBinary;
import io.github.subtrum.mybatisstrict.annotation.DbBool;
import io.github.subtrum.mybatisstrict.annotation.DbDecimal;
import io.github.subtrum.mybatisstrict.annotation.DbFloat;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbJson;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbText;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.annotation.FloatSize;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Parses and validates entity field mapping annotations into an immutable {@link ColumnSpec}. */
final class ColumnSpecResolver {
    private static final List<Class<? extends Annotation>> COLUMN_ANNOTATIONS = List.of(
            DbString.class,
            DbText.class,
            DbJson.class,
            DbInt.class,
            DbDecimal.class,
            DbFloat.class,
            DbBool.class,
            DbTime.class,
            DbBinary.class);

    private ColumnSpecResolver() {}

    static boolean hasAnyMappingAnnotation(Field field) {
        if (field.isAnnotationPresent(DbId.class) || field.isAnnotationPresent(DbPartitionKey.class)) {
            return true;
        }
        for (Class<? extends Annotation> annotationType : COLUMN_ANNOTATIONS) {
            if (field.isAnnotationPresent(annotationType)) {
                return true;
            }
        }
        return false;
    }

    static ColumnSpec resolve(Field field) {
        List<Annotation> columnAnnotations = findColumnAnnotations(field);
        DbId idAnnotation = field.getAnnotation(DbId.class);
        if (idAnnotation != null) {
            if (!columnAnnotations.isEmpty()) {
                throw StrictErrorCode.MS_B_0007.illegalArgument(
                        "@DbId field cannot also declare a column type annotation: " + field);
            }
            return ColumnSpec.ofId(idAnnotation.column(), idAnnotation.value());
        }
        if (columnAnnotations.isEmpty()) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "Missing @Db* column type annotation on entity field: " + field);
        }
        if (columnAnnotations.size() > 1) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "Multiple @Db* column type annotations on entity field: " + field);
        }
        ColumnSpec spec = resolveColumnSpec(field, columnAnnotations.get(0));
        validateCommonConstraints(field, spec);
        return spec;
    }

    private static List<Annotation> findColumnAnnotations(Field field) {
        List<Annotation> found = new ArrayList<>();
        for (Class<? extends Annotation> annotationType : COLUMN_ANNOTATIONS) {
            Annotation present = field.getAnnotation(annotationType);
            if (present != null) {
                found.add(present);
            }
        }
        return found;
    }

    private static void validateCommonConstraints(Field field, ColumnSpec spec) {
        if (spec.isReadOnly() && spec.isDbDefault()) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "readOnly field is already DB-generated; do not set dbDefault = true: " + field);
        }
        boolean hasNullabilityOrDefault = spec.isNullable() || spec.isDbDefault() || spec.isReadOnly();
        if (field.getType().isPrimitive() && hasNullabilityOrDefault) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "Primitive field cannot be nullable, dbDefault, or readOnly: " + field);
        }
        if (field.isAnnotationPresent(DbPartitionKey.class) && hasNullabilityOrDefault) {
            throw StrictErrorCode.MS_B_0007.illegalArgument(
                    "@DbPartitionKey field must be non-null, writable, and without dbDefault: " + field);
        }
    }

    private static ColumnSpec resolveColumnSpec(Field field, Annotation annotation) {
        Class<?> rawType = field.getType();
        Class<?> boxed = FieldMetadata.box(rawType);
        if (annotation instanceof DbString s) {
            return resolveStringSpec(field, boxed, s);
        }
        if (annotation instanceof DbText t) {
            return resolveTextSpec(field, boxed, t);
        }
        if (annotation instanceof DbJson j) {
            return resolveJsonSpec(field, boxed, j);
        }
        if (annotation instanceof DbInt i) {
            return resolveIntSpec(field, boxed, i);
        }
        if (annotation instanceof DbDecimal d) {
            return resolveDecimalSpec(field, boxed, d);
        }
        if (annotation instanceof DbFloat f) {
            return resolveFloatSpec(field, boxed, f);
        }
        if (annotation instanceof DbBool b) {
            return resolveBoolSpec(field, boxed, b);
        }
        if (annotation instanceof DbTime tm) {
            return resolveTimeSpec(field, boxed, tm);
        }
        if (annotation instanceof DbBinary bin) {
            return resolveBinarySpec(field, rawType, bin);
        }
        throw StrictErrorCode.MS_B_0008.illegalState("Unsupported column annotation: " + annotation);
    }

    private static ColumnSpec resolveStringSpec(Field field, Class<?> boxed, DbString s) {
        if (s.value() <= 0) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbString length must be positive: " + field);
        }
        if (boxed != String.class && !boxed.isEnum()) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbString requires String or Enum field: " + field);
        }
        return ColumnSpec.builder(
                        FieldMetadata.ColumnKind.STRING, s.column(), s.nullable(), s.dbDefault(), s.readOnly())
                .length(s.value())
                .stringKind(s.kind())
                .build();
    }

    private static ColumnSpec resolveTextSpec(Field field, Class<?> boxed, DbText t) {
        if (boxed != String.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbText requires String field: " + field);
        }
        return ColumnSpec.builder(FieldMetadata.ColumnKind.TEXT, t.column(), t.nullable(), t.dbDefault(), t.readOnly())
                .textSize(t.value())
                .build();
    }

    private static ColumnSpec resolveJsonSpec(Field field, Class<?> boxed, DbJson j) {
        if (boxed != String.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbJson requires String field: " + field);
        }
        return ColumnSpec.builder(FieldMetadata.ColumnKind.JSON, j.column(), j.nullable(), j.dbDefault(), j.readOnly())
                .build();
    }

    private static ColumnSpec resolveIntSpec(Field field, Class<?> boxed, DbInt i) {
        validateIntType(field, boxed, i.value());
        return ColumnSpec.builder(FieldMetadata.ColumnKind.INT, i.column(), i.nullable(), i.dbDefault(), i.readOnly())
                .intSize(i.value())
                .build();
    }

    private static ColumnSpec resolveDecimalSpec(Field field, Class<?> boxed, DbDecimal d) {
        if (d.precision() <= 0) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbDecimal precision must be positive: " + field);
        }
        if (d.scale() < 0 || d.scale() > d.precision()) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "@DbDecimal scale must be between 0 and precision: " + field);
        }
        if (boxed != BigDecimal.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbDecimal requires BigDecimal field: " + field);
        }
        return ColumnSpec.builder(
                        FieldMetadata.ColumnKind.DECIMAL, d.column(), d.nullable(), d.dbDefault(), d.readOnly())
                .precisionAndScale(d.precision(), d.scale())
                .build();
    }

    private static ColumnSpec resolveFloatSpec(Field field, Class<?> boxed, DbFloat f) {
        validateFloatType(field, boxed, f.value());
        return ColumnSpec.builder(FieldMetadata.ColumnKind.FLOAT, f.column(), f.nullable(), f.dbDefault(), f.readOnly())
                .floatSize(f.value())
                .build();
    }

    private static ColumnSpec resolveBoolSpec(Field field, Class<?> boxed, DbBool b) {
        if (boxed != Boolean.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbBool requires boolean/Boolean field: " + field);
        }
        return ColumnSpec.builder(FieldMetadata.ColumnKind.BOOL, b.column(), b.nullable(), b.dbDefault(), b.readOnly())
                .build();
    }

    private static ColumnSpec resolveTimeSpec(Field field, Class<?> boxed, DbTime tm) {
        validateTimeType(field, boxed, tm.scale());
        return ColumnSpec.builder(
                        FieldMetadata.ColumnKind.TIME, tm.column(), tm.nullable(), tm.dbDefault(), tm.readOnly())
                .scale(tm.scale())
                .build();
    }

    private static ColumnSpec resolveBinarySpec(Field field, Class<?> rawType, DbBinary bin) {
        if (rawType != byte[].class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbBinary requires byte[] field: " + field);
        }
        if (bin.kind() == BinaryKind.VARBINARY && bin.length() <= 0) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbBinary(VARBINARY) requires positive length: " + field);
        }
        if (bin.kind() != BinaryKind.VARBINARY && bin.length() != -1) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbBinary BLOB kind must not specify length: " + field);
        }
        return ColumnSpec.builder(
                        FieldMetadata.ColumnKind.BINARY, bin.column(), bin.nullable(), bin.dbDefault(), bin.readOnly())
                .length(bin.length())
                .binaryKind(bin.kind())
                .build();
    }

    private static void validateIntType(Field field, Class<?> boxed, IntSize size) {
        if (boxed.isEnum()) {
            return;
        }
        if (size == IntSize.BIG) {
            if (boxed != Long.class) {
                throw StrictErrorCode.MS_B_0008.illegalArgument(
                        "@DbInt(IntSize.BIG) requires long/Long or Enum field: " + field);
            }
            return;
        }
        if (size == IntSize.INT) {
            if (boxed != Integer.class) {
                throw StrictErrorCode.MS_B_0008.illegalArgument(
                        "@DbInt(IntSize.INT) requires int/Integer or Enum field (use IntSize.BIG for Long): " + field);
            }
            return;
        }
        if (size == IntSize.SMALL) {
            if (boxed != Short.class && boxed != Integer.class) {
                throw StrictErrorCode.MS_B_0008.illegalArgument(
                        "@DbInt(IntSize.SMALL) requires short/Short, int/Integer, or Enum field: " + field);
            }
            return;
        }
        if (boxed != Byte.class && boxed != Short.class && boxed != Integer.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "@DbInt(IntSize.TINY) requires byte/Byte, short/Short, int/Integer, or Enum field: " + field);
        }
    }

    private static void validateFloatType(Field field, Class<?> boxed, FloatSize size) {
        if (size == FloatSize.DOUBLE) {
            if (boxed != Double.class) {
                throw StrictErrorCode.MS_B_0008.illegalArgument(
                        "@DbFloat(FloatSize.DOUBLE) requires double/Double field: " + field);
            }
            return;
        }
        if (size == FloatSize.FLOAT && boxed != Float.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "@DbFloat(FloatSize.FLOAT) requires float/Float field: " + field);
        }
    }

    private static void validateTimeType(Field field, Class<?> boxed, int scale) {
        if (boxed == LocalDate.class) {
            if (scale != -1) {
                throw StrictErrorCode.MS_B_0008.illegalArgument(
                        "@DbTime on LocalDate must not specify scale: " + field);
            }
            return;
        }
        if (boxed != Instant.class
                && boxed != LocalDateTime.class
                && boxed != OffsetDateTime.class
                && boxed != LocalTime.class) {
            throw StrictErrorCode.MS_B_0008.illegalArgument(
                    "@DbTime requires Instant, LocalDateTime, OffsetDateTime, LocalDate, or LocalTime: " + field);
        }
        if (scale != -1 && (scale < 0 || scale > 6)) {
            throw StrictErrorCode.MS_B_0008.illegalArgument("@DbTime scale must be between 0 and 6: " + field);
        }
    }
}
