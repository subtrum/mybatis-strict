package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.validation.ReadResultValidator;
import org.apache.ibatis.reflection.MetaClass;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.EnumTypeHandler;
import org.apache.ibatis.type.TypeHandler;

/** Validates MyBatis reflective accessors, TypeHandlers, and read-result annotations for an entity. */
final class EntityAccessValidator {
    private EntityAccessValidator() {}

    static void validate(Configuration configuration, EntityMetadata meta) {
        ReadResultValidator.validateSupportedAnnotations(meta);
        Class<?> type = meta.getType();
        MetaClass access = MetaClass.forClass(type, configuration.getReflectorFactory());
        for (FieldMetadata field : meta.getFields()) {
            validateFieldAccess(configuration, type, access, field);
        }
    }

    private static void validateFieldAccess(
            Configuration configuration, Class<?> type, MetaClass access, FieldMetadata field) {
        String location = type.getName() + "." + field.getProperty();
        if (!access.hasGetter(field.getProperty()) || !access.hasSetter(field.getProperty())) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Field must be readable/writable by MyBatis: " + location);
        }
        if (FieldMetadata.box(access.getGetterType(field.getProperty())) != field.getType()) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Getter type mismatch: " + location);
        }
        if (FieldMetadata.box(access.getSetterType(field.getProperty())) != field.getType()) {
            throw StrictErrorCode.MS_B_0006.illegalArgument("Setter type mismatch: " + location);
        }
        if (!configuration.getTypeHandlerRegistry().hasTypeHandler(field.getType())) {
            throw StrictErrorCode.MS_B_0009.illegalArgument("No MyBatis TypeHandler for " + location);
        }
        if (field.getKind() == FieldMetadata.ColumnKind.INT && field.getType().isEnum()) {
            TypeHandler<?> handler = configuration.getTypeHandlerRegistry().getTypeHandler(field.getType());
            if (handler instanceof EnumTypeHandler) {
                throw StrictErrorCode.MS_B_0009.illegalArgument(
                        "@DbInt on Enum requires an integer TypeHandler (default EnumTypeHandler writes String names): "
                                + location);
            }
        }
    }
}
