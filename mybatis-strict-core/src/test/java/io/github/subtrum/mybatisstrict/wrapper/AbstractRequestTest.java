package io.github.subtrum.mybatisstrict.wrapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.page.Paging;
import org.junit.jupiter.api.Test;

class AbstractRequestTest {
    @Test
    void valueSemanticsAndToStringHoldAcrossAllSixRequestTypes() {
        var oneA = Wrapper.ofSelect(Sample.class).eq(Sample::getId, 1L).one();
        var oneB = Wrapper.ofSelect(Sample.class).eq(Sample::getId, 1L).one();
        var oneC = Wrapper.ofSelect(Sample.class).eq(Sample::getId, 2L).one();
        assertEquals(oneA, oneB);
        assertEquals(oneA.hashCode(), oneB.hashCode());
        assertNotEquals(oneA, oneC);
        assertTrue(oneA.toString().startsWith("OneSelect[query="));

        var listA = Wrapper.ofSelect(Sample.class).eq(Sample::getStatus, 1).list(10);
        var listB = Wrapper.ofSelect(Sample.class).eq(Sample::getStatus, 1).list(10);
        assertEquals(listA, listB);
        assertNotEquals(oneA, listA);
        assertTrue(listA.toString().startsWith("ListSelect[query="));

        var page = Wrapper.ofSelect(Sample.class).eq(Sample::getStatus, 1).page(Paging.of(1, 20));
        assertTrue(page.toString().startsWith("PageSelect[query="));

        var count = Wrapper.ofSelect(Sample.class).eq(Sample::getStatus, 1).count();
        assertTrue(count.toString().startsWith("CountSelect[query="));

        var exists = Wrapper.ofSelect(Sample.class).eq(Sample::getStatus, 1).exists();
        assertTrue(exists.toString().startsWith("ExistsSelect[query="));

        var updateA = Wrapper.ofUpdate(Sample.class)
                .set(Sample::getStatus, 2)
                .eq(Sample::getId, 1L)
                .expectOne();
        var updateB = Wrapper.ofUpdate(Sample.class)
                .set(Sample::getStatus, 2)
                .eq(Sample::getId, 1L)
                .expectOne();
        assertEquals(updateA, updateB);
        assertEquals(updateA.hashCode(), updateB.hashCode());
        assertTrue(updateA.toString().startsWith("ExpectedUpdate[spec="));

        var deleteCondA =
                Wrapper.ofDelete(Sample.class).eq(Sample::getStatus, 0).build();
        var deleteCondB =
                Wrapper.ofDelete(Sample.class).eq(Sample::getStatus, 0).build();
        var deleteKeyOnly = Wrapper.ofDelete(Sample.class).keyOnly();
        assertEquals(deleteCondA, deleteCondB);
        assertEquals(deleteCondA.hashCode(), deleteCondB.hashCode());
        assertNotEquals(deleteCondA, deleteKeyOnly);
        assertTrue(deleteCondA.toString().startsWith("DeleteCondition[spec="));
        assertTrue(deleteKeyOnly.toString().startsWith("DeleteCondition[spec="));
    }

    @DbTable("sample")
    public static class Sample {
        @DbId
        private Long id;

        @DbInt
        private Integer status;

        public Long getId() {
            return id;
        }

        public Integer getStatus() {
            return status;
        }
    }
}
