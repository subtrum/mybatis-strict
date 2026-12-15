package io.github.subtrum.mybatisstrict.internal.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.BinaryKind;
import io.github.subtrum.mybatisstrict.annotation.DbBinary;
import io.github.subtrum.mybatisstrict.annotation.DbDecimal;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbJson;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.DbText;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.annotation.TextSize;
import io.github.subtrum.mybatisstrict.internal.dialect.AbstractDialect;
import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.dialect.H2Dialect;
import io.github.subtrum.mybatisstrict.internal.dialect.MySqlDialect;
import io.github.subtrum.mybatisstrict.internal.dialect.PostgreSqlDialect;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.sql.SqlRenderer;
import io.github.subtrum.mybatisstrict.wrapper.QueryTestBridge;
import java.math.BigDecimal;
import java.sql.DatabaseMetaData;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.logging.Log;
import org.junit.jupiter.api.Test;

public class ColumnSchemaCheckerTest {
    private static final Dialect MYSQL = new MySqlDialect();
    private static final Dialect POSTGRES = new PostgreSqlDialect();
    private static final Dialect H2 = new H2Dialect();

    @Test
    void validatesInMemoryColumnCompatibilityAndDriftWarnings() {
        EntityMetadata entity = new EntityMetadata(InvoiceEntity.class, true);
        RecordingLog log = new RecordingLog();

        // PostgreSQL TINY -> SMALLINT widening is expected, so zero warnings.
        DbColumnMetadata tinyAsSmall =
                new DbColumnMetadata(Types.SMALLINT, "int2", 5, 0, DatabaseMetaData.columnNoNulls, null, false, false);
        assertDoesNotThrow(() ->
                ColumnSchemaChecker.checkField(POSTGRES, entity.getField("state"), "invoice.state", tinyAsSmall, log));
        assertEquals(0, log.getWarnings().size());

        // Longer VARCHAR is forward-compatible and emits a drift warning.
        DbColumnMetadata widerCode = new DbColumnMetadata(
                Types.VARCHAR, "varchar", 128, 0, DatabaseMetaData.columnNoNulls, null, false, false);
        assertDoesNotThrow(() ->
                ColumnSchemaChecker.checkField(POSTGRES, entity.getField("code"), "invoice.code", widerCode, log));
        assertEquals(1, log.getWarnings().size());

        // Narrower VARCHAR fails fast.
        DbColumnMetadata narrowerCode = new DbColumnMetadata(
                Types.VARCHAR, "varchar", 16, 0, DatabaseMetaData.columnNoNulls, null, false, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        POSTGRES, entity.getField("code"), "invoice.code", narrowerCode, log));

        // Decimal with fewer integer digits fails even if total precision is equal.
        DbColumnMetadata narrowerIntDigits = new DbColumnMetadata(
                Types.NUMERIC, "numeric", 10, 4, DatabaseMetaData.columnNoNulls, null, false, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        POSTGRES, entity.getField("amount"), "invoice.amount", narrowerIntDigits, log));
    }

    @Test
    void rejectsNonJsonColumnsForDbJsonAndWarnsOnUnknownNullabilityAndNullDecimalDigits() {
        EntityMetadata entity = new EntityMetadata(InvoiceEntity.class, true);
        RecordingLog log = new RecordingLog();

        // B-09: @DbJson rejects plain VARCHAR/CLOB and PostgreSQL Types.OTHER (uuid/inet).
        DbColumnMetadata varcharCol = new DbColumnMetadata(
                Types.VARCHAR, "varchar", 255, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata pgUuidCol = new DbColumnMetadata(
                Types.OTHER, "uuid", 2147483647, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata pgJsonbCol = new DbColumnMetadata(
                Types.OTHER, "jsonb", 2147483647, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        MYSQL, entity.getField("payload"), "invoice.payload", varcharCol, log));
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        POSTGRES, entity.getField("payload"), "invoice.payload", pgUuidCol, log));
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                POSTGRES, entity.getField("payload"), "invoice.payload", pgJsonbCol, log));

        // B-10: columnNullableUnknown must emit explicit WARN instead of silently skipping.
        DbColumnMetadata unknownNullability = new DbColumnMetadata(
                Types.VARCHAR, "varchar", 32, null, DatabaseMetaData.columnNullableUnknown, null, false, false);
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                POSTGRES, entity.getField("code"), "invoice.code", unknownNullability, log));
        assertTrue(
                log.getWarnings().stream().anyMatch(w -> w.contains("columnNullableUnknown")),
                log.getWarnings().toString());

        // B-11: NULL DECIMAL_DIGITS must warn rather than fold to 0 and fail narrowing checks.
        RecordingLog nullDigitsLog = new RecordingLog();
        DbColumnMetadata nullScaleDecimal = new DbColumnMetadata(
                Types.NUMERIC, "numeric", 18, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                POSTGRES, entity.getField("amount"), "invoice.amount", nullScaleDecimal, nullDigitsLog));
        assertEquals(1, nullDigitsLog.getWarnings().size());

        DbColumnMetadata nullScaleTime = new DbColumnMetadata(
                Types.TIMESTAMP, "timestamp", 26, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                POSTGRES, entity.getField("eventAt"), "invoice.event_at", nullScaleTime, nullDigitsLog));
        assertEquals(2, nullDigitsLog.getWarnings().size());

        // MySQL Connector/J reports NULL DECIMAL_DIGITS and encodes fsp in COLUMN_SIZE (19 -> 0, 23 -> 3).
        DbColumnMetadata mysqlTs0 = new DbColumnMetadata(
                Types.TIMESTAMP, "TIMESTAMP", 19, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata mysqlTs3 = new DbColumnMetadata(
                Types.TIMESTAMP, "TIMESTAMP", 23, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        MYSQL, entity.getField("eventAt"), "invoice.event_at", mysqlTs0, nullDigitsLog));
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                MYSQL, entity.getField("eventAt"), "invoice.event_at", mysqlTs3, nullDigitsLog));

        // Unspecified NUMERIC scale must not satisfy BIGINT @DbId.
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        POSTGRES, entity.getField("id"), "invoice.id", nullScaleDecimal, nullDigitsLog));
    }

    @Test
    void normalizesTextAndBlobTiersPerDialect() {
        EntityMetadata entity = new EntityMetadata(InvoiceEntity.class, true);
        RecordingLog log = new RecordingLog();

        // MySQL TEXT (SMALL) fails @DbText(MEDIUM); MEDIUMTEXT passes.
        DbColumnMetadata mysqlText = new DbColumnMetadata(
                Types.LONGVARCHAR, "TEXT", 65_535, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata mysqlMediumText = new DbColumnMetadata(
                Types.LONGVARCHAR, "MEDIUMTEXT", 16_777_215, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(MYSQL, entity.getField("body"), "invoice.body", mysqlText, log));
        assertDoesNotThrow(() ->
                ColumnSchemaChecker.checkField(MYSQL, entity.getField("body"), "invoice.body", mysqlMediumText, log));

        // MySQL TINYBLOB fails @DbBinary(MEDIUM_BLOB); LONGBLOB passes.
        DbColumnMetadata mysqlTinyBlob = new DbColumnMetadata(
                Types.VARBINARY, "TINYBLOB", 255, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata mysqlLongBlob = new DbColumnMetadata(
                Types.LONGVARBINARY,
                "LONGBLOB",
                Integer.MAX_VALUE,
                null,
                DatabaseMetaData.columnNoNulls,
                null,
                false,
                false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(
                        MYSQL, entity.getField("attachment"), "invoice.attachment", mysqlTinyBlob, log));
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                MYSQL, entity.getField("attachment"), "invoice.attachment", mysqlLongBlob, log));

        // PostgreSQL unbounded text / bytea satisfy MEDIUM tiers.
        DbColumnMetadata pgText = new DbColumnMetadata(
                Types.VARCHAR, "text", 2147483647, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata pgBytea = new DbColumnMetadata(
                Types.BINARY, "bytea", 2147483647, null, DatabaseMetaData.columnNoNulls, null, false, false);
        assertDoesNotThrow(
                () -> ColumnSchemaChecker.checkField(POSTGRES, entity.getField("body"), "invoice.body", pgText, log));
        assertDoesNotThrow(() -> ColumnSchemaChecker.checkField(
                POSTGRES, entity.getField("attachment"), "invoice.attachment", pgBytea, log));

        // H2 narrow CLOB(4) fails @DbText(MEDIUM); unbounded CLOB passes.
        DbColumnMetadata h2NarrowClob = new DbColumnMetadata(
                Types.CLOB, "CHARACTER LARGE OBJECT", 4, null, DatabaseMetaData.columnNoNulls, null, false, false);
        DbColumnMetadata h2UnboundedClob = new DbColumnMetadata(
                Types.CLOB,
                "CHARACTER LARGE OBJECT",
                Integer.MAX_VALUE,
                null,
                DatabaseMetaData.columnNoNulls,
                null,
                false,
                false);
        assertThrows(
                IllegalArgumentException.class,
                () -> ColumnSchemaChecker.checkField(H2, entity.getField("body"), "invoice.body", h2NarrowClob, log));
        assertDoesNotThrow(() ->
                ColumnSchemaChecker.checkField(H2, entity.getField("body"), "invoice.body", h2UnboundedClob, log));
    }

    @Test
    void delegatesExistsRenderingToDialectExtensionPoint() {
        Dialect custom = new AbstractDialect() {
            @Override
            public String getDatabaseProductName() {
                return "CustomDB";
            }

            @Override
            public String quote(String identifier) {
                return "\"" + identifier + "\"";
            }

            @Override
            public String existsSql(String innerSelectSql) {
                return "SELECT CASE WHEN EXISTS(" + innerSelectSql + ") THEN 1 ELSE 0 END FROM DUAL";
            }
        };
        EntityMetadata entity = new EntityMetadata(InvoiceEntity.class, true);
        SqlRenderer renderer = new SqlRenderer(custom);
        var rendered = renderer.existsRow(entity, QueryTestBridge.existsById(InvoiceEntity.class, 9L));
        assertEquals(
                "SELECT CASE WHEN EXISTS(SELECT 1 FROM \"invoice\" WHERE \"id\" = ?) THEN 1 ELSE 0 END FROM DUAL",
                rendered.getSql());
    }

    @Test
    void propertyOnlyFieldMetadataRejectsColumnAccess() {
        EntityMetadata propertyOnly = EntityMetadata.forProperties(InvoiceEntity.class);
        var error = assertThrows(
                IllegalStateException.class,
                () -> propertyOnly.getField("eventAt").getColumn());
        assertTrue(error.getMessage().contains("MS-R-0009"));
        assertEquals(
                "event_at",
                new EntityMetadata(InvoiceEntity.class, true)
                        .getField("eventAt")
                        .getColumn());
    }

    @DbTable("invoice")
    public static class InvoiceEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;

        @DbInt(IntSize.TINY)
        private Integer state;

        @DbDecimal(precision = 10, scale = 2)
        private BigDecimal amount;

        @DbJson
        private String payload;

        @DbTime(scale = 3)
        private Instant eventAt;

        @DbText(TextSize.MEDIUM)
        private String body;

        @DbBinary(kind = BinaryKind.MEDIUM_BLOB)
        private byte[] attachment;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String value) {
            code = value;
        }

        public Integer getState() {
            return state;
        }

        public void setState(Integer value) {
            state = value;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal value) {
            amount = value;
        }

        public String getPayload() {
            return payload;
        }

        public void setPayload(String value) {
            payload = value;
        }

        public Instant getEventAt() {
            return eventAt;
        }

        public void setEventAt(Instant value) {
            eventAt = value;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String value) {
            body = value;
        }

        public byte[] getAttachment() {
            return attachment;
        }

        public void setAttachment(byte[] value) {
            attachment = value;
        }
    }

    private static final class RecordingLog implements Log {
        private final List<String> warnings = new ArrayList<>();

        List<String> getWarnings() {
            return warnings;
        }

        @Override
        public boolean isDebugEnabled() {
            return false;
        }

        @Override
        public boolean isTraceEnabled() {
            return false;
        }

        @Override
        public void error(String s, Throwable e) {}

        @Override
        public void error(String s) {}

        @Override
        public void debug(String s) {}

        @Override
        public void trace(String s) {}

        @Override
        public void warn(String s) {
            warnings.add(s);
        }
    }
}
