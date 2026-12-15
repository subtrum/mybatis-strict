package io.github.subtrum.mybatisstrict.tests.startup;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Verifies startup schema checks for PRIMARY KEY and non-partial UNIQUE index coverage. */
public class SchemaUniqueKeyTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @ParameterizedTest
    @MethodSource("databases")
    void requiresPrimaryKeyOrUniqueIndexCoveringIdOrPartitionAndId(Backend b) throws Exception {
        try (var connection = b.source().getConnection();
                var sql = connection.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_no_pk");
            sql.execute("CREATE TABLE strict_no_pk (id BIGINT NOT NULL, code VARCHAR(32) NOT NULL)");
            sql.execute("DROP TABLE IF EXISTS strict_unique_id");
            sql.execute("CREATE TABLE strict_unique_id (id BIGINT NOT NULL, code VARCHAR(32) NOT NULL, UNIQUE (id))");
            sql.execute("DROP TABLE IF EXISTS strict_wide_pk");
            sql.execute("CREATE TABLE strict_wide_pk (id BIGINT NOT NULL, code VARCHAR(32) NOT NULL, "
                    + "PRIMARY KEY (id, code))");
            sql.execute("DROP TABLE IF EXISTS strict_part_no_pk");
            sql.execute("CREATE TABLE strict_part_no_pk (id BIGINT NOT NULL, tenant_id VARCHAR(32) NOT NULL)");
            sql.execute("DROP TABLE IF EXISTS strict_part_pk");
            sql.execute("CREATE TABLE strict_part_pk (id BIGINT NOT NULL, tenant_id VARCHAR(32) NOT NULL, "
                    + "PRIMARY KEY (tenant_id, id))");
        }
        try {
            var noPkConfig = b.configuration();
            StrictMybatis.register(noPkConfig, NoPkMapper.class);
            var noPkError = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(noPkConfig));
            assertTrue(noPkError.getMessage().contains("MS-S-0005"), noPkError.getMessage());
            assertTrue(noPkError.getMessage().contains("PRIMARY KEY or UNIQUE"), noPkError.getMessage());

            var widePkConfig = b.configuration();
            StrictMybatis.register(widePkConfig, WidePkMapper.class);
            var widePkError = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(widePkConfig));
            assertTrue(widePkError.getMessage().contains("MS-S-0005"), widePkError.getMessage());

            var uniqueIdConfig = b.configuration();
            StrictMybatis.register(uniqueIdConfig, UniqueIdMapper.class);
            assertDoesNotThrow(() -> StrictMybatis.validate(uniqueIdConfig));

            var partNoPkConfig = b.configuration();
            StrictMybatis.register(partNoPkConfig, PartNoPkMapper.class);
            var partNoPkError =
                    assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(partNoPkConfig));
            assertTrue(partNoPkError.getMessage().contains("MS-S-0005"), partNoPkError.getMessage());

            var partPkConfig = b.configuration();
            StrictMybatis.register(partPkConfig, PartPkMapper.class);
            assertDoesNotThrow(() -> StrictMybatis.validate(partPkConfig));
        } finally {
            try (var connection = b.source().getConnection();
                    var sql = connection.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_no_pk");
                sql.execute("DROP TABLE IF EXISTS strict_unique_id");
                sql.execute("DROP TABLE IF EXISTS strict_wide_pk");
                sql.execute("DROP TABLE IF EXISTS strict_part_no_pk");
                sql.execute("DROP TABLE IF EXISTS strict_part_pk");
            }
        }
    }

    @Test
    void postgresIncludeUniqueIndexPassesAndInvalidConcurrentIndexFails() throws Exception {
        Backend pg = Backend.postgres();
        try (var connection = pg.source().getConnection();
                var sql = connection.createStatement()) {
            sql.execute("DROP TABLE IF EXISTS strict_pg_include");
            sql.execute("CREATE TABLE strict_pg_include (id BIGINT NOT NULL, note VARCHAR(32) NOT NULL)");
            sql.execute("CREATE UNIQUE INDEX strict_pg_include_uidx ON strict_pg_include (id) INCLUDE (note)");

            sql.execute("DROP TABLE IF EXISTS strict_pg_invalid_uidx");
            sql.execute("CREATE TABLE strict_pg_invalid_uidx (id BIGINT NOT NULL, code VARCHAR(20) NOT NULL)");
            sql.execute("INSERT INTO strict_pg_invalid_uidx VALUES (1, 'a'), (1, 'b')");
            assertThrows(
                    Exception.class,
                    () -> sql.execute(
                            "CREATE UNIQUE INDEX CONCURRENTLY strict_pg_bad_uidx ON strict_pg_invalid_uidx (id)"));
        }
        try {
            var pgConfig = pg.configuration();
            StrictMybatis.register(pgConfig, PgIncludeMapper.class);
            assertDoesNotThrow(() -> StrictMybatis.validate(pgConfig));

            var invalidIdxConfig = pg.configuration();
            StrictMybatis.register(invalidIdxConfig, PgInvalidUidxMapper.class);
            var invalidIdxError =
                    assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(invalidIdxConfig));
            assertTrue(invalidIdxError.getMessage().contains("MS-S-0005"), invalidIdxError.getMessage());
            assertTrue(invalidIdxError.getMessage().contains("PRIMARY KEY or UNIQUE"), invalidIdxError.getMessage());
        } finally {
            try (var connection = pg.source().getConnection();
                    var sql = connection.createStatement()) {
                sql.execute("DROP TABLE IF EXISTS strict_pg_include");
                sql.execute("DROP TABLE IF EXISTS strict_pg_invalid_uidx");
            }
        }
    }

    public interface NoPkMapper extends IdMapper<NoPkEntity> {}

    @DbTable("strict_no_pk")
    public static class NoPkEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;
    }

    public interface WidePkMapper extends IdMapper<WidePkEntity> {}

    @DbTable("strict_wide_pk")
    public static class WidePkEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;
    }

    public interface UniqueIdMapper extends IdMapper<UniqueIdEntity> {}

    @DbTable("strict_unique_id")
    public static class UniqueIdEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;
    }

    public interface PartNoPkMapper extends PartitionMapper<PartNoPkEntity, String> {}

    @DbTable("strict_part_no_pk")
    public static class PartNoPkEntity {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(32)
        private String tenantId;
    }

    public interface PartPkMapper extends PartitionMapper<PartPkEntity, String> {}

    @DbTable("strict_part_pk")
    public static class PartPkEntity {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(32)
        private String tenantId;
    }

    public interface PgIncludeMapper extends IdMapper<PgIncludeEntity> {}

    @DbTable("strict_pg_include")
    public static class PgIncludeEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String note;
    }

    public interface PgInvalidUidxMapper extends IdMapper<PgInvalidUidxEntity> {}

    @DbTable("strict_pg_invalid_uidx")
    public static class PgInvalidUidxEntity {
        @DbId
        private Long id;

        @DbString(20)
        private String code;
    }
}
