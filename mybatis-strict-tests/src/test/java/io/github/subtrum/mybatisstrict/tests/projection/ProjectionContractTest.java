package io.github.subtrum.mybatisstrict.tests.projection;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.exception.UnexpectedRowCountException;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.NullSummaryRow;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserRow;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class ProjectionContractTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void insertDefaultKeysAndPartialResults(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var a = UserEntity.named("test_%!");
            var c = UserEntity.named("second");
            c.setStatus(2);
            mapper.insertListMax200(List.of(a, c));
            assertNotNull(a.getId());
            assertNotNull(c.getId());
            assertNotEquals(a.getId(), c.getId());
            assertNull(a.getStatus());
            assertEquals(1, mapper.selectRequiredById(a.getId()).getStatus());
            assertEquals("test_%!", mapper.selectRequiredById(a.getId()).getUserName());
            assertNull(mapper.selectById(-1L));
            var missingId = failure(RecordNotFoundException.class, () -> mapper.selectRequiredById(-1L));
            assertEquals("MS-R-0001", missingId.getErrorCode());
            var escapedPrefix = Wrapper.ofSelect(UserEntity.class)
                    .likePrefix(UserEntity::getUserName, "test_%!")
                    .list(20);
            assertEquals(1, mapper.selectListBy(escapedPrefix).size());
            var startsWithName = Wrapper.ofSelect(UserEntity.class)
                    .likePrefix(UserEntity::getUserName, "test_")
                    .list(20);
            assertEquals(1, mapper.selectListBy(startsWithName).size());
            var part = mapper.selectRequiredOneBy(Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getUserName, UserEntity::getRemark)
                    .eq(UserEntity::getId, a.getId())
                    .one());
            assertEquals("test_%!", part.get(UserEntity::getUserName));
            assertEquals("test_%!", part.getRequired(UserEntity::getUserName));
            assertNull(part.get(UserEntity::getRemark));
            var requiredNull =
                    assertThrows(IllegalArgumentException.class, () -> part.getRequired(UserEntity::getRemark));
            assertTrue(requiredNull.getMessage().contains("MS-Q-0007"), requiredNull.getMessage());
            assertThrows(IllegalArgumentException.class, () -> part.get(UserEntity::getId));
            var requiredUnselected =
                    assertThrows(IllegalArgumentException.class, () -> part.getRequired(UserEntity::getId));
            assertTrue(requiredUnselected.getMessage().contains("MS-Q-0007"), requiredUnselected.getMessage());
            var nullPart = mapper.selectRequiredOneBy(Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getRemark)
                    .eq(UserEntity::getId, a.getId())
                    .one());
            assertNotNull(nullPart);
            assertNull(nullPart.get(UserEntity::getRemark));
            UserSummaryRow summary = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
                    .eq(UserEntity::getId, a.getId())
                    .one());
            assertEquals(new UserSummaryRow("test_%!", 1), summary);
            UserRow bean = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, UserRow.class)
                    .eq(UserEntity::getId, c.getId())
                    .one());
            assertEquals("second", bean.getUserName());
            assertEquals(2, bean.getStatus());
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .setNull(UserEntity::getStatus)
                    .eq(UserEntity::getId, c.getId())
                    .expectOne());
            UserRow nullBean = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, UserRow.class)
                    .eq(UserEntity::getId, c.getId())
                    .one());
            assertNull(nullBean.getStatus());
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 2)
                    .eq(UserEntity::getId, c.getId())
                    .expectOne());

            NullSummaryRow empty = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, NullSummaryRow.class)
                    .eq(UserEntity::getId, a.getId())
                    .one());
            assertNotNull(empty);
            assertNull(empty.getRemark());
            assertTrue(mapper.existsBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getId, a.getId())
                    .exists()));
            assertFalse(mapper.existsBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getId, -1L)
                    .exists()));
            assertEquals(
                    2L,
                    mapper.countBy(Wrapper.ofSelect(UserEntity.class)
                            .ge(UserEntity::getId, 0L)
                            .count()));
            assertEquals(1, mapper.selectByIdsMax200(Set.of(a.getId(), -1L)).size());
            assertTrue(mapper.selectByIdsMax200(Set.of(-1L)).isEmpty());
            session.rollback();
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void oneReturnsZeroOrOneAndReadsOnlyTwoRowsWhenMoreMatch(Backend b) throws Exception {
        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var first = UserEntity.named("first");
            mapper.insertListMax200(List.of(first, UserEntity.named("second"), UserEntity.named("third")));

            assertNull(mapper.selectOneBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getId, -1L)
                    .one()));
            var missing = failure(
                    RecordNotFoundException.class,
                    () -> mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class)
                            .eq(UserEntity::getId, -1L)
                            .one()));
            assertEquals("MS-R-0001", missing.getErrorCode());
            var row = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class)
                    .eq(UserEntity::getId, first.getId())
                    .one());
            assertEquals("first", row.getUserName());

            assertEquals(
                    3,
                    mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .ge(UserEntity::getId, 0L)
                                    .list(20))
                            .size());
            assertEquals(
                    2,
                    mapper.selectListBy(Wrapper.ofSelect(UserEntity.class)
                                    .ge(UserEntity::getId, 0L)
                                    .list(2))
                            .size());
            var one =
                    Wrapper.ofSelect(UserEntity.class).ge(UserEntity::getId, 0L).one();
            var outerOne = assertThrows(PersistenceException.class, () -> mapper.selectOneBy(one));
            assertEquals(PersistenceException.class, outerOne.getClass());
            var error = findCause(outerOne, TooManyResultsException.class);
            assertTrue(error.getMessage().contains("[MS-R-0005]"), error.getMessage());
            assertTrue(error.getMessage().contains(UserMapper.class.getName() + ".selectOneBy"), error.getMessage());
            assertTrue(error.getMessage().endsWith("found: 2"), error.getMessage());

            var outerReqOne = assertThrows(PersistenceException.class, () -> mapper.selectRequiredOneBy(one));
            assertEquals(PersistenceException.class, outerReqOne.getClass());
            var reqError = findCause(outerReqOne, TooManyResultsException.class);
            assertTrue(reqError.getMessage().contains("[MS-R-0005]"), reqError.getMessage());
            assertTrue(
                    reqError.getMessage().contains(UserMapper.class.getName() + ".selectRequiredOneBy"),
                    reqError.getMessage());
            assertTrue(reqError.getMessage().endsWith("found: 2"), reqError.getMessage());

            var oneRow = Wrapper.ofSelect(UserEntity.class, UserRow.class)
                    .ge(UserEntity::getId, 0L)
                    .one();
            var outerRow = assertThrows(PersistenceException.class, () -> mapper.selectOneBy(oneRow));
            assertEquals(PersistenceException.class, outerRow.getClass());
            var rowError = findCause(outerRow, TooManyResultsException.class);
            assertTrue(rowError.getMessage().contains("[MS-R-0005]"), rowError.getMessage());
            assertTrue(
                    rowError.getMessage().contains(UserMapper.class.getName() + ".selectOneBy"), rowError.getMessage());
            assertTrue(rowError.getMessage().endsWith("found: 2"), rowError.getMessage());

            var oneRemark = Wrapper.ofPartSelect(UserEntity.class)
                    .select(UserEntity::getRemark)
                    .ge(UserEntity::getId, 0L)
                    .one();
            var outerPart = assertThrows(PersistenceException.class, () -> mapper.selectRequiredOneBy(oneRemark));
            assertEquals(PersistenceException.class, outerPart.getClass());
            var projectionError = findCause(outerPart, TooManyResultsException.class);
            assertTrue(projectionError.getMessage().contains("[MS-R-0005]"), projectionError.getMessage());
            assertTrue(
                    projectionError.getMessage().contains(UserMapper.class.getName() + ".selectRequiredOneBy"),
                    projectionError.getMessage());
            assertTrue(projectionError.getMessage().endsWith("found: 2"), projectionError.getMessage());

            // Verify consumer-visible exact outer/cause wrapping in native MyBatis.
            var outerNotFound = assertThrows(PersistenceException.class, () -> mapper.selectRequiredById(-1L));
            assertEquals(PersistenceException.class, outerNotFound.getClass());
            var notFoundCause = findCause(outerNotFound, RecordNotFoundException.class);
            assertEquals("MS-R-0001", notFoundCause.getErrorCode());
            assertTrue(
                    notFoundCause.getMessage().contains(UserMapper.class.getName() + ".selectRequiredById"),
                    notFoundCause.getMessage());

            var badUpdate = Wrapper.ofUpdate(UserEntity.class)
                    .set(UserEntity::getStatus, 9)
                    .eq(UserEntity::getId, -1L)
                    .expectOne();
            var outerRowCount = assertThrows(PersistenceException.class, () -> mapper.updateBy(badUpdate));
            assertEquals(PersistenceException.class, outerRowCount.getClass());
            var rowCountCause = findCause(outerRowCount, UnexpectedRowCountException.class);
            assertEquals("MS-R-0002", rowCountCause.getErrorCode());
            assertEquals(1, rowCountCause.getExpectedRows());
            assertEquals(0, rowCountCause.getActualRows());
            assertTrue(
                    rowCountCause.getMessage().contains(UserMapper.class.getName() + ".updateBy"),
                    rowCountCause.getMessage());
            session.rollback();
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void dtoProjectionValidatesWriteTypesAndPreservesSqlNull(Backend b) throws Exception {
        var wrongSetter = assertThrows(
                IllegalArgumentException.class, () -> Wrapper.ofSelect(UserEntity.class, WrongSetter.class));
        assertTrue(wrongSetter.getMessage().contains("Result setter type mismatch"), wrongSetter.getMessage());

        for (Class<?> dto : List.of(PrimitiveField.class, PrimitiveSetter.class)) {
            var primitive = assertThrows(IllegalArgumentException.class, () -> Wrapper.ofSelect(UserEntity.class, dto));
            assertTrue(primitive.getMessage().contains("cannot be projected to a primitive"), primitive.getMessage());
        }

        for (Class<?> dto : List.of(FinalFieldRow.class, InheritedFinalFieldRow.class)) {
            var finalErr = assertThrows(IllegalArgumentException.class, () -> Wrapper.ofSelect(UserEntity.class, dto));
            assertTrue(finalErr.getMessage().contains("MS-B-0014"), finalErr.getMessage());
            assertTrue(finalErr.getMessage().contains("Result field must not be final"), finalErr.getMessage());
        }

        b.reset();
        try (var session = b.factory().openSession(false)) {
            var mapper = session.getMapper(UserMapper.class);
            var row = UserEntity.named("projection");
            mapper.insert(row);
            var fieldFallback =
                    mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, FinalClassFieldFallbackRow.class)
                            .eq(UserEntity::getId, row.getId())
                            .one());
            assertEquals("projection", fieldFallback.getUserName());
            var value = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, BoxedStatus.class)
                    .eq(UserEntity::getId, row.getId())
                    .one());
            assertEquals(1, value.getStatus());
            mapper.updateBy(Wrapper.ofUpdate(UserEntity.class)
                    .setNull(UserEntity::getStatus)
                    .eq(UserEntity::getId, row.getId())
                    .expectOne());
            var nullValue = mapper.selectRequiredOneBy(Wrapper.ofSelect(UserEntity.class, BoxedStatus.class)
                    .eq(UserEntity::getId, row.getId())
                    .one());
            assertNotNull(nullValue);
            assertNull(nullValue.getStatus());
            session.rollback();
        }
    }

    public static class WrongSetter {
        private Integer status;

        public void setStatus(String status) {}
    }

    public static class PrimitiveField {
        private int status = -1;
    }

    public static class PrimitiveSetter {
        private Integer status;

        public void setStatus(int status) {
            this.status = status;
        }
    }

    public static class BoxedStatus {
        private Integer status = -1;

        public Integer getStatus() {
            return status;
        }

        public void setStatus(Integer status) {
            this.status = status;
        }
    }

    public static class FinalFieldRow {
        private final String userName = "constructor-default";

        public String getUserName() {
            return userName;
        }
    }

    public static class BaseFinalFieldRow {
        private final String userName = "inherited-default";

        public String getUserName() {
            return userName;
        }
    }

    public static class InheritedFinalFieldRow extends BaseFinalFieldRow {}

    public static final class FinalClassFieldFallbackRow {
        private String userName = "constructor-default";

        public String getUserName() {
            return userName;
        }
    }

    private static <T extends Throwable> T findCause(Throwable thrown, Class<T> type) {
        for (Throwable current = thrown; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
        }
        throw new AssertionError("Expected cause " + type.getName(), thrown);
    }
}
