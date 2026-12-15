package io.github.subtrum.mybatisstrict.page;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PageTest {
    @Test
    void rejectsNullRecordsAndNullElementsWithIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Page<>(null, 0, 1, 20));
        List<String> withNull = Arrays.asList("a", null);
        assertThrows(IllegalArgumentException.class, () -> new Page<>(withNull, 2, 1, 20));
    }

    @Test
    void computesTotalPagesAndHasNextAcrossBoundaries() {
        var empty = Page.<String>empty(1, 20);
        assertTrue(empty.isEmpty());
        assertEquals(0L, empty.getTotalPages());
        assertFalse(empty.hasNext());
        assertEquals(empty, Page.<String>empty(new Paging(1, 20)));
        assertThrows(IllegalArgumentException.class, () -> Page.empty(null));

        var exactSingle = new Page<>(List.of("a"), 20, 1, 20);
        assertFalse(exactSingle.isEmpty());
        assertEquals(1L, exactSingle.getTotalPages());
        assertFalse(exactSingle.hasNext());

        var firstOfTwo = new Page<>(List.of("a"), 21, 1, 20);
        assertEquals(2L, firstOfTwo.getTotalPages());
        assertTrue(firstOfTwo.hasNext());

        var secondOfTwo = new Page<>(List.of("a"), 21, 2, 20);
        assertEquals(2L, secondOfTwo.getTotalPages());
        assertFalse(secondOfTwo.hasNext());
    }

    @Test
    void mapsRecordsWhilePreservingPaginationMetadata() {
        var page = new Page<>(List.of(1, 2, 3), 25, 2, 10);
        Page<String> mapped = page.map(value -> "item-" + value);
        assertEquals(List.of("item-1", "item-2", "item-3"), mapped.getRecords());
        assertEquals(25L, mapped.getTotal());
        assertEquals(2, mapped.getPageNo());
        assertEquals(10, mapped.getPageSize());

        assertThrows(IllegalArgumentException.class, () -> page.map(null));
        assertThrows(IllegalArgumentException.class, () -> page.map(value -> null));
    }
}
