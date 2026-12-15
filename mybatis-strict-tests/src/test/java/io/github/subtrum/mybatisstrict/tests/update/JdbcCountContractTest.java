package io.github.subtrum.mybatisstrict.tests.update;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.rowCountFailure;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class JdbcCountContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void unchangedUpdatesUseReturnedJdbcCount(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var row = UserEntity.named("unchanged");
            mapper.insert(row);
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 1)
                    .eq(UserEntity::getId, row.getId())
                    .expectOne());
            assertEquals(1, mapper.selectRequiredById(row.getId()).getStatus());
            session.rollback();
        }
    }

    @Test
    void mysqlUseAffectedRowsReportsZeroOnUnchangedUpdate() throws Exception {
        var mysql = Backend.mysql();
        mysql.reset();
        var affected = mysql.withQueryParam("useAffectedRows=true");
        try (var session = affected.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var row = UserEntity.named("unchanged");
            mapper.insert(row);
            var update = Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 1)
                    .eq(UserEntity::getId, row.getId())
                    .expectOne();
            rowCountFailure(UserMapper.class, "updateBy", 1, 0, () -> mapper.updateBy(update));
            session.rollback();
        }
    }
}
