package io.github.subtrum.mybatisstrict.internal.mybatis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.binding.MapperMethod.ParamMap;
import org.junit.jupiter.api.Test;

class KeyArgumentsTest {
    @Test
    void parsesAndRoundTripsAllFourPositionalParameterShapes() {
        EntityMetadata plain = EntityMetadata.forProperties(PlainEntity.class);
        EntityMetadata partitioned = EntityMetadata.forProperties(PartitionedEntity.class);

        // 1. Standard select (single & batch)
        KeyArguments plainSingleSelect = KeyArguments.from(FrameworkOperation.SELECT_BY_ID, plain, 10L);
        assertNull(plainSingleSelect.partitionKey());
        assertEquals(List.of(10L), plainSingleSelect.ids());
        assertNull(plainSingleSelect.deleteCondition());

        Set<Long> ids = new LinkedHashSet<>(List.of(1L, 2L));
        KeyArguments plainBatchSelect = KeyArguments.from(FrameworkOperation.SELECT_BY_IDS_SPLIT, plain, ids);
        assertNull(plainBatchSelect.partitionKey());
        assertEquals(List.of(1L, 2L), plainBatchSelect.ids());
        assertNull(plainBatchSelect.deleteCondition());
        Object plainSelectParam =
                plainBatchSelect.toBatchParameter(FrameworkOperation.SELECT_BY_IDS_SPLIT, plain, List.of(1L));
        assertEquals(Set.of(1L), plainSelectParam);

        // 2. Standard delete (single & batch)
        var plainCond = Wrapper.ofDelete(PlainEntity.class).keyOnly();
        ParamMap<Object> plainDeleteMap = new ParamMap<>();
        plainDeleteMap.put(MybatisConstants.PARAM_FIRST, ids);
        plainDeleteMap.put(MybatisConstants.PARAM_SECOND, plainCond);
        KeyArguments plainBatchDelete =
                KeyArguments.from(FrameworkOperation.DELETE_BY_IDS_SPLIT, plain, plainDeleteMap);
        assertNull(plainBatchDelete.partitionKey());
        assertEquals(List.of(1L, 2L), plainBatchDelete.ids());
        assertSame(plainCond, plainBatchDelete.deleteCondition());
        Object plainDeleteBatchParam =
                plainBatchDelete.toBatchParameter(FrameworkOperation.DELETE_BY_IDS_SPLIT, plain, List.of(2L));
        ParamMap<?> plainDeleteOut = assertInstanceOf(ParamMap.class, plainDeleteBatchParam);
        assertEquals(Set.of(2L), plainDeleteOut.get(MybatisConstants.PARAM_FIRST));
        assertSame(plainCond, plainDeleteOut.get(MybatisConstants.PARAM_SECOND));

        // 3. Partitioned select (single & batch)
        ParamMap<Object> partSelectMap = new ParamMap<>();
        partSelectMap.put(MybatisConstants.PARAM_FIRST, "t1");
        partSelectMap.put(MybatisConstants.PARAM_SECOND, ids);
        KeyArguments partBatchSelect =
                KeyArguments.from(FrameworkOperation.SELECT_BY_IDS_SPLIT, partitioned, partSelectMap);
        assertEquals("t1", partBatchSelect.partitionKey());
        assertEquals(List.of(1L, 2L), partBatchSelect.ids());
        assertNull(partBatchSelect.deleteCondition());
        Object partSelectBatchParam =
                partBatchSelect.toBatchParameter(FrameworkOperation.SELECT_BY_IDS_SPLIT, partitioned, List.of(1L));
        ParamMap<?> partSelectOut = assertInstanceOf(ParamMap.class, partSelectBatchParam);
        assertEquals("t1", partSelectOut.get(MybatisConstants.PARAM_FIRST));
        assertEquals(Set.of(1L), partSelectOut.get(MybatisConstants.PARAM_SECOND));

        // 4. Partitioned delete (single & batch)
        var partCond = Wrapper.ofDelete(PartitionedEntity.class).keyOnly();
        ParamMap<Object> partDeleteMap = new ParamMap<>();
        partDeleteMap.put(MybatisConstants.PARAM_FIRST, "t1");
        partDeleteMap.put(MybatisConstants.PARAM_SECOND, ids);
        partDeleteMap.put(MybatisConstants.PARAM_THIRD, partCond);
        KeyArguments partBatchDelete =
                KeyArguments.from(FrameworkOperation.DELETE_BY_IDS_SPLIT, partitioned, partDeleteMap);
        assertEquals("t1", partBatchDelete.partitionKey());
        assertEquals(List.of(1L, 2L), partBatchDelete.ids());
        assertSame(partCond, partBatchDelete.deleteCondition());
        Object partDeleteBatchParam =
                partBatchDelete.toBatchParameter(FrameworkOperation.DELETE_BY_IDS_SPLIT, partitioned, List.of(2L));
        ParamMap<?> partDeleteOut = assertInstanceOf(ParamMap.class, partDeleteBatchParam);
        assertEquals("t1", partDeleteOut.get(MybatisConstants.PARAM_FIRST));
        assertEquals(Set.of(2L), partDeleteOut.get(MybatisConstants.PARAM_SECOND));
        assertSame(partCond, partDeleteOut.get(MybatisConstants.PARAM_THIRD));
    }

    @Test
    void rejectsUnexpectedParameterContainerShapes() {
        EntityMetadata plain = EntityMetadata.forProperties(PlainEntity.class);
        EntityMetadata partitioned = EntityMetadata.forProperties(PartitionedEntity.class);

        var nonSet = assertThrows(
                IllegalArgumentException.class,
                () -> KeyArguments.from(FrameworkOperation.SELECT_BY_IDS_MAX_200, plain, List.of(1L)));
        assertTrue(nonSet.getMessage().contains("MS-Q-0008"), nonSet.getMessage());

        var nonMap = assertThrows(
                IllegalStateException.class, () -> KeyArguments.from(FrameworkOperation.SELECT_BY_ID, partitioned, 1L));
        assertTrue(nonMap.getMessage().contains("MS-R-0009"), nonMap.getMessage());
    }

    @DbTable("plain_key_args")
    public static class PlainEntity {
        @DbId
        private Long id;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }
    }

    @DbTable("part_key_args")
    public static class PartitionedEntity {
        @DbId
        private Long id;

        @DbPartitionKey
        @DbString(16)
        private String tenantId;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public String getTenantId() {
            return tenantId;
        }

        public void setTenantId(String value) {
            tenantId = value;
        }
    }
}
