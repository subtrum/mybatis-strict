package io.github.subtrum.mybatisstrict.tests.insert;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class BatchInsertContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void splitAndInputBoundariesWithoutActualParameterNames(Backend b) throws Exception {
        b.reset();
        var configuration = b.configuration();
        configuration.setUseActualParamName(false);
        StrictMybatis.register(configuration, UserMapper.class);
        StrictMybatis.validate(configuration);
        var factory = new SqlSessionFactoryBuilder().build(configuration);
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            failure(IllegalArgumentException.class, () -> mapper.selectById(null));
            failure(IllegalArgumentException.class, () -> mapper.insertListMax200(null));
            failure(IllegalArgumentException.class, () -> mapper.selectByIdsMax200(null));

            var single = UserEntity.named("single");
            mapper.insert(single);
            assertNotNull(single.getId());
            assertEquals("single", mapper.selectRequiredById(single.getId()).getUserName());
            var keyOnly = Wrapper.ofDelete(UserEntity.class).keyOnly();
            var nullCondSingle = failure(IllegalArgumentException.class, () -> mapper.deleteById(single.getId(), null));
            assertTrue(nullCondSingle.getMessage().contains("MS-Q-0008"), nullCondSingle.getMessage());
            mapper.deleteById(single.getId(), keyOnly);
            var rows = IntStream.range(0, 401)
                    .mapToObj(i -> UserEntity.named("u" + i))
                    .collect(Collectors.toList());
            failure(IllegalArgumentException.class, () -> mapper.insertListMax200(rows));
            assertTrue(mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                            .isNotNull(UserEntity::getId)
                            .list(2000))
                    .isEmpty());
            mapper.insertListSplit(rows);
            assertTrue(rows.stream().allMatch(r -> r.getId() != null));
            Set<Long> ids = rows.stream().map(UserEntity::getId).collect(Collectors.toSet());
            assertEquals(401, ids.size());
            assertEquals(401, mapper.selectByIdsSplit(ids).size());
            failure(IllegalArgumentException.class, () -> mapper.selectByIdsMax200(ids));
            failure(IllegalArgumentException.class, () -> mapper.insert(userEntityWithId()));
            failure(IllegalArgumentException.class, () -> mapper.insertListMax200(List.of()));
            failure(IllegalArgumentException.class, () -> mapper.selectByIdsSplit(Set.of()));
            Set<Long> nullKey = new HashSet<>();
            nullKey.add(null);
            failure(IllegalArgumentException.class, () -> mapper.deleteByIdsMax200(nullKey, keyOnly));
            var nullCondBatch =
                    failure(IllegalArgumentException.class, () -> mapper.deleteByIdsMax200(Set.of(1L), null));
            assertTrue(nullCondBatch.getMessage().contains("MS-Q-0008"), nullCondBatch.getMessage());
            var nullCondSplit = failure(IllegalArgumentException.class, () -> mapper.deleteByIdsSplit(ids, null));
            assertTrue(nullCondSplit.getMessage().contains("MS-Q-0008"), nullCondSplit.getMessage());
            mapper.deleteByIdsSplit(ids, keyOnly);
            assertTrue(mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                            .isNotNull(UserEntity::getId)
                            .list(2000))
                    .isEmpty());

            // B-08: Pre-validate entire split batch before inserting chunk 1 (invalid element #201 & cross-batch dup).
            var invalidTail = new ArrayList<UserEntity>();
            for (int i = 0; i < 200; i++) {
                invalidTail.add(UserEntity.named("pre-" + i));
            }
            invalidTail.add(userEntityWithId());
            failure(IllegalArgumentException.class, () -> mapper.insertListSplit(invalidTail));
            assertEquals(
                    0L,
                    mapper.countBy(Wrapper.ofSelect(UserEntity.class)
                            .isNotNull(UserEntity::getId)
                            .count()));
            assertTrue(invalidTail.subList(0, 200).stream().allMatch(r -> r.getId() == null));

            var crossBatchDup = new ArrayList<UserEntity>();
            for (int i = 0; i < 200; i++) {
                crossBatchDup.add(UserEntity.named("dup-" + i));
            }
            crossBatchDup.add(crossBatchDup.get(0));
            failure(IllegalArgumentException.class, () -> mapper.insertListSplit(crossBatchDup));
            assertEquals(
                    0L,
                    mapper.countBy(Wrapper.ofSelect(UserEntity.class)
                            .isNotNull(UserEntity::getId)
                            .count()));

            // Verify failed insert clears pre-assigned Snowflake IDs across split batches so callers can retry.
            var tooLong = new ArrayList<UserEntity>();
            for (int i = 0; i < 200; i++) {
                tooLong.add(UserEntity.named("ok-" + i));
            }
            tooLong.add(UserEntity.named("x".repeat(300)));
            failure(PersistenceException.class, () -> mapper.insertListSplit(tooLong));
            assertTrue(tooLong.stream().allMatch(r -> r.getId() == null));

            // Verify insertListSplit preserves pre-existing caller IDs when rejecting non-null IDs.
            var preAssigned = userEntityWithId();
            failure(IllegalArgumentException.class, () -> mapper.insertListSplit(List.of(preAssigned)));
            assertEquals(12L, preAssigned.getId());
            session.rollback();
        }
    }

    private UserEntity userEntityWithId() {
        var row = UserEntity.named("already");
        row.setId(12L);
        return row;
    }
}
