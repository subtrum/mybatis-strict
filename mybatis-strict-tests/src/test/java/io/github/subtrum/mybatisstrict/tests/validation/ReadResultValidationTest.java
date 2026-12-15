package io.github.subtrum.mybatisstrict.tests.validation;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.exception.StrictPersistenceException;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Set;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ReadResultValidationTest {
    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void validatesOnlyThePropertiesReturnedByGeneratedQueries(Backend backend) throws Exception {
        var factory = factory(backend);
        try (var session = factory.openSession(false)) {
            try (var sql = session.getConnection().createStatement()) {
                sql.executeUpdate("INSERT INTO strict_user (id, display_name, status, remark) VALUES "
                        + "(1, 'invalid-secret-value', 3, NULL), (2, 'VALID', 3, 'memo')");
            }
            var mapper = session.getMapper(CheckedMapper.class);
            var bad = failure(PersistenceException.class, () -> mapper.selectById(1L));
            assertTrue(bad.getMessage().contains("CheckedMapper.selectById"));
            assertTrue(bad.getMessage().contains("@Pattern"));
            assertTrue(bad.getMessage().contains("CheckedUser.name"));
            assertFalse(bad.getMessage().contains("invalid-secret-value"));
            assertEquals("VALID", mapper.selectRequiredById(2L).getName());
            assertNull(mapper.selectById(99L));

            failure(PersistenceException.class, () -> mapper.selectByIdsMax200(Set.of(1L, 2L)));
            failure(PersistenceException.class, () -> mapper.selectByIdsSplit(Set.of(1L, 2L)));
            var invalidUserPage = Wrapper.ofSelect(CheckedUser.class)
                    .eq(CheckedUser::getId, 1L)
                    .page(Paging.of(1, 10));
            failure(PersistenceException.class, () -> mapper.selectPageBy(invalidUserPage));
            failure(
                    PersistenceException.class,
                    () -> mapper.selectListBy(Wrapper.ofSelect(CheckedUser.class)
                            .isNotNull(CheckedUser::getId)
                            .list(2000)));
            var oneOfMany = Wrapper.ofSelect(CheckedUser.class)
                    .ge(CheckedUser::getId, 1L)
                    .one();
            var outerTooMany = assertThrows(PersistenceException.class, () -> mapper.selectOneBy(oneOfMany));
            assertEquals(PersistenceException.class, outerTooMany.getClass());
            var tooMany = findCause(outerTooMany, TooManyResultsException.class);
            assertTrue(tooMany.getMessage().contains("[MS-R-0005]"), tooMany.getMessage());
            assertTrue(
                    tooMany.getMessage().contains(CheckedMapper.class.getName() + ".selectOneBy"),
                    tooMany.getMessage());

            var outerReqTooMany = assertThrows(PersistenceException.class, () -> mapper.selectRequiredOneBy(oneOfMany));
            assertEquals(PersistenceException.class, outerReqTooMany.getClass());
            var reqTooMany = findCause(outerReqTooMany, TooManyResultsException.class);
            assertTrue(reqTooMany.getMessage().contains("[MS-R-0005]"), reqTooMany.getMessage());
            assertTrue(
                    reqTooMany.getMessage().contains(CheckedMapper.class.getName() + ".selectRequiredOneBy"),
                    reqTooMany.getMessage());

            var part = mapper.selectRequiredOneBy(Wrapper.ofPartSelect(CheckedUser.class)
                    .select(CheckedUser::getStatus)
                    .eq(CheckedUser::getId, 1L)
                    .one());
            assertEquals(3, part.get(CheckedUser::getStatus));
            var remarkQuery = Wrapper.ofPartSelect(CheckedUser.class)
                    .select(CheckedUser::getRemark)
                    .eq(CheckedUser::getId, 1L)
                    .one();
            var missingRemark = failure(PersistenceException.class, () -> mapper.selectOneBy(remarkQuery));
            assertTrue(missingRemark.getMessage().contains("@NotNull"));
            var nameField = Wrapper.ofPartSelect(CheckedUser.class)
                    .select(CheckedUser::getName)
                    .eq(CheckedUser::getId, 1L)
                    .one();
            failure(PersistenceException.class, () -> mapper.selectOneBy(nameField));
            var invalidNameView = Wrapper.ofSelect(CheckedUser.class, NameView.class)
                    .eq(CheckedUser::getId, 1L)
                    .one();
            failure(PersistenceException.class, () -> mapper.selectOneBy(invalidNameView));
            var validNameView = Wrapper.ofSelect(CheckedUser.class, NameView.class)
                    .eq(CheckedUser::getId, 2L)
                    .one();
            assertEquals("VALID", mapper.selectRequiredOneBy(validNameView).name);
            assertEquals(
                    2L,
                    mapper.countBy(Wrapper.ofSelect(CheckedUser.class)
                            .ge(CheckedUser::getId, 1L)
                            .count()));
            session.rollback(true);
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void rejectsInvalidSizesBlankValuesAndNumericBounds(Backend backend) throws Exception {
        var factory = factory(backend);
        try (var session = factory.openSession(false)) {
            try (var sql = session.getConnection().createStatement()) {
                sql.executeUpdate("INSERT INTO strict_user (id, display_name, status, remark) VALUES "
                        + "(1, 'VALID', 0, 'memo'), (2, 'VALID', 11, 'memo'), "
                        + "(3, ' ', 3, 'memo'), (4, 'AB', 3, 'memo'), "
                        + "(5, 'VALID', 3, NULL), (6, 'VALID', 3, '')");
            }
            var mapper = session.getMapper(CheckedMapper.class);
            var expectedByRowId = java.util.Map.of(
                    1L, "Min",
                    2L, "Max",
                    3L, "NotBlank",
                    4L, "Size",
                    5L, "NotNull",
                    6L, "NotEmpty");
            for (var entry : expectedByRowId.entrySet()) {
                long id = entry.getKey();
                String rule = entry.getValue();
                var outer = assertThrows(PersistenceException.class, () -> mapper.selectById(id));
                assertEquals(PersistenceException.class, outer.getClass());
                var error = findCause(outer, StrictPersistenceException.class);
                assertEquals("MS-R-0006", error.getErrorCode());
                assertTrue(error.getMessage().contains("violates @" + rule + " on "), error.getMessage());
            }
            session.rollback(true);
        }
    }

    @ParameterizedTest
    @MethodSource("io.github.subtrum.mybatisstrict.tests.support.Backend#databases")
    void rejectsUnsupportedJakartaConstraintAtStartupAndValidatesNumericConstraints(Backend backend) throws Exception {
        backend.reset();
        var unsupportedConfig = backend.configuration();
        var startupError = failure(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(unsupportedConfig, UnsupportedConstraintMapper.class));
        assertTrue(startupError.getMessage().contains("@Email"), startupError.getMessage());

        var badTargetConfig = backend.configuration();
        var badTargetError = failure(
                IllegalArgumentException.class,
                () -> StrictMybatis.register(badTargetConfig, BadTargetTypeMapper.class));
        assertTrue(badTargetError.getMessage().contains("@Positive"), badTargetError.getMessage());

        var numericConfig = backend.configuration();
        StrictMybatis.register(numericConfig, NumericCheckedMapper.class);
        StrictMybatis.validate(numericConfig);
        var numericFactory = new SqlSessionFactoryBuilder().build(numericConfig);
        try (var session = numericFactory.openSession(false)) {
            try (var sql = session.getConnection().createStatement()) {
                sql.executeUpdate("INSERT INTO strict_user (id, display_name, status, remark) VALUES "
                        + "(1, 'A', 0, '1.25'), (2, 'B', 1000, '1.25'), (3, 'C', 5, '1.25'), "
                        + "(4, 'D', 5, '-0.50'), (5, 'E', 5, '1.0000'), (6, 'F', 5, '0.25'), "
                        + "(7, 'G', 5, '1E-3')");
            }
            var mapper = session.getMapper(NumericCheckedMapper.class);
            var nonPositive = failure(PersistenceException.class, () -> mapper.selectById(1L));
            assertTrue(nonPositive.getMessage().contains("@Positive"), nonPositive.getMessage());
            var tooManyDigits = failure(PersistenceException.class, () -> mapper.selectById(2L));
            assertTrue(tooManyDigits.getMessage().contains("@DecimalMax"), tooManyDigits.getMessage());
            var validRow = mapper.selectRequiredById(3L);
            assertEquals(5, validRow.getStatus());
            assertEquals("1.25", validRow.getRemark());
            var negativeStringDecimal = failure(PersistenceException.class, () -> mapper.selectById(4L));
            assertTrue(negativeStringDecimal.getMessage().contains("@DecimalMin"), negativeStringDecimal.getMessage());
            var trailingZeros = failure(PersistenceException.class, () -> mapper.selectById(5L));
            assertTrue(trailingZeros.getMessage().contains("@Digits"), trailingZeros.getMessage());
            assertEquals("0.25", mapper.selectRequiredById(6L).getRemark());
            var scientificFraction = failure(PersistenceException.class, () -> mapper.selectById(7L));
            assertTrue(scientificFraction.getMessage().contains("@Digits"), scientificFraction.getMessage());
            session.rollback(true);
        }
    }

    private static SqlSessionFactory factory(Backend backend) throws Exception {
        backend.reset();
        var configuration = backend.configuration();
        StrictMybatis.register(configuration, CheckedMapper.class);
        StrictMybatis.validate(configuration);
        return new SqlSessionFactoryBuilder().build(configuration);
    }

    public interface CheckedMapper extends IdMapper<CheckedUser> {}

    @DbTable("strict_user")
    public static class CheckedUser {
        @DbId(IdStrategy.AUTO)
        private Long id;

        @DbString(value = 64, column = "display_name")
        @NotBlank
        @Size(min = 3)
        @Pattern(regexp = "[A-Z]+")
        private String name;

        @DbInt(nullable = true, dbDefault = true)
        @Min(1)
        @Max(10)
        private Integer status;

        @DbString(value = 200, nullable = true)
        @NotNull
        @NotEmpty
        private String remark;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getRemark() {
            return remark;
        }

        public Integer getStatus() {
            return status;
        }
    }

    public static class NameView {
        private String name;

        public String getName() {
            return name;
        }
    }

    public interface UnsupportedConstraintMapper extends IdMapper<UnsupportedConstraintUser> {}

    @DbTable("strict_user")
    public static class UnsupportedConstraintUser {
        @DbId(IdStrategy.AUTO)
        private Long id;

        @DbString(value = 64, column = "display_name")
        @Email
        private String name;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    public interface BadTargetTypeMapper extends IdMapper<BadTargetTypeUser> {}

    @DbTable("strict_user")
    public static class BadTargetTypeUser {
        @DbId(IdStrategy.AUTO)
        private Long id;

        @DbString(value = 64, column = "display_name")
        @Positive
        private String name;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    public interface NumericCheckedMapper extends IdMapper<NumericCheckedUser> {}

    @DbTable("strict_user")
    public static class NumericCheckedUser {
        @DbId(IdStrategy.AUTO)
        private Long id;

        @DbString(value = 64, column = "display_name")
        private String name;

        @DbInt(nullable = true, dbDefault = true)
        @Positive
        @DecimalMin("1")
        @DecimalMax("999")
        @Digits(integer = 3, fraction = 0)
        private Integer status;

        @DbString(value = 200, nullable = true)
        @DecimalMin("0")
        @DecimalMax("100")
        @Digits(integer = 3, fraction = 2)
        private String remark;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public Integer getStatus() {
            return status;
        }

        public String getRemark() {
            return remark;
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
