package io.github.subtrum.mybatisstrict.tests.insert;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.rowCountFailure;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

public class InsertCountExceptionTest {
    @Test
    void postgresSuppressedInsertsReportOriginalMapperMethodAndJdbcCounts() throws Exception {
        var backend = Backend.postgres();
        backend.reset();
        var factory = backend.factory();
        for (String operation : List.of("insert", "insertListMax200", "insertListSplit")) {
            try (var session = factory.openSession(false)) {
                try (var statement = session.getConnection().createStatement()) {
                    statement.execute(
                            "CREATE FUNCTION pg_temp.strict_skip_insert() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.display_name = 'skip' THEN RETURN NULL; END IF; RETURN NEW; END $$");
                    statement.execute(
                            "CREATE TRIGGER strict_skip_insert BEFORE INSERT ON strict_user FOR EACH ROW EXECUTE FUNCTION pg_temp.strict_skip_insert()");
                }
                var mapper = session.getMapper(UserMapper.class);
                if (operation.equals("insert")) {
                    rowCountFailure(UserMapper.class, operation, 1, 0, () -> mapper.insert(UserEntity.named("skip")));
                } else if (operation.equals("insertListMax200")) {
                    var rows = List.of(UserEntity.named("kept"), UserEntity.named("skip"));
                    rowCountFailure(UserMapper.class, operation, 2, 1, () -> mapper.insertListMax200(rows));
                } else {
                    var rows = IntStream.range(0, 200)
                            .mapToObj(i -> UserEntity.named("kept" + i))
                            .collect(Collectors.toCollection(ArrayList::new));
                    rows.add(UserEntity.named("skip"));
                    rowCountFailure(UserMapper.class, operation, 1, 0, () -> mapper.insertListSplit(rows));
                }
                session.rollback();
            }
            try (var session = factory.openSession(true)) {
                assertTrue(session.getMapper(UserMapper.class)
                        .selectListBy(Wrapper.ofSelect(UserEntity.class)
                                .isNotNull(UserEntity::getId)
                                .list(2000))
                        .isEmpty());
            }
        }
    }
}
