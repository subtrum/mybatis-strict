package io.github.subtrum.mybatisstrict.internal.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbJson;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.dialect.H2Dialect;
import io.github.subtrum.mybatisstrict.internal.dialect.MySqlDialect;
import io.github.subtrum.mybatisstrict.internal.dialect.PostgreSqlDialect;
import io.github.subtrum.mybatisstrict.internal.dialect.RenderedSql;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.DeleteSpec;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.UpdateSpec;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.wrapper.Sort;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SqlRendererTest {
    private static final Dialect MYSQL = new MySqlDialect();
    private static final Dialect POSTGRES = new PostgreSqlDialect();
    private static final Dialect H2 = new H2Dialect();

    @Test
    void rendersAllPredicatesSortingAndPaginationAcrossDialects() {
        EntityMetadata meta = new EntityMetadata(ItemEntity.class, true);
        var request = Wrapper.ofSelect(ItemEntity.class)
                .eq(ItemEntity::getTenantId, "t1")
                .ne(ItemEntity::getStatus, 0)
                .gt(ItemEntity::getScore, 1)
                .ge(ItemEntity::getScore, 2)
                .lt(ItemEntity::getScore, 100)
                .le(ItemEntity::getScore, 99)
                .between(ItemEntity::getScore, 10, 50)
                .in(ItemEntity::getStatus, List.of(1, 2))
                .notIn(ItemEntity::getStatus, List.of(9))
                .isNull(ItemEntity::getMemo)
                .isNotNull(ItemEntity::getPayload)
                .likePrefix(ItemEntity::getTitle, "a%_!b")
                .page(Paging.of(2, 10), Sort.asc(ItemEntity::getScore), Sort.desc(ItemEntity::getTitle));
        QuerySpec<?, ?> spec = QueryAccess.querySpec(request);

        RenderedSql mysqlSql = new SqlRenderer(MYSQL).selectRows(meta, spec);
        assertTrue(mysqlSql.getSql().contains("FROM `items` WHERE "));
        assertTrue(mysqlSql.getSql().contains("`title` LIKE ? ESCAPE '!'"));
        assertTrue(mysqlSql.getSql().contains("`memo` IS NULL"));
        assertTrue(mysqlSql.getSql().contains("`payload` IS NOT NULL"));
        assertTrue(mysqlSql.getSql().contains("`score` BETWEEN ? AND ?"));
        assertTrue(mysqlSql.getSql().contains("ORDER BY `score` ASC, `title` DESC, `id` DESC, `tenant_id` DESC"));
        assertTrue(mysqlSql.getSql().endsWith(" LIMIT ? OFFSET ?"));
        // Verify likePrefix escaped %, _, ! and appended %
        assertTrue(mysqlSql.getParameters().stream().anyMatch(p -> "a!%!_!!b%".equals(p.getValue())));
        // Last two parameters for MySQL pagination: limit=10, offset=10
        int n = mysqlSql.getParameters().size();
        assertEquals(10, mysqlSql.getParameters().get(n - 2).getValue());
        assertEquals(10L, mysqlSql.getParameters().get(n - 1).getValue());

        RenderedSql h2Sql = new SqlRenderer(H2).selectRows(meta, spec);
        assertTrue(h2Sql.getSql().endsWith(" OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
        assertEquals(10L, h2Sql.getParameters().get(n - 2).getValue());
        assertEquals(10, h2Sql.getParameters().get(n - 1).getValue());

        RenderedSql pgCount = new SqlRenderer(POSTGRES).countRows(meta, spec);
        assertTrue(pgCount.getSql().startsWith("SELECT COUNT(*) FROM \"items\" WHERE "));

        RenderedSql pgExists = new SqlRenderer(POSTGRES).existsRow(meta, spec);
        assertTrue(pgExists.getSql().startsWith("SELECT EXISTS(SELECT 1 FROM \"items\" WHERE "));
        assertTrue(pgExists.getSql().endsWith(" LIMIT 1)"));
    }

    @Test
    void rendersInsertUpdateAndKeyStatementsWithDialectPlaceholders() {
        EntityMetadata meta = new EntityMetadata(ItemEntity.class, true);
        ItemEntity row = new ItemEntity();
        row.setId(42L);
        row.setTenantId("t1");
        row.setTitle("hello");
        row.setScore(5);
        row.setPayload("{\"k\":1}");

        RenderedSql mysqlInsert = new SqlRenderer(MYSQL).insert(meta, List.of(row));
        assertTrue(mysqlInsert.getSql().contains("CAST(? AS JSON)"));
        assertTrue(mysqlInsert.getSql().contains("DEFAULT"));
        assertEquals(false, mysqlInsert.getSql().contains("created_at"));

        RenderedSql h2Insert = new SqlRenderer(H2).insert(meta, List.of(row));
        assertTrue(h2Insert.getSql().contains("? FORMAT JSON"));

        var updateRequest = Wrapper.ofUpdate(ItemEntity.class)
                .set(ItemEntity::getPayload, "{\"k\":2}")
                .setNull(ItemEntity::getMemo)
                .eq(ItemEntity::getTenantId, "t1")
                .eq(ItemEntity::getId, 42L)
                .expectOne();
        UpdateSpec<?> updateSpec = QueryAccess.updateSpec(updateRequest);
        RenderedSql mysqlUpdate = new SqlRenderer(MYSQL).update(meta, updateSpec);
        assertEquals(
                "UPDATE `items` SET `payload` = CAST(? AS JSON), `memo` = NULL WHERE `tenant_id` = ? AND `id` = ?",
                mysqlUpdate.getSql());

        RenderedSql selectKeys = new SqlRenderer(POSTGRES).selectByIds(meta, "t1", List.of(1L, 2L));
        assertTrue(selectKeys.getSql().endsWith(" WHERE \"tenant_id\" = ? AND \"id\" IN (?, ?)"));

        RenderedSql deleteKeys = new SqlRenderer(POSTGRES).deleteByIds(meta, "t1", List.of(1L, 2L), List.of());
        assertEquals("DELETE FROM \"items\" WHERE \"tenant_id\" = ? AND \"id\" IN (?, ?)", deleteKeys.getSql());
        assertEquals(3, deleteKeys.getParameters().size());

        Instant createdAt = Instant.parse("2026-12-14T00:00:00Z");
        var deleteGuard = Wrapper.ofDelete(ItemEntity.class)
                .eq(ItemEntity::getStatus, 0)
                .eq(ItemEntity::getPayload, "{\"k\":1}")
                .eq(ItemEntity::getCreatedAt, createdAt)
                .isNull(ItemEntity::getMemo)
                .build();
        DeleteSpec<?> deleteSpec = QueryAccess.deleteSpec(deleteGuard);

        RenderedSql mysqlDelete =
                new SqlRenderer(MYSQL).deleteByIds(meta, "t1", List.of(1L, 2L), deleteSpec.getConditions());
        assertEquals(
                "DELETE FROM `items` WHERE `tenant_id` = ? AND `id` IN (?, ?) AND `status` = ? AND `payload` = CAST(? AS JSON) AND `created_at` = ? AND `memo` IS NULL",
                mysqlDelete.getSql());
        assertEquals(6, mysqlDelete.getParameters().size());
        assertEquals("t1", mysqlDelete.getParameters().get(0).getValue());
        assertEquals(1L, mysqlDelete.getParameters().get(1).getValue());
        assertEquals(2L, mysqlDelete.getParameters().get(2).getValue());
        assertEquals(0, mysqlDelete.getParameters().get(3).getValue());
        assertEquals("{\"k\":1}", mysqlDelete.getParameters().get(4).getValue());
        assertEquals(createdAt, mysqlDelete.getParameters().get(5).getValue());

        RenderedSql h2Delete = new SqlRenderer(H2).deleteByIds(meta, "t1", List.of(1L), deleteSpec.getConditions());
        assertTrue(h2Delete.getSql().contains("\"payload\" = ? FORMAT JSON"));

        // Non-partitioned entity delete with extra predicate
        EntityMetadata plainMeta = new EntityMetadata(DictEntity.class, true);
        var plainCond =
                Wrapper.ofDelete(DictEntity.class).eq(DictEntity::getCode, "A").build();
        RenderedSql pgPlainDelete = new SqlRenderer(POSTGRES)
                .deleteByIds(
                        plainMeta,
                        null,
                        List.of(7L),
                        QueryAccess.deleteSpec(plainCond).getConditions());
        assertEquals("DELETE FROM \"dicts\" WHERE \"id\" IN (?) AND \"code\" = ?", pgPlainDelete.getSql());
        assertEquals(7L, pgPlainDelete.getParameters().get(0).getValue());
        assertEquals("A", pgPlainDelete.getParameters().get(1).getValue());
    }

    @Test
    void rendersNoWhereQueriesAndEnforcesPartitionAndFreezeGuards() {
        EntityMetadata plainMeta = new EntityMetadata(DictEntity.class, true);
        var listReq = Wrapper.ofSelect(DictEntity.class).noWhere().list(50, Sort.asc(DictEntity::getCode));
        QuerySpec<?, ?> listSpec = QueryAccess.querySpec(listReq);

        RenderedSql mysqlList = new SqlRenderer(MYSQL).selectRows(plainMeta, listSpec);
        assertFalse(mysqlList.getSql().contains(" WHERE "));
        assertTrue(mysqlList.getSql().contains("FROM `dicts` ORDER BY `code` ASC LIMIT 50"));
        assertTrue(mysqlList.getParameters().isEmpty());

        var pageReq = Wrapper.ofSelect(DictEntity.class).noWhere().page(Paging.of(2, 10));
        QuerySpec<?, ?> pageSpec = QueryAccess.querySpec(pageReq);
        RenderedSql pgCount = new SqlRenderer(POSTGRES).countRows(plainMeta, pageSpec);
        assertEquals("SELECT COUNT(*) FROM \"dicts\"", pgCount.getSql());
        RenderedSql pgPage = new SqlRenderer(POSTGRES).selectRows(plainMeta, pageSpec);
        assertFalse(pgPage.getSql().contains(" WHERE "));
        assertTrue(pgPage.getSql().endsWith("ORDER BY \"id\" DESC LIMIT ? OFFSET ?"));

        // Partitioned entities reject noWhere() eagerly with MS-Q-0006.
        var partitionErr = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(ItemEntity.class).noWhere());
        assertTrue(partitionErr.getMessage().contains("MS-Q-0006"));

        var partPartitionErr = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofPartSelect(ItemEntity.class)
                        .select(ItemEntity::getId)
                        .noWhere());
        assertTrue(partPartitionErr.getMessage().contains("MS-Q-0006"));

        // Parent builder freezes upon noWhere(), and NoWhereSelectBuilder freezes upon terminal call.
        var parent = Wrapper.ofSelect(DictEntity.class);
        var noWhere = parent.noWhere();
        var parentReuse = assertThrows(IllegalStateException.class, () -> parent.eq(DictEntity::getCode, "a"));
        assertTrue(parentReuse.getMessage().contains("MS-Q-0002"));
        noWhere.list(10);
        var terminalReuse = assertThrows(IllegalStateException.class, () -> noWhere.page(Paging.of(1, 10)));
        assertTrue(terminalReuse.getMessage().contains("MS-Q-0002"));
    }

    @DbTable("dicts")
    public static class DictEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String code;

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
    }

    @DbTable("items")
    public static class ItemEntity {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(32)
        private String tenantId;

        @DbString(64)
        private String title;

        @DbInt(dbDefault = true)
        private Integer status;

        @DbInt
        private Integer score;

        @DbString(value = 64, nullable = true)
        private String memo;

        @DbJson(nullable = true)
        private String payload;

        @DbTime(readOnly = true)
        private Instant createdAt;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public String getTenantId() {
            return tenantId;
        }

        public void setTenantId(String value) {
            tenantId = value;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String value) {
            title = value;
        }

        public Integer getStatus() {
            return status;
        }

        public void setStatus(Integer value) {
            status = value;
        }

        public Integer getScore() {
            return score;
        }

        public void setScore(Integer value) {
            score = value;
        }

        public String getMemo() {
            return memo;
        }

        public void setMemo(String value) {
            memo = value;
        }

        public String getPayload() {
            return payload;
        }

        public void setPayload(String value) {
            payload = value;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant value) {
            createdAt = value;
        }
    }
}
