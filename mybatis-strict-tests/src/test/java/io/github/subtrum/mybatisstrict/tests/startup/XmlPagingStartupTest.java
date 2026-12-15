package io.github.subtrum.mybatisstrict.tests.startup;

import static io.github.subtrum.mybatisstrict.tests.support.Assertions.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.StrictMybatis;
import io.github.subtrum.mybatisstrict.exception.StrictPersistenceException;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.tests.support.Backend;
import io.github.subtrum.mybatisstrict.tests.support.UserEntity;
import io.github.subtrum.mybatisstrict.tests.support.UserMapper;
import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow;
import java.util.List;
import java.util.stream.Stream;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Startup and runtime contract tests for XML automatic paging bindings, discriminators, and inherited namespaces. */
public class XmlPagingStartupTest {
    static Stream<Backend> databases() {
        return Backend.databases();
    }

    @ParameterizedTest
    @MethodSource("databases")
    void automaticPagingRequiresPreparedStatements(Backend b) {
        for (String type : List.of("STATEMENT", "CALLABLE")) {
            var config = b.configuration();
            StartupValidationTest.xml(
                    config,
                    XmlReport.class,
                    "<select id='find' statementType='"
                            + type
                            + "' resultType='"
                            + UserSummaryRow.class.getName()
                            + "'>SELECT 1</select>");
            StrictMybatis.register(config, XmlReport.class);
            var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(config));
            assertTrue(error.getMessage().contains("statementType=PREPARED"), error.getMessage());
            assertTrue(error.getMessage().contains(XmlReport.class.getName() + ".find"), error.getMessage());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void automaticPagingValidatesEveryDiscriminatorBranch(Backend b) {
        String summary = UserSummaryRow.class.getName();
        String maps = "<resultMap id='root' type='"
                + summary
                + "'>"
                + "<discriminator javaType='int' column='kind'><case value='1' resultMap='intermediate'/></discriminator>"
                + "</resultMap><resultMap id='intermediate' type='"
                + summary
                + "'>"
                + "<discriminator javaType='int' column='variant'><case value='2' resultMap='leaf'/></discriminator>"
                + "</resultMap><select id='find' resultMap='root'>"
                + "SELECT 1 AS kind, 2 AS variant, 'branch' AS user_name, 3 AS status</select>";
        var invalid = b.configuration();
        StartupValidationTest.xml(
                invalid, XmlReport.class, "<resultMap id='leaf' type='" + UserEntity.class.getName() + "'/>" + maps);
        StrictMybatis.register(invalid, XmlReport.class);
        var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(invalid));
        assertTrue(error.getMessage().contains("incompatible with Page<" + summary), error.getMessage());
        assertTrue(error.getMessage().contains(XmlReport.class.getName() + ".leaf"), error.getMessage());

        var missing = b.configuration();
        StartupValidationTest.xml(missing, XmlReport.class, maps);
        StrictMybatis.register(missing, XmlReport.class);
        var missingBranch = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(missing));
        assertTrue(missingBranch.getMessage().contains("Unknown discriminator resultMap"), missingBranch.getMessage());

        var valid = b.configuration();
        StartupValidationTest.xml(
                valid,
                XmlReport.class,
                "<resultMap id='leaf' type='"
                        + summary
                        + "'>"
                        + "<result property='userName' column='user_name'/><result property='status' column='status'/>"
                        + "</resultMap>"
                        + maps);
        StrictMybatis.register(valid, XmlReport.class);
        StrictMybatis.validate(valid);
        try (var session = new SqlSessionFactoryBuilder().build(valid).openSession()) {
            var page = session.getMapper(XmlReport.class).find(new Paging(1, 1));
            assertEquals(1L, page.getTotal());
            assertEquals(List.of(new UserSummaryRow("branch", 3)), page.getRecords());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void pageResultTypesMustAgreeWithXml(Backend b) {
        for (String body : List.of(
                "<select id='find' resultType='long'>SELECT 1</select>",
                "<resultMap id='wrong' type='io.github.subtrum.mybatisstrict.tests.support.UserEntity'/>"
                        + "<select id='find' resultMap='wrong'>SELECT 1</select>")) {
            var config = b.configuration();
            StartupValidationTest.xml(config, XmlReport.class, body);
            StrictMybatis.register(config, XmlReport.class);
            var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(config));
            assertTrue(
                    error.getMessage().contains("incompatible with Page<" + UserSummaryRow.class.getName()),
                    error.getMessage());
            assertTrue(error.getMessage().contains(XmlReport.class.getName() + ".find"), error.getMessage());
        }

        var config = b.configuration();
        String castType = "BIGINT";
        if (b.getName().equals("mysql")) {
            castType = "SIGNED";
        }
        StartupValidationTest.xml(
                config,
                NumberReport.class,
                "<select id='find' resultType='_long'>SELECT CAST(1 AS " + castType + ")</select>");
        StrictMybatis.register(config, NumberReport.class);
        StrictMybatis.validate(config);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession()) {
            assertEquals(
                    1L,
                    session.getMapper(NumberReport.class)
                            .find(new Paging(1, 1))
                            .getRecords()
                            .get(0)
                            .longValue());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void pageMethodsCannotBindToMutatingStatements(Backend b) {
        for (String statement : List.of(
                "<update id='find'>UPDATE strict_user SET status=1</update>",
                "<select id='find' affectData='true' resultType='io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow'>SELECT 1</select>")) {
            var configuration = b.configuration();
            StartupValidationTest.xml(configuration, XmlReport.class, statement);
            StrictMybatis.register(configuration, XmlReport.class);
            var error = assertThrows(IllegalArgumentException.class, () -> StrictMybatis.validate(configuration));
            assertTrue(error.getMessage().contains("MS-B-0012"), error.getMessage());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void inheritedGenericXmlPageUsesResolvedResultType(Backend b) throws Exception {
        b.reset();
        var configuration = b.configuration();
        StartupValidationTest.xml(
                configuration,
                ChildReport.class,
                "<select id='find' resultType='io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow'>SELECT display_name AS user_name,status FROM strict_user ORDER BY id DESC</select>");
        StrictMybatis.register(configuration, ChildReport.class, UserMapper.class);
        StrictMybatis.validate(configuration);
        try (var session = new SqlSessionFactoryBuilder().build(configuration).openSession(false)) {
            session.getMapper(UserMapper.class).insert(UserEntity.named("inherited"));
            var page = session.getMapper(ChildReport.class).find(new Paging(1, 1));
            assertEquals(1, page.getTotal());
            assertEquals("inherited", page.getRecords().get(0).getUserName());
            session.rollback();
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void inheritedXmlNamespaceIsResolvedLikeNativeMybatis(Backend b) throws Exception {
        b.reset();
        var configuration = b.configuration();
        StartupValidationTest.xml(
                configuration,
                ConcreteParentReport.class,
                "<select id='find' resultType='io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow'>SELECT display_name AS user_name,status FROM strict_user</select>");
        StrictMybatis.register(configuration, ConcreteChildReport.class);
        StrictMybatis.validate(configuration);
        try (var session = new SqlSessionFactoryBuilder().build(configuration).openSession()) {
            assertEquals(
                    0,
                    session.getMapper(ConcreteChildReport.class)
                            .find(new Paging(1, 20))
                            .getTotal());
        }
    }

    @ParameterizedTest
    @MethodSource("databases")
    void scalarXmlPageRejectsNullRowsWithMapperContext(Backend b) throws Exception {
        b.reset();
        var config = b.configuration();
        StartupValidationTest.xml(
                config,
                StringReport.class,
                "<select id='find' resultType='string'>SELECT remark FROM strict_user</select>");
        StrictMybatis.register(config, StringReport.class, UserMapper.class);
        StrictMybatis.validate(config);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession(false)) {
            session.getMapper(UserMapper.class).insert(UserEntity.named("null-remark"));
            var error = failure(
                    StrictPersistenceException.class,
                    () -> session.getMapper(StringReport.class).find(new Paging(1, 10)));
            assertEquals("MS-R-0009", error.getErrorCode());
            assertTrue(error.getMessage().contains("StringReport.find"), error.getMessage());
            assertTrue(error.getMessage().contains("null record at index 0"), error.getMessage());
            session.rollback();
        }
    }

    public interface XmlReport {
        Page<UserSummaryRow> find(@Param("_page") Paging page);
    }

    public interface NumberReport {
        Page<Number> find(@Param("_page") Paging page);
    }

    public interface StringReport {
        Page<String> find(@Param("_page") Paging page);
    }

    public interface ParentReport<T> {
        Page<T> find(@Param("_page") Paging page);
    }

    public interface ChildReport extends ParentReport<UserSummaryRow> {}

    public interface ConcreteParentReport {
        Page<UserSummaryRow> find(@Param("_page") Paging page);
    }

    public interface ConcreteChildReport extends ConcreteParentReport {}
}
