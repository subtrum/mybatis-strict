package io.github.subtrum.mybatisstrict.internal.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.DbBinary;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.Serializable;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ValidationBoundaryRegressionTest {
    @DbTable("valid_target_entity")
    static class ValidTargetEntity {
        @DbId
        private Long id;

        @DbString(64)
        @NotEmpty
        @Size(min = 1, max = 64)
        private String name;

        @DbBinary(length = 64)
        @NotEmpty
        @Size(min = 1, max = 16)
        private byte[] payload;
    }

    @DbTable("invalid_not_empty_entity")
    static class InvalidNotEmptyEntity {
        @DbId
        private Long id;

        @DbInt
        @NotEmpty
        private Integer status;
    }

    @DbTable("invalid_size_entity")
    static class InvalidSizeEntity {
        @DbId
        private Long id;

        @DbInt
        @Size(min = 1, max = 5)
        private Integer status;
    }

    interface SampleMapper {
        void supported(
                @NotNull String name,
                @NotEmpty @Size(max = 10) List<@NotNull @Min(1) @Max(100) Integer> ids,
                @NotEmpty @Size(min = 1) Map<String, Object> attrs,
                @Size(min = 1, max = 16) byte[] payload,
                @Min(0) long offset,
                @Max(100) BigDecimal amount,
                Set<@NotEmpty String> tags,
                List<@Min(1) ? extends Number> boundedNumbers);

        void unsupportedParam(@Email String email);

        void unsupportedElement(@NotEmpty List<@Positive Integer> ids);

        void sizeOnLong(@Size(min = 1) Long id);

        void notEmptyOnInteger(@NotEmpty Integer count);

        void minOnBoolean(@Min(1) Boolean flag);

        void maxOnString(@Max(10) String value);

        void minOnCollection(@Min(1) List<Integer> values);

        void minOnBooleanElement(List<@Min(1) Boolean> flags);

        void sizeOnLongElement(List<@Size(min = 1) Long> ids);

        void elementAnnotationOnMap(Map<@NotEmpty String, Integer> entries);

        void secondTypeArgAnnotationOnMap(Map<String, @Min(1) Integer> entries);

        <T extends CharSequence & Serializable> void intersectionCharSeqFirst(@Size(min = 2) T value);

        <T extends Serializable & CharSequence> void intersectionMarkerFirst(@Size(min = 2) T value);

        <T extends Serializable & CharSequence> void intersectionCollectionElement(List<@NotEmpty T> values);

        <T extends Serializable> void serializableOnly(@Size(min = 2) T value);
    }

    interface GenericBaseMapper<T> {
        void find(@Min(1) T value);
    }

    interface ValidGenericSubMapper extends GenericBaseMapper<Long> {}

    interface InvalidGenericSubMapper extends GenericBaseMapper<String> {}

    interface InheritedIntersectionBase {
        <T extends Serializable & CharSequence> void read(@Size(min = 2) T value);
    }

    interface InheritedIntersectionSub extends InheritedIntersectionBase {}

    @Test
    void validatesNotEmptyAndSizeTargetTypesOnEntityFields() {
        assertDoesNotThrow(() -> ReadResultValidator.validateSupportedAnnotations(
                EntityMetadata.forProperties(ValidTargetEntity.class)));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReadResultValidator.validateSupportedAnnotations(
                        EntityMetadata.forProperties(InvalidNotEmptyEntity.class)));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReadResultValidator.validateSupportedAnnotations(
                        EntityMetadata.forProperties(InvalidSizeEntity.class)));
    }

    @Test
    void rejectsUnsupportedJakartaConstraintAnnotationsAndTargetMismatchesOnMapperParameters()
            throws NoSuchMethodException {
        Method supported = SampleMapper.class.getMethod(
                "supported",
                String.class,
                List.class,
                Map.class,
                byte[].class,
                long.class,
                BigDecimal.class,
                Set.class,
                List.class);
        assertDoesNotThrow(() -> BoundaryValidator.validateSupportedAnnotations(supported));
        assertDoesNotThrow(() -> BoundaryValidator.validateSupportedAnnotations(
                SampleMapper.class.getMethod("intersectionCharSeqFirst", CharSequence.class)));
        assertDoesNotThrow(() -> BoundaryValidator.validateSupportedAnnotations(
                SampleMapper.class.getMethod("intersectionMarkerFirst", Serializable.class)));
        assertDoesNotThrow(() -> BoundaryValidator.validateSupportedAnnotations(
                SampleMapper.class.getMethod("intersectionCollectionElement", List.class)));
        Method inheritedIntersection = InheritedIntersectionBase.class.getMethod("read", Serializable.class);
        assertDoesNotThrow(() ->
                BoundaryValidator.validateSupportedAnnotations(InheritedIntersectionSub.class, inheritedIntersection));

        for (Method invalid : List.of(
                SampleMapper.class.getMethod("unsupportedParam", String.class),
                SampleMapper.class.getMethod("unsupportedElement", List.class),
                SampleMapper.class.getMethod("sizeOnLong", Long.class),
                SampleMapper.class.getMethod("notEmptyOnInteger", Integer.class),
                SampleMapper.class.getMethod("minOnBoolean", Boolean.class),
                SampleMapper.class.getMethod("maxOnString", String.class),
                SampleMapper.class.getMethod("minOnCollection", List.class),
                SampleMapper.class.getMethod("minOnBooleanElement", List.class),
                SampleMapper.class.getMethod("sizeOnLongElement", List.class),
                SampleMapper.class.getMethod("elementAnnotationOnMap", Map.class),
                SampleMapper.class.getMethod("secondTypeArgAnnotationOnMap", Map.class),
                SampleMapper.class.getMethod("serializableOnly", Serializable.class))) {
            var error = assertThrows(
                    IllegalArgumentException.class,
                    () -> BoundaryValidator.validateSupportedAnnotations(invalid),
                    invalid.getName());
            assertTrue(error.getMessage().contains("MS-B-0010"), error.getMessage());
        }

        Method genericFind = GenericBaseMapper.class.getMethod("find", Object.class);
        assertDoesNotThrow(
                () -> BoundaryValidator.validateSupportedAnnotations(ValidGenericSubMapper.class, genericFind));
        var badGeneric = assertThrows(
                IllegalArgumentException.class,
                () -> BoundaryValidator.validateSupportedAnnotations(InvalidGenericSubMapper.class, genericFind));
        assertTrue(badGeneric.getMessage().contains("MS-B-0010"), badGeneric.getMessage());
    }
}
