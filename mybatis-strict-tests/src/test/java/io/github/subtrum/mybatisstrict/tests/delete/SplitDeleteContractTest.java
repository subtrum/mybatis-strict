package io.github.subtrum.mybatisstrict.tests.delete;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static io.github.subtrum.mybatisstrict.tests.support.Assertions.rowCountFailure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.DeleteCondition;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class SplitDeleteContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void splitDeleteStopsAtFailingChunkAndCallerRollbackRestoresAllRows(Backend b) throws Exception {
        b.reset();
        var factory = b.factory();
        var rows = IntStream.range(0, 401)
                .mapToObj(i -> UserEntity.named("rollback" + i))
                .collect(Collectors.toList());
        try (var session = factory.openSession(false)) {
            session.getMapper(UserMapper.class).insertListSplit(rows);
            session.commit();
        }
        // Chunk 1: 200 valid IDs (succeeds); Chunk 2: 199 valid + 1 missing (-1L) (fails); Chunk 3: row 400 (never
        // runs)
        Set<Long> keys = new LinkedHashSet<>();
        rows.subList(0, 399).forEach(row -> keys.add(row.getId()));
        keys.add(-1L);
        Long thirdChunkId = rows.get(400).getId();
        keys.add(thirdChunkId);
        var keyOnly = Wrapper.ofDelete(UserEntity.class).keyOnly();
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            rowCountFailure(
                    UserMapper.class, "deleteByIdsSplit", 200, 199, () -> mapper.deleteByIdsSplit(keys, keyOnly));
            // Prove chunk 1 executed in the transaction while chunk 3 was never reached (stop on first failure).
            assertNull(mapper.selectById(rows.get(0).getId()));
            assertNotNull(mapper.selectById(thirdChunkId));
            session.rollback();
        }
        try (var session = factory.openSession(true)) {
            assertEquals(
                    401,
                    session.getMapper(UserMapper.class)
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .isNotNull(UserEntity::getId)
                                    .list(2000))
                            .size());
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void conditionalSplitDeletePrevalidatesEntityAndEnforcesGuardAcrossChunks(Backend b) throws Exception {
        b.reset();
        var factory = b.factory();
        var rows = IntStream.range(0, 201)
                .mapToObj(i -> UserEntity.named("cond-" + i))
                .collect(Collectors.toList());
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            mapper.insertListSplit(rows);
            // Mutate row 200 (in chunk 2) to status=2 so status=1 guard fails on chunk 2.
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 2)
                    .eq(UserEntity::getId, rows.get(200).getId())
                    .expectOne());
            session.commit();
        }

        Set<Long> allIds = new LinkedHashSet<>();
        rows.forEach(row -> allIds.add(row.getId()));
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            // Wrong-entity DeleteCondition must fail in prevalidation BEFORE chunk 1 executes.
            DeleteCondition<OrderEntity> wrongEntity =
                    Wrapper.ofDelete(OrderEntity.class).keyOnly();
            var mismatch = failure(
                    IllegalArgumentException.class, () -> deleteSplitWithRawCondition(mapper, allIds, wrongEntity));
            assertTrue(mismatch.getMessage().contains("MS-Q-0008"), mismatch.getMessage());
            assertNotNull(mapper.selectById(rows.get(0).getId()));

            // Conditional split delete passes chunk 1 (200 rows status=1), fails chunk 2 (1 row has status=2).
            var statusOne = Wrapper.ofDelete(UserEntity.class)
                    .eq(UserEntity::getStatus, 1)
                    .build();
            rowCountFailure(
                    UserMapper.class, "deleteByIdsSplit", 1, 0, () -> mapper.deleteByIdsSplit(allIds, statusOne));
            session.rollback();
        }

        try (var session = factory.openSession(true)) {
            assertEquals(
                    201L,
                    session.getMapper(UserMapper.class)
                            .countBy(Wrapper.ofSelect(UserEntity.class)
                                    .isNotNull(UserEntity::getId)
                                    .count()));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void deleteSplitWithRawCondition(UserMapper mapper, Set<Long> ids, DeleteCondition<?> condition) {
        mapper.deleteByIdsSplit(ids, (DeleteCondition) condition);
    }
}
