package io.github.subtrum.mybatisstrict.tests.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.mapper.EntityMapper;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.spi.IdGenerator;
import io.github.subtrum.mybatisstrict.spi.TransactionGuard;
import io.github.subtrum.mybatisstrict.wrapper.Getter;
import io.github.subtrum.mybatisstrict.wrapper.OneSelect;
import io.github.subtrum.mybatisstrict.wrapper.Part;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.junit.jupiter.api.Test;

public class InterfaceContractTest {
    @Test
    void sdkInterfacesDeclareContractsWithoutImplementations() {
        for (Class<?> contract : List.of(
                EntityMapper.class,
                IdMapper.class,
                PartitionMapper.class,
                Dialect.class,
                Getter.class,
                Part.class,
                IdGenerator.class,
                TransactionGuard.class)) {
            for (Method method : contract.getDeclaredMethods()) {
                assertFalse(method.isDefault(), method.toString());
                assertTrue(Modifier.isAbstract(method.getModifiers()), method.toString());
            }
        }
    }

    @Test
    void generatedMappersExposeValueContractsWithoutMyBatisAliases() throws NoSuchMethodException {
        for (Class<?> mapper : List.of(EntityMapper.class, IdMapper.class, PartitionMapper.class)) {
            for (Method method : mapper.getDeclaredMethods()) {
                for (var parameter : method.getParameters()) {
                    assertFalse(parameter.isAnnotationPresent(Param.class), method.toString());
                }
            }
        }
        Method oneFind = EntityMapper.class.getMethod("selectOneBy", OneSelect.class);
        assertEquals(Object.class, oneFind.getReturnType());
        assertTrue(oneFind.isAnnotationPresent(Nullable.class));
        assertTrue(oneFind.getParameters()[0].isAnnotationPresent(NotNull.class));

        Method oneRequired = EntityMapper.class.getMethod("selectRequiredOneBy", OneSelect.class);
        assertEquals(Object.class, oneRequired.getReturnType());
        assertTrue(oneRequired.isAnnotationPresent(NotNull.class));
        assertTrue(oneRequired.getParameters()[0].isAnnotationPresent(NotNull.class));

        Method idFind = IdMapper.class.getMethod("selectById", Long.class);
        assertEquals(Object.class, idFind.getReturnType());
        assertTrue(idFind.isAnnotationPresent(Nullable.class));
        assertTrue(idFind.getParameters()[0].isAnnotationPresent(NotNull.class));

        Method idRequired = IdMapper.class.getMethod("selectRequiredById", Long.class);
        assertEquals(Object.class, idRequired.getReturnType());
        assertTrue(idRequired.isAnnotationPresent(NotNull.class));
        assertTrue(idRequired.getParameters()[0].isAnnotationPresent(NotNull.class));

        Method partitionFind = PartitionMapper.class.getMethod("selectById", Object.class, Long.class);
        assertEquals(Object.class, partitionFind.getReturnType());
        assertTrue(partitionFind.isAnnotationPresent(Nullable.class));
        assertTrue(partitionFind.getParameters()[0].isAnnotationPresent(NotNull.class));
        assertTrue(partitionFind.getParameters()[1].isAnnotationPresent(NotNull.class));

        Method partitionRequired = PartitionMapper.class.getMethod("selectRequiredById", Object.class, Long.class);
        assertEquals(Object.class, partitionRequired.getReturnType());
        assertTrue(partitionRequired.isAnnotationPresent(NotNull.class));
        assertTrue(partitionRequired.getParameters()[0].isAnnotationPresent(NotNull.class));
        assertTrue(partitionRequired.getParameters()[1].isAnnotationPresent(NotNull.class));

        Method partRequired = Part.class.getMethod("getRequired", Getter.class);
        assertEquals(Object.class, partRequired.getReturnType());
        assertTrue(partRequired.isAnnotationPresent(NotNull.class));
        assertTrue(partRequired.getParameters()[0].isAnnotationPresent(NotNull.class));
    }
}
