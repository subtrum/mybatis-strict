package io.github.subtrum.mybatisstrict.tests.mapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.DbText;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.annotation.FloatSize;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.annotation.StringKind;
import io.github.subtrum.mybatisstrict.annotation.TextSize;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Fast no-DB validation tests for {@code @Db*} column annotations, signed int bounds, and update guards. */
public class DbColumnAnnotationValidationTest {
    @Test
    void allTypedColumnAnnotationsValidateCleanly() {
        EntityMetadata meta = assertDoesNotThrow(() -> new EntityMetadata(FullSchemaEntity.class, true));
        assertEquals("account_id", meta.getId().getColumn());
        assertEquals("tenant_id", meta.getPartition().getColumn());
        assertTrue(meta.getField("createdAt").isReadOnly());
        assertTrue(meta.getField("status").isDbDefault());
        assertTrue(meta.getField("extJson").isNullable());
    }

    @Test
    void invalidColumnAnnotationsFailFastWithErrorCodes() {
        for (Class<?> invalid : List.of(
                MissingColumnAnnotation.class,
                DuplicateColumnAnnotations.class,
                IdWithColumnAnnotation.class,
                LongWithPlainDbInt.class,
                IntWithBigInt.class,
                NonPositiveVarchar.class,
                VarcharOnInteger.class,
                InvalidDecimalScale.class,
                DecimalOnDouble.class,
                DoubleOnFloat.class,
                LocalDateWithScale.class,
                TimeScaleOutOfRange.class,
                VarbinaryWithoutLength.class,
                BlobWithLength.class,
                ReadOnlyAndDbDefault.class,
                PrimitiveNullable.class,
                NullablePartitionKey.class,
                ReadOnlyPartitionKey.class,
                JsonOnNonStringObject.class)) {
            var err = assertThrows(
                    IllegalArgumentException.class, () -> new EntityMetadata(invalid, true), invalid.getSimpleName());
            assertTrue(
                    err.getMessage().startsWith("[MS-B-0007] ")
                            || err.getMessage().startsWith("[MS-B-0008] "),
                    invalid.getSimpleName() + ": " + err.getMessage());
        }
    }

    @Test
    void tinyAndSmallIntEnforceSignedRangeBounds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(RangeCheckedEntity.class).eq(RangeCheckedEntity::getTinyVal, 128));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(RangeCheckedEntity.class).eq(RangeCheckedEntity::getTinyVal, -129));
        assertDoesNotThrow(() -> Wrapper.ofSelect(RangeCheckedEntity.class)
                .between(RangeCheckedEntity::getTinyVal, -128, 127)
                .list(10));

        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(RangeCheckedEntity.class).set(RangeCheckedEntity::getSmallVal, 32768));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(RangeCheckedEntity.class).set(RangeCheckedEntity::getSmallVal, -32769));
        assertDoesNotThrow(() -> Wrapper.ofUpdate(RangeCheckedEntity.class)
                .set(RangeCheckedEntity::getSmallVal, 32767)
                .eq(RangeCheckedEntity::getId, 1L)
                .expectOne());
    }

    @Test
    void updateBuilderBlocksReadOnlyAndNonNullSetNull() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(DbAnnotationContractTest.AuditRecordEntity.class)
                        .set(DbAnnotationContractTest.AuditRecordEntity::getCreatedAt, Instant.now()));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(DbAnnotationContractTest.AuditRecordEntity.class)
                        .setNull(DbAnnotationContractTest.AuditRecordEntity::getCreatedAt));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(DbAnnotationContractTest.AuditRecordEntity.class)
                        .setNull(DbAnnotationContractTest.AuditRecordEntity::getCode));
        assertDoesNotThrow(() -> Wrapper.ofUpdate(DbAnnotationContractTest.AuditRecordEntity.class)
                .setNull(DbAnnotationContractTest.AuditRecordEntity::getMemo)
                .eq(DbAnnotationContractTest.AuditRecordEntity::getId, 1L)
                .expectOne());
    }

    @DbTable("full_schema")
    public static class FullSchemaEntity {
        @DbId(column = "account_id")
        private Long id;

        @DbPartitionKey
        @DbInt(IntSize.BIG)
        private Long tenantId;

        @DbString(64)
        private String accountNo;

        @DbString(value = 3, kind = StringKind.CHAR)
        private String currency;

        @DbText(TextSize.MEDIUM)
        private String description;

        @DbJson(nullable = true)
        private String extJson;

        @DbInt(value = IntSize.TINY, dbDefault = true)
        private Integer status;

        @DbInt(IntSize.SMALL)
        private Short retryCount;

        @DbDecimal(precision = 18, scale = 4)
        private BigDecimal balance;

        @DbFloat(FloatSize.FLOAT)
        private Float weight;

        @DbFloat
        private Double score;

        @DbBool
        private Boolean enabled;

        @DbTime
        private LocalDate accountingDate;

        @DbTime(scale = 0)
        private LocalTime cutoffTime;

        @DbTime(scale = 6)
        private LocalDateTime occurredAt;

        @DbTime(readOnly = true)
        private Instant createdAt;

        @DbBinary(length = 32)
        private byte[] digest;

        @DbBinary(kind = BinaryKind.SMALL_BLOB, nullable = true)
        private byte[] payload;
    }

    @DbTable("bad")
    public static class MissingColumnAnnotation {
        @DbId
        private Long id;

        private String name;
    }

    @DbTable("bad")
    public static class DuplicateColumnAnnotations {
        @DbId
        private Long id;

        @DbString(32)
        @DbText
        private String name;
    }

    @DbTable("bad")
    public static class IdWithColumnAnnotation {
        @DbId
        @DbInt(IntSize.BIG)
        private Long id;
    }

    @DbTable("bad")
    public static class LongWithPlainDbInt {
        @DbId
        private Long id;

        @DbInt
        private Long tenantId;
    }

    @DbTable("bad")
    public static class IntWithBigInt {
        @DbId
        private Long id;

        @DbInt(IntSize.BIG)
        private Integer count;
    }

    @DbTable("bad")
    public static class NonPositiveVarchar {
        @DbId
        private Long id;

        @DbString(0)
        private String code;
    }

    @DbTable("bad")
    public static class VarcharOnInteger {
        @DbId
        private Long id;

        @DbString(10)
        private Integer code;
    }

    @DbTable("bad")
    public static class InvalidDecimalScale {
        @DbId
        private Long id;

        @DbDecimal(precision = 4, scale = 5)
        private BigDecimal amount;
    }

    @DbTable("bad")
    public static class DecimalOnDouble {
        @DbId
        private Long id;

        @DbDecimal(precision = 10, scale = 2)
        private Double amount;
    }

    @DbTable("bad")
    public static class DoubleOnFloat {
        @DbId
        private Long id;

        @DbFloat
        private Float ratio;
    }

    @DbTable("bad")
    public static class LocalDateWithScale {
        @DbId
        private Long id;

        @DbTime(scale = 3)
        private LocalDate day;
    }

    @DbTable("bad")
    public static class TimeScaleOutOfRange {
        @DbId
        private Long id;

        @DbTime(scale = 7)
        private Instant ts;
    }

    @DbTable("bad")
    public static class VarbinaryWithoutLength {
        @DbId
        private Long id;

        @DbBinary
        private byte[] raw;
    }

    @DbTable("bad")
    public static class BlobWithLength {
        @DbId
        private Long id;

        @DbBinary(length = 16, kind = BinaryKind.SMALL_BLOB)
        private byte[] raw;
    }

    @DbTable("bad")
    public static class ReadOnlyAndDbDefault {
        @DbId
        private Long id;

        @DbTime(readOnly = true, dbDefault = true)
        private Instant createdAt;
    }

    @DbTable("bad")
    public static class PrimitiveNullable {
        @DbId
        private Long id;

        @DbInt(nullable = true)
        private int count;
    }

    @DbTable("bad")
    public static class NullablePartitionKey {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(value = 16, nullable = true)
        private String bucket;
    }

    @DbTable("bad")
    public static class ReadOnlyPartitionKey {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(value = 16, readOnly = true)
        private String bucket;
    }

    @DbTable("bad")
    public static class JsonOnNonStringObject {
        @DbId
        private Long id;

        @DbJson
        private Object payload;
    }

    @DbTable("range_checked")
    public static class RangeCheckedEntity {
        @DbId
        private Long id;

        @DbInt(IntSize.TINY)
        private Integer tinyVal;

        @DbInt(IntSize.SMALL)
        private Integer smallVal;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public Integer getTinyVal() {
            return tinyVal;
        }

        public void setTinyVal(Integer value) {
            tinyVal = value;
        }

        public Integer getSmallVal() {
            return smallVal;
        }

        public void setSmallVal(Integer value) {
            smallVal = value;
        }
    }
}
