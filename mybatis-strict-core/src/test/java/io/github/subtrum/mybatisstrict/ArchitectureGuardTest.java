package io.github.subtrum.mybatisstrict;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import io.github.subtrum.mybatisstrict.internal.mybatis.StrictEngine;
import java.lang.reflect.Method;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Enforces module boundaries, cycle-free package DAG, pure interfaces, and encapsulation in {@code mybatis-strict-core}. */
class ArchitectureGuardTest {
    private static final String BASE = "io.github.subtrum.mybatisstrict";
    private static JavaClasses coreClasses;

    @BeforeAll
    static void importCoreClasses() {
        coreClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(BASE);
    }

    @Test
    void allPackagesAreFreeOfCycles() {
        SliceAssignment byExactPackage = new SliceAssignment() {
            @Override
            public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                return SliceIdentifier.of(javaClass.getPackageName());
            }

            @Override
            public String getDescription() {
                return "exact package";
            }
        };
        slices().assignedFrom(byExactPackage).should().beFreeOfCycles().check(coreClasses);
    }

    @Test
    void internalPackagesAreFreeOfCycles() {
        slices().matching(BASE + ".internal.(*)..").should().beFreeOfCycles().check(coreClasses);
    }

    @Test
    void coreHasZeroSpringDependency() {
        noClasses()
                .that()
                .resideInAPackage(BASE + "..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("org.springframework..")
                .check(coreClasses);
    }

    @Test
    void interfacesDeclarePureContractsWithoutDefaultMethods() {
        for (JavaClass javaClass : coreClasses) {
            if (!javaClass.isInterface() || javaClass.isAnnotation()) {
                continue;
            }
            Class<?> reflected = javaClass.reflect();
            for (Method method : reflected.getDeclaredMethods()) {
                assertFalse(method.isDefault(), "Interfaces must not declare default implementations: " + method);
            }
        }
    }

    @Test
    void publicApiDoesNotLeakInternalTypesInSignatures() {
        methods()
                .that()
                .areDeclaredInClassesThat()
                .resideOutsideOfPackage(BASE + ".internal..")
                .and()
                .arePublic()
                .or()
                .areProtected()
                .and()
                .areDeclaredInClassesThat()
                .resideOutsideOfPackage(BASE + ".internal..")
                .should()
                .notHaveRawReturnType(JavaClass.Predicates.resideInAPackage(BASE + ".internal.."))
                .andShould()
                .notHaveRawParameterTypes(DescribedPredicate.describe("reside in internal package", types -> {
                    for (var type : types) {
                        if (type.getPackageName().startsWith(BASE + ".internal")) {
                            return true;
                        }
                    }
                    return false;
                }))
                .check(coreClasses);
    }

    @Test
    void internalMybatisExposesOnlyStrictEngine() {
        classes()
                .that()
                .resideInAPackage(BASE + ".internal.mybatis..")
                .and()
                .areNotAssignableTo(StrictEngine.class)
                .should()
                .notHaveModifier(JavaModifier.PUBLIC)
                .check(coreClasses);
    }

    @Test
    void internalLayeringIsStrictlyUnidirectional() {
        noClasses()
                .that()
                .resideInAnyPackage(BASE + ".internal.error..", BASE + ".exception..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".internal.lambda..",
                        BASE + ".internal.metadata..",
                        BASE + ".internal.dialect..",
                        BASE + ".internal.query..",
                        BASE + ".internal.validation..",
                        BASE + ".internal.sql..",
                        BASE + ".internal.mybatis..",
                        BASE + ".wrapper..",
                        BASE + ".page..",
                        BASE + ".spi..",
                        BASE + ".mapper..")
                .check(coreClasses);

        noClasses()
                .that()
                .resideInAPackage(BASE + ".internal.lambda..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".internal.metadata..",
                        BASE + ".internal.dialect..",
                        BASE + ".internal.query..",
                        BASE + ".internal.validation..",
                        BASE + ".internal.sql..",
                        BASE + ".internal.mybatis..",
                        BASE + ".wrapper..")
                .check(coreClasses);

        noClasses()
                .that()
                .resideInAnyPackage(BASE + ".internal.metadata..", BASE + ".internal.dialect..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".internal.query..",
                        BASE + ".internal.validation..",
                        BASE + ".internal.sql..",
                        BASE + ".internal.mybatis..",
                        BASE + ".wrapper..")
                .check(coreClasses);

        noClasses()
                .that()
                .resideInAPackage(BASE + ".internal.query..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".internal.validation..",
                        BASE + ".internal.sql..",
                        BASE + ".internal.mybatis..",
                        BASE + ".wrapper..")
                .check(coreClasses);

        noClasses()
                .that()
                .resideInAnyPackage(BASE + ".internal.validation..", BASE + ".internal.sql..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(BASE + ".internal.mybatis..", BASE + ".wrapper..")
                .check(coreClasses);

        noClasses()
                .that()
                .resideInAPackage(BASE + ".wrapper..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".internal.mybatis..", BASE + ".internal.validation..", BASE + ".internal.sql..")
                .check(coreClasses);
    }
}
