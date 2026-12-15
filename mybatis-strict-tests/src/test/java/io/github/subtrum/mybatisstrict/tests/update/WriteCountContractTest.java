package io.github.subtrum.mybatisstrict.tests.update;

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
import java.util.Set;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class WriteCountContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void exactWriteCountsAndRollback(Backend b) throws Exception {
        b.reset();
        SqlSessionFactory factory = b.factory();
        Long id;
        try (var session = factory.openSession(false)) {
            var row = UserEntity.named("one");
            session.getMapper(UserMapper.class).insert(row);
            id = row.getId();
            session.commit();
        }
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 2)
                    .eq(UserEntity::getId, id)
                    .expectOne());
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .setNull(UserEntity::getRemark)
                    .eq(UserEntity::getId, id)
                    .expect(1));
            rowCountFailure(
                    UserMapper.class,
                    "updateBy",
                    2,
                    1,
                    () -> mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                            .set(UserEntity::getStatus, 3)
                            .eq(UserEntity::getId, id)
                            .expect(2)));
            session.rollback();
        }
        var keyOnly = Wrapper.ofDelete(UserEntity.class).keyOnly();
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            assertEquals(1, mapper.selectRequiredById(id).getStatus());
            rowCountFailure(
                    UserMapper.class,
                    "deleteByIdsMax200",
                    2,
                    1,
                    () -> mapper.deleteByIdsMax200(Set.of(id, -1L), keyOnly));
            session.rollback();
        }
        try (var session = factory.openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            assertNotNull(mapper.selectById(id));

            // TOCTOU protection: row exists with status=1, so deleting with status=2 guard fails with actual=0.
            var statusTwoOnly = Wrapper.ofDelete(UserEntity.class)
                    .eq(UserEntity::getStatus, 2)
                    .build();
            rowCountFailure(UserMapper.class, "deleteById", 1, 0, () -> mapper.deleteById(id, statusTwoOnly));
            assertNotNull(mapper.selectById(id));

            // Cross-entity DeleteCondition is rejected with MS-Q-0008.
            DeleteCondition<OrderEntity> wrongEntity =
                    Wrapper.ofDelete(OrderEntity.class).keyOnly();
            var mismatch =
                    failure(IllegalArgumentException.class, () -> deleteWithRawCondition(mapper, id, wrongEntity));
            assertTrue(mismatch.getMessage().contains("MS-Q-0008"), mismatch.getMessage());

            // Matching conditional guard succeeds and the same DeleteCondition instance can be reused safely.
            var statusOneOnly = Wrapper.ofDelete(UserEntity.class)
                    .eq(UserEntity::getStatus, 1)
                    .eq(UserEntity::getUserName, "one")
                    .build();
            mapper.deleteById(id, statusOneOnly);
            assertNull(mapper.selectById(id));
            rowCountFailure(UserMapper.class, "deleteById", 1, 0, () -> mapper.deleteById(id, statusOneOnly));
            session.rollback();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void deleteWithRawCondition(UserMapper mapper, Long id, DeleteCondition<?> condition) {
        mapper.deleteById(id, (DeleteCondition) condition);
    }
}
