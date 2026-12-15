package io.github.subtrum.mybatisstrict.tests.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class RequestConstructionContractTest {
    @TempDir
    Path output;

    @Test
    void externalCodeCannotConstructSealedRequestsOrInternalEngine() throws Exception {
        canCompile("Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getId, 1L).one()", true);
        canCompile("Wrapper.ofSelect(UserEntity.class).noWhere().list(20)", true);
        canCompile("Wrapper.ofSelect(UserEntity.class).noWhere().list(20, Sort.asc(UserEntity::getId))", true);
        canCompile("Wrapper.ofSelect(UserEntity.class).noWhere().page(Paging.of(1, 20))", true);
        canCompile("Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).eq(UserEntity::getId, 1L).one()", true);
        canCompile("Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).noWhere().list(20)", true);
        canCompile("Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).noWhere().page(Paging.of(1, 20))", true);
        canCompile(
                "Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).eq(UserEntity::getId, 1L).one()",
                true);
        canCompile("Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).noWhere().list(20)", true);
        canCompile(
                "Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).noWhere().page(Paging.of(1, 20))",
                true);
        canCompile("Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getStatus, 1).page(new Paging(1, 20))", true);
        canCompile("Wrapper.ofSelect(UserEntity.class).noWhere().page(new Paging(1, 20))", true);
        canCompile(
                "Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).eq(UserEntity::getId, 1L).expectOne()",
                true);
        canCompile(
                "Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).setNull(UserEntity::getRemark).eq(UserEntity::getId, 1L).eq(UserEntity::getStatus, 1).expect(2)",
                true);
        canCompile("Wrapper.ofDelete(UserEntity.class).keyOnly()", true);
        canCompile("Wrapper.ofDelete(UserEntity.class).eq(UserEntity::getStatus, 0).build()", true);
        canCompile(
                "Wrapper.ofDelete(UserEntity.class).eq(UserEntity::getStatus, 0).isNull(UserEntity::getRemark).build()",
                true);
        cannotCompile("Wrapper.ofSelect(UserEntity.class).allMax2000()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).list(20)");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).one()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).page(Paging.of(1, 20))");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getStatus, 1).page(1, 20)");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).noWhere().page(1, 20)");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).count()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).exists()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).noWhere().eq(UserEntity::getStatus, 1)");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).noWhere().one()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).noWhere().count()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).noWhere().exists()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getStatus, 1).noWhere()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getStatus, 1).allMax2000()");
        cannotCompile(
                "Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).noWhere().eq(UserEntity::getStatus, 1)");
        cannotCompile("Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).noWhere().one()");
        cannotCompile("Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class).noWhere().count()");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class, UserSummaryRow.class)");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class).eq(UserEntity::getId, 1L)");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class).noWhere()");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).allMax2000()");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).list(20)");
        cannotCompile("Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).noWhere().one()");
        cannotCompile(
                "Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).noWhere().eq(UserEntity::getId, 1L)");
        cannotCompile(
                "Wrapper.ofPartSelect(UserEntity.class).select(UserEntity::getId).eq(UserEntity::getId, 1L).allMax2000()");
        cannotCompile("Wrapper.ofUpdate(UserEntity.class).noWhere()");
        cannotCompile("Wrapper.ofUpdate(UserEntity.class).expectOne()");
        cannotCompile("Wrapper.ofUpdate(UserEntity.class).eq(UserEntity::getId, 1L)");
        cannotCompile("Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).noWhere()");
        cannotCompile("Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).expectOne()");
        cannotCompile(
                "Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).eq(UserEntity::getId, 1L).set(UserEntity::getRemark, \"x\")");
        cannotCompile(
                "Wrapper.ofUpdate(UserEntity.class).set(UserEntity::getStatus, 2).eq(UserEntity::getId, 1L).setNull(UserEntity::getRemark)");
        cannotCompile("Wrapper.ofDelete(UserEntity.class).build()");
        cannotCompile("Wrapper.ofDelete(UserEntity.class).noWhere()");
        cannotCompile("Wrapper.ofDelete(UserEntity.class).keyOnly().eq(UserEntity::getStatus, 0)");
        cannotCompile("Wrapper.ofDelete(UserEntity.class).keyOnly().build()");
        cannotCompile("Wrapper.ofDelete(UserEntity.class).eq(UserEntity::getStatus, 0).keyOnly()");
        cannotCompile("new DeleteBuilder<UserEntity>(UserEntity.class)");
        cannotCompile("new ConditionalDeleteBuilder<UserEntity>(null)");
        cannotCompile("new DeleteCondition<UserEntity>(null)");
        cannotCompile("new NoWhereSelectBuilder<UserEntity, UserEntity>(null, null)");
        cannotCompile("new AssignedUpdateBuilder<UserEntity>(null, null)");
        cannotCompile("new ConditionalUpdateBuilder<UserEntity>(null, null)");
        cannotCompile("new OneSelect<UserEntity, UserEntity>(null)");
        cannotCompile("new ListSelect<UserEntity, UserEntity>(null)");
        cannotCompile("new PageSelect<UserEntity, UserEntity>(null)");
        cannotCompile("new CountSelect<UserEntity>(null)");
        cannotCompile("new ExistsSelect<UserEntity>(null)");
        cannotCompile("new ExpectedUpdate<UserEntity>(null)");
        cannotCompile(
                "new AbstractSelectBuilder<UserEntity, UserEntity, ConditionalSelectBuilder<UserEntity>>(null, null) {}");
        cannotCompile("new io.github.subtrum.mybatisstrict.internal.mybatis.StrictInterceptor(null, null, null)");
    }

    private void cannotCompile(String expression) throws Exception {
        canCompile(expression, false);
    }

    private void canCompile(String expression, boolean expected) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "Run contract tests with a JDK");
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        JavaFileObject source =
                new SimpleJavaFileObject(URI.create("string:///ExternalRequest.java"), JavaFileObject.Kind.SOURCE) {
                    @Override
                    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                        return "import java.util.*; "
                                + "import io.github.subtrum.mybatisstrict.page.*; "
                                + "import io.github.subtrum.mybatisstrict.wrapper.*; "
                                + "import io.github.subtrum.mybatisstrict.tests.support.UserEntity; "
                                + "import io.github.subtrum.mybatisstrict.tests.support.UserSummaryRow; "
                                + "class ExternalRequest { Object request = "
                                + expression
                                + "; }";
                    }
                };
        try (var files = compiler.getStandardFileManager(diagnostics, null, null)) {
            assertEquals(
                    expected,
                    compiler.getTask(
                                    null,
                                    files,
                                    diagnostics,
                                    List.of(
                                            "--release",
                                            "17",
                                            "-proc:none",
                                            "-classpath",
                                            System.getProperty("java.class.path"),
                                            "-d",
                                            output.toString()),
                                    null,
                                    List.of(source))
                            .call(),
                    expression);
        }
    }
}
