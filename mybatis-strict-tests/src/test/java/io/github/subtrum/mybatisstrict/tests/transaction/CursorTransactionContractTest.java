package io.github.subtrum.mybatisstrict.tests.transaction;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.CursorMapper;
import io.github.subtrum.mybatisstrict.tests.support.ReturningCursorMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.TransactionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class CursorTransactionContractTest {
    private SqlSessionFactory factory(Backend backend) {
        var configuration = backend.configuration();
        configuration.setDatabaseId(backend.getName());
        StrictMybatis.register(configuration, CursorMapper.class, UserMapper.class);
        if (backend.getName().equals("postgres")) {
            StrictMybatis.register(configuration, ReturningCursorMapper.class);
        }
        StrictMybatis.validate(configuration);
        return new SqlSessionFactoryBuilder().build(configuration);
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void cursorReadsKeepTheirReturnTypeAndValidateParameters(Backend backend) throws Exception {
        backend.reset();
        var factory = factory(backend);
        try (var session = factory.openSession(false)) {
            var user = UserEntity.named("cursor");
            session.getMapper(UserMapper.class).insert(user);
            var mapper = session.getMapper(CursorMapper.class);
            failure(IllegalArgumentException.class, () -> mapper.selectIds(""));
            failure(IllegalArgumentException.class, () -> mapper.selectIds(null));
            try (var cursor = mapper.selectIds("cursor")) {
                var ids = cursor.iterator();
                assertEquals(user.getId(), ids.next());
                assertFalse(ids.hasNext());
            }
            session.rollback();
        }
        try (var session = factory.openSession(true);
                var cursor = session.getMapper(CursorMapper.class).selectIds("cursor")) {
            assertFalse(cursor.iterator().hasNext());
        }
    }

    @Test
    void postgresReturningCursorRequiresImmediateCallerTransaction() throws Exception {
        var backend = Backend.postgres();
        backend.reset();
        var factory = factory(backend);
        try (var session = factory.openSession(true)) {
            failure(
                    TransactionException.class,
                    () -> session.getMapper(ReturningCursorMapper.class).insertReturning("autocommit"));
        }
        try (var session = factory.openSession(ExecutorType.BATCH, false)) {
            failure(
                    IllegalArgumentException.class,
                    () -> session.getMapper(ReturningCursorMapper.class).insertReturning("batch"));
            session.rollback();
        }
        try (var session = factory.openSession(false)) {
            failure(
                    IllegalArgumentException.class,
                    () -> session.getMapper(ReturningCursorMapper.class).insertReturning(""));
            try (var cursor = session.getMapper(ReturningCursorMapper.class).insertReturning("transaction")) {
                var ids = cursor.iterator();
                Long id = ids.next();
                assertFalse(ids.hasNext());
                assertEquals(
                        "transaction",
                        session.getMapper(UserMapper.class)
                                .selectRequiredById(id)
                                .getUserName());
            }
            session.rollback();
        }
        try (var session = factory.openSession(true)) {
            assertEquals(
                    0,
                    session.getMapper(UserMapper.class)
                            .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .isNotNull(UserEntity::getId)
                                    .list(2000))
                            .size());
        }
    }
}
