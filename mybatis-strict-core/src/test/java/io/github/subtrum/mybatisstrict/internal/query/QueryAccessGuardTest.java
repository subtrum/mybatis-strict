package io.github.subtrum.mybatisstrict.internal.query;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.wrapper.CountSelect;
import io.github.subtrum.mybatisstrict.wrapper.DeleteCondition;
import io.github.subtrum.mybatisstrict.wrapper.OneSelect;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import org.junit.jupiter.api.Test;

class QueryAccessGuardTest {
    @Test
    void rejectsExternalAndDuplicateRegistrations() {
        // Attempting to register an uninitialized wrapper class from outside must fail via caller check
        // and must NOT poison its later static initialization.
        var poison = assertThrows(
                IllegalArgumentException.class, () -> QueryAccess.registerQuery(CountSelect.class, r -> null));
        assertTrue(poison.getMessage().contains("MS-B-0013"), poison.getMessage());
        assertTrue(poison.getMessage().contains("caller:"), poison.getMessage());
        var countReq =
                Wrapper.ofSelect(SampleEntity.class).eq(SampleEntity::getId, 1L).count();
        assertNotNull(QueryAccess.querySpec(countReq));

        // Ensure OneSelect and DeleteCondition class initializers have registered themselves.
        Wrapper.ofSelect(SampleEntity.class).eq(SampleEntity::getId, 1L).one();
        Wrapper.ofDelete(SampleEntity.class).keyOnly();

        assertThrows(IllegalArgumentException.class, () -> QueryAccess.registerQuery(null, r -> null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.registerQuery(FakeRequest.class, r -> null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.registerUpdate(FakeRequest.class, r -> null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.registerDelete(FakeRequest.class, r -> null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.registerQuery(OneSelect.class, r -> null));
        assertThrows(
                IllegalArgumentException.class, () -> QueryAccess.registerDelete(DeleteCondition.class, r -> null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.querySpec(new FakeRequest()));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.updateSpec(new FakeRequest()));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.deleteSpec(null));
        assertThrows(IllegalArgumentException.class, () -> QueryAccess.deleteSpec(new FakeRequest()));
    }

    @Test
    void cachesResolvedRowMappingsAcrossCalls() {
        RowMapping<SampleEntity, SampleRow> first = RowMappingResolver.row(SampleEntity.class, SampleRow.class);
        RowMapping<SampleEntity, SampleRow> second = RowMappingResolver.row(SampleEntity.class, SampleRow.class);
        assertSame(first, second);
        assertThrows(IllegalArgumentException.class, () -> RowMappingResolver.row(null, SampleRow.class));
        assertThrows(IllegalArgumentException.class, () -> RowMappingResolver.row(SampleEntity.class, null));
    }

    @Test
    void rejectsFinalAndInheritedFinalRowFieldsWhileAllowingFinalClassWithMutableField() {
        var direct = assertThrows(
                IllegalArgumentException.class, () -> RowMappingResolver.row(SampleEntity.class, FinalFieldRow.class));
        assertTrue(direct.getMessage().contains("MS-B-0014"), direct.getMessage());
        assertTrue(direct.getMessage().contains("Result field must not be final"), direct.getMessage());

        var inherited = assertThrows(
                IllegalArgumentException.class,
                () -> RowMappingResolver.row(SampleEntity.class, InheritedFinalFieldRow.class));
        assertTrue(inherited.getMessage().contains("MS-B-0014"), inherited.getMessage());
        assertTrue(inherited.getMessage().contains("Result field must not be final"), inherited.getMessage());

        assertNotNull(RowMappingResolver.row(SampleEntity.class, FinalClassMutableFieldRow.class));
    }

    static final class FakeRequest {}

    @DbTable("sample_entity")
    public static class SampleEntity {
        @DbId
        private Long id;

        @DbString(32)
        private String name;

        public Long getId() {
            return id;
        }

        public void setId(Long value) {
            id = value;
        }

        public String getName() {
            return name;
        }

        public void setName(String value) {
            name = value;
        }
    }

    public static class SampleRow {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String value) {
            name = value;
        }
    }

    public static class FinalFieldRow {
        private final String name = "constant";

        public String getName() {
            return name;
        }
    }

    public static class BaseFinalFieldRow {
        private final String name = "inherited-constant";

        public String getName() {
            return name;
        }
    }

    public static class InheritedFinalFieldRow extends BaseFinalFieldRow {}

    public static final class FinalClassMutableFieldRow {
        private String name = "default";

        public String getName() {
            return name;
        }
    }
}
