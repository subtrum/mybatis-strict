package io.github.subtrum.mybatisstrict.tests.transaction;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.transaction.TransactionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class NativeTransactionContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void transactionsAndBatchAreRejectedBeforeWriting(Backend b) throws Exception {
        b.reset();
        var factory = b.factory();
        try (var session = factory.openSession(true)) {
            var mapper = session.getMapper(UserMapper.class);
            var row = UserEntity.named("bad");
            var error = failure(TransactionException.class, () -> mapper.insert(row));
            assertTrue(error.getMessage().contains(UserMapper.class.getName() + ".insert:"));
            assertTrue(error.getMessage().contains("autoCommit"));
            assertNull(row.getId());
            var updateError = failure(
                    TransactionException.class,
                    () -> mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                            .set(UserEntity::getStatus, 2)
                            .eq(UserEntity::getId, 1L)
                            .expectOne()));
            assertTrue(updateError.getMessage().contains("MS-R-0003"), updateError.getMessage());
            assertTrue(
                    updateError.getMessage().contains(UserMapper.class.getName() + ".updateBy"),
                    updateError.getMessage());
            var deleteKeyOnly = Wrapper.ofDelete(UserEntity.class).keyOnly();
            var deleteError = failure(TransactionException.class, () -> mapper.deleteById(1L, deleteKeyOnly));
            assertTrue(deleteError.getMessage().contains("MS-R-0003"), deleteError.getMessage());
            assertTrue(
                    deleteError.getMessage().contains(UserMapper.class.getName() + ".deleteById"),
                    deleteError.getMessage());
            var xmlError = failure(TransactionException.class, () -> mapper.xmlUpdate(1L));
            assertTrue(xmlError.getMessage().contains("MS-R-0003"), xmlError.getMessage());
            assertTrue(
                    xmlError.getMessage().contains(UserMapper.class.getName() + ".xmlUpdate"), xmlError.getMessage());
        }
        try (var session = factory.openSession(ExecutorType.BATCH, false)) {
            var mapper = session.getMapper(UserMapper.class);
            var row = UserEntity.named("batch");
            var batchInsertError = failure(IllegalArgumentException.class, () -> mapper.insert(row));
            assertTrue(batchInsertError.getMessage().contains("MS-R-0004"), batchInsertError.getMessage());
            assertNull(row.getId());
            var batchDeleteError = failure(
                    IllegalArgumentException.class,
                    () -> mapper.deleteById(
                            1L, Wrapper.ofDelete(UserEntity.class).keyOnly()));
            assertTrue(batchDeleteError.getMessage().contains("MS-R-0004"), batchDeleteError.getMessage());
            var batchXmlError = failure(IllegalArgumentException.class, () -> mapper.xmlUpdate(1L));
            assertTrue(batchXmlError.getMessage().contains("MS-R-0004"), batchXmlError.getMessage());
            session.rollback();
        }
    }
}
