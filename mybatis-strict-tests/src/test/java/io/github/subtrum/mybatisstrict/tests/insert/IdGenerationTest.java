package io.github.subtrum.mybatisstrict.tests.insert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.spi.SnowflakeIdGenerator;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

public class IdGenerationTest {
    @Test
    void concurrentGenerationAndExplicitNodes() throws Exception {
        var generator = new SnowflakeIdGenerator(42);
        Set<Long> ids = ConcurrentHashMap.newKeySet();
        var executor = Executors.newFixedThreadPool(8);
        try {
            var tasks = new ArrayList<Future<?>>();
            for (int t = 0; t < 8; t++) {
                tasks.add(executor.submit(() -> {
                    for (int i = 0; i < 2000; i++) {
                        assertTrue(ids.add(generator.nextId()));
                    }
                }));
            }
            for (var task : tasks) {
                task.get();
            }
        } finally {
            executor.shutdownNow();
        }
        assertEquals(16000, ids.size());
        assertTrue(ids.stream().allMatch(id -> id > 0));
        var other = new SnowflakeIdGenerator(43);
        for (int i = 0; i < 2000; i++) {
            assertTrue(ids.add(other.nextId()));
        }
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(65536));
    }
}
