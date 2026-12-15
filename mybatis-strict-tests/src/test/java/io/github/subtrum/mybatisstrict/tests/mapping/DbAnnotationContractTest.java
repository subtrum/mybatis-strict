package io.github.subtrum.mybatisstrict.tests.mapping;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbJson;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** End-to-end multi-database contract tests for {@code @Db*} column annotations (defaults, readOnly, JSON, Enum). */
public class DbAnnotationContractTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @ParameterizedTest
    @MethodSource("databases")
    void readOnlyAndDefaultContractsWorkEndToEnd(Backend backend) throws Exception {
        try (var setup = backend.source().getConnection();
                var sql = setup.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_audit_record");
            sql.execute("CREATE TABLE strict_audit_record ("
                    + "id BIGINT PRIMARY KEY, "
                    + "code VARCHAR(32) NOT NULL, "
                    + "status INT NOT NULL DEFAULT 7, "
                    + "memo VARCHAR(64), "
                    + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        }
        try {
            var config = backend.configuration();
            config.setMapUnderscoreToCamelCase(true);
            StrictMybatis.register(config, AuditRecordMapper.class);
            StrictMybatis.validate(config);
            try (var session = new SqlSessionFactoryBuilder().build(config).openSession(false)) {
                var mapper = session.getMapper(AuditRecordMapper.class);

                var nonNullMissing = new AuditRecordEntity();
                failure(IllegalArgumentException.class, () -> mapper.insert(nonNullMissing));

                var readOnlySet = new AuditRecordEntity();
                readOnlySet.setCode("A-1");
                readOnlySet.setCreatedAt(Instant.now());
                failure(IllegalArgumentException.class, () -> mapper.insert(readOnlySet));

                var valid = new AuditRecordEntity();
                valid.setCode("A-2");
                mapper.insert(valid);
                assertNotNull(valid.getId());
                assertNull(valid.getCreatedAt());

                var loaded = mapper.selectRequiredById(valid.getId());
                assertEquals("A-2", loaded.getCode());
                assertEquals(7, loaded.getStatus());
                assertNull(loaded.getMemo());
                assertNotNull(loaded.getCreatedAt());

                mapper.updateBy(Wrapper.ofUpdate(AuditRecordEntity.class)
                        .set(AuditRecordEntity::getMemo, "updated")
                        .eq(AuditRecordEntity::getId, valid.getId())
                        .expectOne());
                assertEquals("updated", mapper.selectRequiredById(valid.getId()).getMemo());

                mapper.updateBy(Wrapper.ofUpdate(AuditRecordEntity.class)
                        .setNull(AuditRecordEntity::getMemo)
                        .eq(AuditRecordEntity::getId, valid.getId())
                        .expectOne());
                assertNull(mapper.selectRequiredById(valid.getId()).getMemo());

                session.rollback();
            }
        } finally {
            try (var cleanup = backend.source().getConnection();
                    var sql = cleanup.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_audit_record");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void jsonColumnBindsJsonObjectAcrossInsertUpdateAndWhere(Backend backend) throws Exception {
        String columnType = "JSON NOT NULL";
        Configuration config = backend.configuration();
        if (backend.getName().equals("postgres")) {
            columnType = "JSONB NOT NULL";
            config = backend.withQueryParam("stringtype=unspecified").configuration();
        }
        try (var setup = backend.source().getConnection();
                var sql = setup.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_json_record");
            sql.execute("CREATE TABLE strict_json_record (id BIGINT PRIMARY KEY, payload " + columnType + ")");
        }
        try {
            StrictMybatis.register(config, JsonRecordMapper.class);
            StrictMybatis.validate(config);
            try (var session = new SqlSessionFactoryBuilder().build(config).openSession(false)) {
                var mapper = session.getMapper(JsonRecordMapper.class);
                var row = new JsonRecordEntity();
                row.setPayload("{\"a\":1}");
                mapper.insert(row);
                assertNotNull(row.getId());

                if (backend.getName().equals("h2")) {
                    try (var stmt = session.getConnection()
                            .prepareStatement("SELECT payload IS JSON OBJECT FROM strict_json_record WHERE id = ?")) {
                        stmt.setLong(1, row.getId());
                        try (var rs = stmt.executeQuery()) {
                            assertTrue(rs.next());
                            assertTrue(rs.getBoolean(1));
                        }
                    }
                }
                assertEquals(
                        "{\"a\":1}",
                        mapper.selectRequiredById(row.getId()).getPayload().replace(" ", ""));
                assertEquals(
                        1L,
                        mapper.countBy(Wrapper.ofSelect(JsonRecordEntity.class)
                                .eq(JsonRecordEntity::getPayload, "{\"a\":1}")
                                .count()));
                assertEquals(
                        0L,
                        mapper.countBy(Wrapper.ofSelect(JsonRecordEntity.class)
                                .ne(JsonRecordEntity::getPayload, "{\"a\":1}")
                                .count()));
                assertEquals(
                        1L,
                        mapper.countBy(Wrapper.ofSelect(JsonRecordEntity.class)
                                .in(JsonRecordEntity::getPayload, List.of("{\"a\":1}"))
                                .count()));
                assertEquals(
                        0L,
                        mapper.countBy(Wrapper.ofSelect(JsonRecordEntity.class)
                                .notIn(JsonRecordEntity::getPayload, List.of("{\"a\":1}"))
                                .count()));
                failure(
                        PersistenceException.class,
                        () -> mapper.updateBy(Wrapper.ofUpdate(JsonRecordEntity.class)
                                .set(JsonRecordEntity::getPayload, "{\"changed\":true}")
                                .ne(JsonRecordEntity::getPayload, "{\"a\":1}")
                                .expectOne()));

                mapper.updateBy(Wrapper.ofUpdate(JsonRecordEntity.class)
                        .set(JsonRecordEntity::getPayload, "{\"b\":2}")
                        .eq(JsonRecordEntity::getId, row.getId())
                        .expectOne());
                assertEquals(
                        "{\"b\":2}",
                        mapper.selectRequiredById(row.getId()).getPayload().replace(" ", ""));
                session.rollback();
            }
        } finally {
            try (var cleanup = backend.source().getConnection();
                    var sql = cleanup.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_json_record");
            }
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void intColumnSupportsEnumOnlyWithRegisteredIntegerTypeHandler(Backend backend) throws Exception {
        var missingHandlerConfig = backend.configuration();
        IllegalArgumentException rejected = assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(missingHandlerConfig, CodedEnumMapper.class));
        assertTrue(rejected.getMessage().contains("@DbInt on Enum requires an integer TypeHandler"));

        try (var setup = backend.source().getConnection();
                var sql = setup.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_coded_enum");
            sql.execute("CREATE TABLE strict_coded_enum (id BIGINT PRIMARY KEY, state SMALLINT NOT NULL)");
        }
        try {
            var config = backend.configuration();
            config.getTypeHandlerRegistry().register(TicketState.class, new TicketStateHandler());
            StrictMybatis.register(config, CodedEnumMapper.class);
            StrictMybatis.validate(config);

            try (var session = new SqlSessionFactoryBuilder().build(config).openSession(false)) {
                var mapper = session.getMapper(CodedEnumMapper.class);
                var row = new CodedEnumEntity();
                row.setState(TicketState.OPEN);
                mapper.insert(row);

                var loaded = mapper.selectRequiredOneBy(Wrapper.ofSelect(CodedEnumEntity.class)
                        .eq(CodedEnumEntity::getState, TicketState.OPEN)
                        .one());
                assertEquals(TicketState.OPEN, loaded.getState());

                mapper.updateBy(Wrapper.ofUpdate(CodedEnumEntity.class)
                        .set(CodedEnumEntity::getState, TicketState.CLOSED)
                        .eq(CodedEnumEntity::getId, row.getId())
                        .expectOne());
                assertEquals(
                        TicketState.CLOSED,
                        mapper.selectRequiredById(row.getId()).getState());
                session.rollback();
            }
        } finally {
            try (var cleanup = backend.source().getConnection();
                    var sql = cleanup.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_coded_enum");
            }
        }
    }

    public interface JsonRecordMapper extends IdMapper<JsonRecordEntity> {}

    @DbTable("strict_json_record")
    public static class JsonRecordEntity {
        @DbId
        private Long id;

        @DbJson
        private String payload;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public String getPayload() {
            return payload;
        }

        public void setPayload(String value) {
            payload = value;
        }
    }

    public interface AuditRecordMapper extends IdMapper<AuditRecordEntity> {}

    @DbTable("strict_audit_record")
    public static class AuditRecordEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;

        @DbInt(dbDefault = true)
        private Integer status;

        @DbString(value = 64, nullable = true)
        private String memo;

        @DbTime(readOnly = true)
        private Instant createdAt;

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

        public Integer getStatus() {
            return status;
        }

        public void setStatus(Integer value) {
            status = value;
        }

        public String getMemo() {
            return memo;
        }

        public void setMemo(String value) {
            memo = value;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant value) {
            createdAt = value;
        }
    }

    public enum TicketState {
        OPEN(10),
        CLOSED(20);

        private final int code;

        TicketState(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static TicketState fromCode(int code) {
            for (TicketState candidate : values()) {
                if (candidate.code == code) {
                    return candidate;
                }
            }
            throw new IllegalArgumentException("Unknown TicketState code: " + code);
        }
    }

    public static final class TicketStateHandler extends BaseTypeHandler<TicketState> {
        @Override
        public void setNonNullParameter(PreparedStatement ps, int i, TicketState parameter, JdbcType jdbcType)
                throws SQLException {
            ps.setInt(i, parameter.getCode());
        }

        @Override
        public TicketState getNullableResult(ResultSet rs, String columnName) throws SQLException {
            int code = rs.getInt(columnName);
            if (rs.wasNull()) {
                return null;
            }
            return TicketState.fromCode(code);
        }

        @Override
        public TicketState getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
            int code = rs.getInt(columnIndex);
            if (rs.wasNull()) {
                return null;
            }
            return TicketState.fromCode(code);
        }

        @Override
        public TicketState getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
            int code = cs.getInt(columnIndex);
            if (cs.wasNull()) {
                return null;
            }
            return TicketState.fromCode(code);
        }
    }

    public interface CodedEnumMapper extends IdMapper<CodedEnumEntity> {}

    @DbTable("strict_coded_enum")
    public static class CodedEnumEntity {
        @DbId
        private Long id;

        @DbInt(IntSize.SMALL)
        private TicketState state;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public TicketState getState() {
            return state;
        }

        public void setState(TicketState value) {
            state = value;
        }
    }
}
