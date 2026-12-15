package io.github.subtrum.mybatisstrict.tests.mapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbJson;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.internal.lambda.LambdaResolver;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Getter;
import io.github.subtrum.mybatisstrict.wrapper.Sort;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.DeleteProvider;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.InsertProvider;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.SelectProvider;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.UpdateProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class ContractValidationTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @Test
    void queryCardinalityAndBuildRules() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class)
                        .eq(UserEntity::getStatus, 1)
                        .list(0));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class)
                        .eq(UserEntity::getStatus, 1)
                        .list(2001));
        var reusedUnfiltered = Wrapper.ofSelect(UserEntity.class);
        reusedUnfiltered.eq(UserEntity::getStatus, 1);
        assertThrows(IllegalStateException.class, () -> reusedUnfiltered.eq(UserEntity::getUserName, "sibling"));
        var reusedRow = Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class);
        reusedRow.eq(UserEntity::getStatus, 1);
        assertThrows(IllegalStateException.class, () -> reusedRow.eq(UserEntity::getUserName, "sibling"));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofPartSelect(UserEntity.class).select());
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId, UserEntity::getId));
        var builder = Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getId, 1L);
        builder.one();
        assertThrows(IllegalStateException.class, () -> builder.eq(UserEntity::getStatus, 1));
        var updateEntry = Wrapper.ofUpdate(UserEntity.class);
        var assignedUpdate = updateEntry.set(UserEntity::getStatus, 2);
        assertThrows(IllegalStateException.class, () -> updateEntry.set(UserEntity::getRemark, "x"));
        assertThrows(IllegalStateException.class, () -> updateEntry.setNull(UserEntity::getRemark));
        var conditionalUpdate = assignedUpdate.eq(UserEntity::getId, 1L);
        assertThrows(IllegalStateException.class, () -> assignedUpdate.set(UserEntity::getRemark, "x"));
        assertThrows(IllegalStateException.class, () -> assignedUpdate.eq(UserEntity::getStatus, 1));
        conditionalUpdate.expectOne();
        assertThrows(IllegalStateException.class, () -> conditionalUpdate.eq(UserEntity::getStatus, 1));
        assertThrows(IllegalStateException.class, conditionalUpdate::expectOne);
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class)
                        .eq(UserEntity::getId, 1L)
                        .page(null));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).noWhere().page(null));

        // DeleteBuilder freeze & sibling-branch isolation
        var deleteEntry = Wrapper.ofDelete(UserEntity.class);
        var conditionalDelete = deleteEntry.eq(UserEntity::getStatus, 0);
        assertThrows(IllegalStateException.class, () -> deleteEntry.eq(UserEntity::getRemark, "x"));
        assertThrows(IllegalStateException.class, deleteEntry::keyOnly);
        conditionalDelete.build();
        assertThrows(IllegalStateException.class, () -> conditionalDelete.eq(UserEntity::getRemark, "x"));
        assertThrows(IllegalStateException.class, conditionalDelete::build);

        var keyOnlyEntry = Wrapper.ofDelete(UserEntity.class);
        keyOnlyEntry.keyOnly();
        assertThrows(IllegalStateException.class, () -> keyOnlyEntry.eq(UserEntity::getStatus, 0));
        assertThrows(IllegalStateException.class, keyOnlyEntry::keyOnly);
    }

    @DbTable("json_only")
    static class JsonColumnDO {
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

    @Test
    void rejectsInvertedBetweenNonTextLeftLikeAndNullGetter() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).between(UserEntity::getStatus, 10, 5));
        assertDoesNotThrow(() -> Wrapper.ofSelect(UserEntity.class)
                .between(UserEntity::getStatus, 5, 5)
                .one());
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(JsonColumnDO.class).likePrefix(JsonColumnDO::getPayload, "a"));
        assertThrows(IllegalArgumentException.class, () -> LambdaResolver.property(UserEntity.class, null));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void cachedGetterStillChecksEntityType() {
        Getter<UserEntity, Long> getter = UserEntity::getId;
        assertEquals("id", LambdaResolver.property(UserEntity.class, getter));
        assertThrows(IllegalArgumentException.class, () -> LambdaResolver.property(OrderEntity.class, (Getter) getter));
        assertEquals("id", LambdaResolver.property(UserEntity.class, getter));
    }

    @Test
    void conditionsRejectAbsentOrAmbiguousInput() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getUserName, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).in(UserEntity::getId, List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).in(UserEntity::getId, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).in(UserEntity::getId, Arrays.asList(1L, null)));
        var oversizedIds = LongStream.range(0, 201).boxed().collect(Collectors.toList());
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).notIn(UserEntity::getId, oversizedIds));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).likePrefix(UserEntity::getUserName, ""));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class).eq(u -> u.getId(), 1L));
        assertThrows(IllegalArgumentException.class, () -> Sort.desc());
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(UserEntity.class)
                        .eq(UserEntity::getId, 1L)
                        .list(20, Sort.desc(UserEntity::getId), Sort.asc(UserEntity::getId)));
    }

    @Test
    void updateAndPartitionGuards() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(UserEntity.class)
                        .set(UserEntity::getStatus, 1)
                        .eq(UserEntity::getId, 1L)
                        .expect(0));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getId, 1L));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getRemark, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(UserEntity.class)
                        .setNull(UserEntity::getRemark)
                        .set(UserEntity::getRemark, "x"));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(OrderEntity.class).set(OrderEntity::getBucket, "b0"));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofUpdate(OrderEntity.class)
                        .set(OrderEntity::getNote, "x")
                        .eq(OrderEntity::getId, 1L)
                        .expectOne());
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(OrderEntity.class)
                        .eq(OrderEntity::getId, 1L)
                        .list(20));
        assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofSelect(OrderEntity.class)
                        .isNotNull(OrderEntity::getBucket)
                        .list(20));

        // DeleteCondition rejects @DbId and @DbPartitionKey with MS-Q-0004 (both entry & conditional builder),
        // while allowing keyOnly() on partitioned entities too.
        var deleteIdErr = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofDelete(UserEntity.class).eq(UserEntity::getId, 1L));
        assertTrue(deleteIdErr.getMessage().contains("MS-Q-0004"), deleteIdErr.getMessage());
        var deleteIdAfterCond = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofDelete(UserEntity.class)
                        .eq(UserEntity::getStatus, 0)
                        .eq(UserEntity::getId, 1L));
        assertTrue(deleteIdAfterCond.getMessage().contains("MS-Q-0004"), deleteIdAfterCond.getMessage());
        var deletePartitionErr = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofDelete(OrderEntity.class).eq(OrderEntity::getBucket, "b0"));
        assertTrue(deletePartitionErr.getMessage().contains("MS-Q-0004"), deletePartitionErr.getMessage());
        var deletePartitionAfterCond = assertThrows(
                IllegalArgumentException.class,
                () -> Wrapper.ofDelete(OrderEntity.class)
                        .eq(OrderEntity::getNote, "x")
                        .in(OrderEntity::getBucket, List.of("b0")));
        assertTrue(deletePartitionAfterCond.getMessage().contains("MS-Q-0004"), deletePartitionAfterCond.getMessage());
        assertDoesNotThrow(() -> Wrapper.ofDelete(OrderEntity.class).keyOnly());
    }

    @Test
    void paginationAndRowBounds() {
        assertThrows(IllegalArgumentException.class, () -> new Paging(0, 20));
        assertThrows(IllegalArgumentException.class, () -> new Paging(1, 201));
        assertThrows(IllegalArgumentException.class, () -> Wrapper.ofSelect(UserEntity.class, WrongName.class));
        assertThrows(IllegalArgumentException.class, () -> Wrapper.ofSelect(UserEntity.class, WrongType.class));
    }

    public static final class WrongName {
        private String unknown;

        public WrongName() {}

        public WrongName(String unknown) {
            this.unknown = unknown;
        }

        public String getUnknown() {
            return unknown;
        }

        public void setUnknown(String value) {
            this.unknown = value;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other == null || getClass() != other.getClass()) {
                return false;
            }
            WrongName that = (WrongName) other;
            return Objects.equals(unknown, that.getUnknown());
        }

        @Override
        public int hashCode() {
            return Objects.hash(unknown);
        }

        @Override
        public String toString() {
            return "WrongName[" + "unknown=" + unknown + "]";
        }
    }

    public static final class WrongType {
        private Long status;

        public WrongType() {}

        public WrongType(Long status) {
            this.status = status;
        }

        public Long getStatus() {
            return status;
        }

        public void setStatus(Long value) {
            this.status = value;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other == null || getClass() != other.getClass()) {
                return false;
            }
            WrongType that = (WrongType) other;
            return Objects.equals(status, that.getStatus());
        }

        @Override
        public int hashCode() {
            return Objects.hash(status);
        }

        @Override
        public String toString() {
            return "WrongType[" + "status=" + status + "]";
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void startupRejectsInvalidMappingsAndMethods(Backend b) {
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), MissingTableMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), PrimitiveIdMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), DuplicateColumnMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), WrongPartitionMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), SqlAnnotationMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), MissingPageMapper.class));
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), ReservedParamMapper.class));
    }

    @ParameterizedTest
    @MethodSource("databases")
    void repeatedSqlAnnotationsAreRejected(Backend b) {
        for (Class<?> mapper : List.of(
                RepeatedSelect.class,
                RepeatedInsert.class,
                RepeatedUpdate.class,
                RepeatedDelete.class,
                RepeatedSelectProvider.class,
                RepeatedInsertProvider.class,
                RepeatedUpdateProvider.class,
                RepeatedDeleteProvider.class)) {
            var configuration = b.configuration();
            configuration.setDatabaseId(b.getName());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> StrictMybatis.register(configuration, mapper),
                    mapper.getName());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void effectiveParameterNamesRespectReservedPrefix(Backend b) {
        assertThrows(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(b.configuration(), ImplicitReserved.class));
        assertThrows(
                IllegalArgumentException.class, () -> StrictMybatis.register(b.configuration(), ImplicitPage.class));
        assertThrows(
                IllegalArgumentException.class, () -> StrictMybatis.register(b.configuration(), WrongPageType.class));
        assertDoesNotThrow(() -> StrictMybatis.register(b.configuration(), RenamedParameter.class));
        var noActualNames = b.configuration();
        noActualNames.setUseActualParamName(false);
        assertDoesNotThrow(() -> StrictMybatis.register(noActualNames, ImplicitReserved.class));
    }

    public interface ImplicitReserved extends IdMapper<UserEntity> {
        List<UserEntity> find(String _private);
    }

    public interface ImplicitPage {
        Page<UserSummaryRow> find(Paging _page);
    }

    public interface WrongPageType {
        Page<UserSummaryRow> find(@Param("_page") String page);
    }

    public interface RenamedParameter {
        List<UserEntity> find(@Param("status") String _private);
    }

    public static class SqlProvider {
        public static String sql() {
            return "SELECT 1";
        }
    }

    public static class MissingTable {
        @DbId
        private Long id;
    }

    public interface MissingTableMapper extends IdMapper<MissingTable> {}

    @DbTable("bad")
    public static class PrimitiveId {
        @DbId
        private long id;
    }

    public interface PrimitiveIdMapper extends IdMapper<PrimitiveId> {}

    @DbTable("bad")
    public static class DuplicateColumn {
        @DbId
        private Long id;

        @DbString(value = 32, column = "same")
        private String a;

        @DbString(value = 32, column = "SAME")
        private String b;
    }

    public interface DuplicateColumnMapper extends IdMapper<DuplicateColumn> {}

    public interface WrongPartitionMapper extends PartitionMapper<OrderEntity, Integer> {}

    public interface SqlAnnotationMapper extends IdMapper<UserEntity> {
        @Select("SELECT 1")
        int direct();
    }

    public interface MissingPageMapper extends IdMapper<UserEntity> {
        Page<UserSummaryRow> broken();
    }

    public interface ReservedParamMapper extends IdMapper<UserEntity> {
        List<UserEntity> broken(@Param("_query") String value);
    }

    public interface RepeatedSelect extends IdMapper<UserEntity> {
        @Select(value = "SELECT 1", databaseId = "mysql")
        @Select(value = "SELECT 1", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedInsert {
        @Insert(value = "SELECT 1", databaseId = "mysql")
        @Insert(value = "SELECT 1", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedUpdate extends IdMapper<UserEntity> {
        @Update(value = "SELECT 1", databaseId = "mysql")
        @Update(value = "SELECT 1", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedDelete {
        @Delete(value = "SELECT 1", databaseId = "mysql")
        @Delete(value = "SELECT 1", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedSelectProvider {
        @SelectProvider(type = SqlProvider.class, method = "sql", databaseId = "mysql")
        @SelectProvider(type = SqlProvider.class, method = "sql", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedInsertProvider extends IdMapper<UserEntity> {
        @InsertProvider(type = SqlProvider.class, method = "sql", databaseId = "mysql")
        @InsertProvider(type = SqlProvider.class, method = "sql", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedUpdateProvider {
        @UpdateProvider(type = SqlProvider.class, method = "sql", databaseId = "mysql")
        @UpdateProvider(type = SqlProvider.class, method = "sql", databaseId = "postgres")
        int direct();
    }

    public interface RepeatedDeleteProvider extends IdMapper<UserEntity> {
        @DeleteProvider(type = SqlProvider.class, method = "sql", databaseId = "mysql")
        @DeleteProvider(type = SqlProvider.class, method = "sql", databaseId = "postgres")
        int direct();
    }
}
