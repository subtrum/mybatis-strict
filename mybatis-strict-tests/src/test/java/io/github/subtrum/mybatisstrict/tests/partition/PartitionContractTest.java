package io.github.subtrum.mybatisstrict.tests.partition;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static io.github.subtrum.mybatisstrict.tests.support.Assertions.rowCountFailure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.OrderEntity;
import io.github.subtrum.mybatisstrict.tests.support.OrderMapper;
import io.github.subtrum.mybatisstrict.tests.support.SnowMapper;
import io.github.subtrum.mybatisstrict.tests.support.SnowUserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.wrapper.DeleteCondition;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class PartitionContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void partitionSplitOperationsRunThroughTheExecutor(Backend backend) throws Exception {
        backend.reset();
        try (var session = backend.factory().openSession(false)) {
            var mapper = session.getMapper(OrderMapper.class);
            List<OrderEntity> rows = new ArrayList<>();
            for (int i = 0; i < 201; i++) {
                OrderEntity row = new OrderEntity();
                row.setBucket("b0");
                row.setNote("split-" + i);
                rows.add(row);
            }
            mapper.insertListSplit(rows);
            Set<Long> ids = new LinkedHashSet<>();
            for (OrderEntity row : rows) {
                assertNotNull(row.getId());
                ids.add(row.getId());
            }
            assertEquals(201, mapper.selectByIdsSplit("b0", ids).size());
            assertTrue(mapper.selectByIdsSplit("b1", ids).isEmpty());
            var splitNullCond = failure(IllegalArgumentException.class, () -> mapper.deleteByIdsSplit("b0", ids, null));
            assertTrue(splitNullCond.getMessage().contains("MS-Q-0008"), splitNullCond.getMessage());
            var orderPrefixGuard = Wrapper.ofDelete(OrderEntity.class)
                    .likePrefix(OrderEntity::getNote, "split-")
                    .build();
            mapper.deleteByIdsSplit("b0", ids, orderPrefixGuard);
            assertTrue(mapper.selectByIdsSplit("b0", ids).isEmpty());
            session.rollback();
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void snowflakeAndRealPartitionedTables(Backend b) throws Exception {
        b.reset();
        var factory = b.factory();
        try (var session = factory.openSession(false)) {
            var snow = session.getMapper(SnowMapper.class);
            var user = SnowUserEntity.named("snow");
            snow.insert(user);
            assertTrue(user.getId() > 0);
            assertEquals("snow", snow.selectRequiredById(user.getId()).getUserName());
            var mapper = session.getMapper(OrderMapper.class);
            OrderEntity row = new OrderEntity();
            row.setBucket("b0");
            row.setNote("first");
            mapper.insert(row);
            assertNotNull(mapper.selectById("b0", row.getId()));
            assertNull(mapper.selectById("b1", row.getId()));
            var notFound = failure(RecordNotFoundException.class, () -> mapper.selectRequiredById("b1", row.getId()));
            assertEquals("MS-R-0001", notFound.getErrorCode());
            failure(IllegalArgumentException.class, () -> mapper.selectById(null, row.getId()));
            failure(IllegalArgumentException.class, () -> mapper.selectById("b0", null));
            mapper.updateBy(Wrapper.ofUpdate(OrderEntity.class)
                    .set(OrderEntity::getNote, "changed")
                    .eq(OrderEntity::getId, row.getId())
                    .eq(OrderEntity::getBucket, "b0")
                    .expectOne());
            assertEquals("changed", mapper.selectRequiredById("b0", row.getId()).getNote());
            var page = mapper.selectPageBy(Wrapper.ofSelect(OrderEntity.class)
                    .in(OrderEntity::getBucket, List.of("b0", "b1"))
                    .page(Paging.of(1, 20)));
            assertEquals(1, page.getTotal());
            OrderEntity missing = new OrderEntity();
            failure(IllegalArgumentException.class, () -> mapper.insert(missing));
            assertNull(missing.getId());

            // Partitioned conditional delete: null/wrong-entity rejected with MS-Q-0008; mismatched guard -> MS-R-0002.
            var nullCond = failure(IllegalArgumentException.class, () -> mapper.deleteById("b0", row.getId(), null));
            assertTrue(nullCond.getMessage().contains("MS-Q-0008"), nullCond.getMessage());
            DeleteCondition<UserEntity> wrongEntity =
                    Wrapper.ofDelete(UserEntity.class).keyOnly();
            var wrongEntityErr = failure(
                    IllegalArgumentException.class,
                    () -> deletePartitionWithRawCondition(mapper, "b0", row.getId(), wrongEntity));
            assertTrue(wrongEntityErr.getMessage().contains("MS-Q-0008"), wrongEntityErr.getMessage());
            var staleGuard = Wrapper.ofDelete(OrderEntity.class)
                    .eq(OrderEntity::getNote, "first")
                    .build();
            rowCountFailure(
                    OrderMapper.class, "deleteById", 1, 0, () -> mapper.deleteById("b0", row.getId(), staleGuard));
            assertNotNull(mapper.selectById("b0", row.getId()));

            var changedGuard = Wrapper.ofDelete(OrderEntity.class)
                    .eq(OrderEntity::getNote, "changed")
                    .build();
            mapper.deleteByIdsMax200("b0", Set.of(row.getId()), changedGuard);
            assertTrue(mapper.selectByIdsMax200("b0", Set.of(row.getId())).isEmpty());
            var orderKeyOnly = Wrapper.ofDelete(OrderEntity.class).keyOnly();
            rowCountFailure(
                    OrderMapper.class, "deleteById", 1, 0, () -> mapper.deleteById("b0", row.getId(), orderKeyOnly));
            session.rollback();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void deletePartitionWithRawCondition(
            OrderMapper mapper, String bucket, Long id, DeleteCondition<?> condition) {
        mapper.deleteById(bucket, id, (DeleteCondition) condition);
    }
}
