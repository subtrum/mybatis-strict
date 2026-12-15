package io.github.subtrum.mybatisstrict.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class SnowflakeIdGeneratorTest {
    private static final long BASE_TIME = Instant.parse("2026-06-01T00:00:00Z").toEpochMilli();

    @Test
    void toleratesSmallClockRollbackUpToFiveMillis() {
        long[] times = {BASE_TIME + 100, BASE_TIME + 97, BASE_TIME + 99, BASE_TIME + 100};
        AtomicInteger index = new AtomicInteger();
        var generator = new SnowflakeIdGenerator(3, () -> times[Math.min(index.getAndIncrement(), times.length - 1)]);

        long first = generator.nextId();
        long second = generator.nextId();
        assertTrue(second > first);
    }

    @Test
    void rejectsLargeClockRollbackAndOutOfRangeTimestamp() {
        AtomicLong clock = new AtomicLong(BASE_TIME + 100);
        var generator = new SnowflakeIdGenerator(3, clock::get);
        assertTrue(generator.nextId() > 0);

        clock.set(BASE_TIME + 90);
        assertThrows(IllegalStateException.class, generator::nextId);

        var beforeEpoch = new SnowflakeIdGenerator(
                1, () -> Instant.parse("2025-12-31T23:59:59Z").toEpochMilli());
        assertThrows(IllegalStateException.class, beforeEpoch::nextId);
    }

    @Test
    void acceptsSixteenBitNodeIdsAndRejectsOutOfRange() {
        assertEquals(0, new SnowflakeIdGenerator(0).getNodeId());
        assertEquals(
                SnowflakeIdGenerator.MAX_NODE_ID,
                new SnowflakeIdGenerator(SnowflakeIdGenerator.MAX_NODE_ID).getNodeId());
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(-1));
        assertThrows(
                IllegalArgumentException.class, () -> new SnowflakeIdGenerator(SnowflakeIdGenerator.MAX_NODE_ID + 1));
    }

    @Test
    void rollsOverSequenceOverflowToNextMillisecond() {
        AtomicLong clock = new AtomicLong(BASE_TIME);
        AtomicInteger calls = new AtomicInteger();
        var generator = new SnowflakeIdGenerator(5, () -> {
            if (calls.incrementAndGet() > 64) {
                return clock.get() + 1;
            }
            return clock.get();
        });

        long previous = -1;
        for (int i = 0; i < 70; i++) {
            long id = generator.nextId();
            assertEquals(5L, (id >>> 6) & SnowflakeIdGenerator.MAX_NODE_ID);
            assertTrue(id > previous);
            previous = id;
        }
    }

    @Test
    void failsFastWhenWallClockStallsDuringRollbackOrOverflow() {
        AtomicLong rollbackClock = new AtomicLong(BASE_TIME + 100);
        var rollbackGenerator = new SnowflakeIdGenerator(4, rollbackClock::get);
        assertTrue(rollbackGenerator.nextId() > 0);
        rollbackClock.set(BASE_TIME + 98);
        assertThrows(IllegalStateException.class, rollbackGenerator::nextId);

        var overflowGenerator = new SnowflakeIdGenerator(4, () -> BASE_TIME + 200);
        assertThrows(IllegalStateException.class, () -> {
            for (int i = 0; i < 100; i++) {
                overflowGenerator.nextId();
            }
        });
    }

    @Test
    void doesNotRepeatIssuedIdsAfterSequenceOverflowWaitTimeout() throws Exception {
        AtomicLong clock = new AtomicLong(BASE_TIME + 300);
        var generator = new SnowflakeIdGenerator(6, clock::get);
        Set<Long> issued = new HashSet<>();
        long lastIssued = -1L;
        IllegalStateException firstOverflow = null;
        for (int i = 0; i < 70; i++) {
            try {
                long id = generator.nextId();
                assertTrue(issued.add(id), "Duplicate ID before overflow: " + id);
                assertTrue(id > lastIssued);
                lastIssued = id;
            } catch (IllegalStateException e) {
                firstOverflow = e;
                break;
            }
        }
        assertTrue(firstOverflow != null && firstOverflow.getMessage().contains("MS-R-0008"));

        // Retrying on the same instance (including from another thread) while the clock has not
        // advanced must keep failing rather than resetting sequence to 0 and re-issuing old IDs.
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                var sameThread = assertThrows(IllegalStateException.class, generator::nextId);
                assertTrue(sameThread.getMessage().contains("MS-R-0008"), sameThread.getMessage());
                Future<?> otherThread = pool.submit(() -> {
                    var err = assertThrows(IllegalStateException.class, generator::nextId);
                    assertTrue(err.getMessage().contains("MS-R-0008"), err.getMessage());
                });
                otherThread.get();
            }
        } finally {
            pool.shutdownNow();
        }

        // Once the clock advances, recovery must emit strictly greater, never-before-issued IDs.
        clock.incrementAndGet();
        for (int i = 0; i < 20; i++) {
            long id = generator.nextId();
            assertTrue(issued.add(id), "Duplicate ID after timeout recovery: " + id);
            assertTrue(id > lastIssued);
            lastIssued = id;
        }
    }

    @Test
    void doesNotRepeatIssuedIdsAfterInterruptionRollbackOrOutOfRange() {
        // 1. Interruption while waiting for next millisecond on sequence exhaustion
        AtomicLong interruptClock = new AtomicLong(BASE_TIME + 400);
        var interruptGenerator = new SnowflakeIdGenerator(8, interruptClock::get);
        Set<Long> interruptIssued = exhaustMillisecondUntilLastSequence(interruptGenerator);
        long interruptLast = maxOf(interruptIssued);
        Thread.currentThread().interrupt();
        try {
            var interrupted = assertThrows(IllegalStateException.class, interruptGenerator::nextId);
            assertTrue(interrupted.getMessage().contains("MS-R-0008"), interrupted.getMessage());
        } finally {
            Thread.interrupted();
        }
        var stillExhausted = assertThrows(IllegalStateException.class, interruptGenerator::nextId);
        assertTrue(stillExhausted.getMessage().contains("MS-R-0008"), stillExhausted.getMessage());
        interruptClock.incrementAndGet();
        long recoveredAfterInterrupt = interruptGenerator.nextId();
        assertTrue(interruptIssued.add(recoveredAfterInterrupt));
        assertTrue(recoveredAfterInterrupt > interruptLast);

        // 2. Clock rollback strictly inside waitNextMillis (1st read hits same ms and sequence
        // wrap, 2nd read inside waitNextMillis sees backward clock jump).
        AtomicLong rollbackWaitClock = new AtomicLong(BASE_TIME + 500);
        AtomicInteger rollbackCountdown = new AtomicInteger(0);
        var rollbackWaitGenerator = new SnowflakeIdGenerator(9, () -> {
            int remaining = rollbackCountdown.get();
            if (remaining > 0) {
                if (rollbackCountdown.decrementAndGet() == 0) {
                    return BASE_TIME + 480;
                }
            }
            return rollbackWaitClock.get();
        });
        Set<Long> rollbackIssued = exhaustMillisecondUntilLastSequence(rollbackWaitGenerator);
        long rollbackLast = maxOf(rollbackIssued);
        // 1st read in nextId() returns BASE_TIME + 500 -> enters waitNextMillis; 2nd read rolls back.
        rollbackCountdown.set(2);
        var waitRollback = assertThrows(IllegalStateException.class, rollbackWaitGenerator::nextId);
        assertTrue(waitRollback.getMessage().contains("[MS-R-0008] Clock moved backwards"), waitRollback.getMessage());
        assertEquals(0, rollbackCountdown.get());
        var retrySameMs = assertThrows(IllegalStateException.class, rollbackWaitGenerator::nextId);
        assertTrue(retrySameMs.getMessage().contains("MS-R-0008"), retrySameMs.getMessage());
        rollbackWaitClock.incrementAndGet();
        long recoveredAfterRollback = rollbackWaitGenerator.nextId();
        assertTrue(rollbackIssued.add(recoveredAfterRollback));
        assertTrue(recoveredAfterRollback > rollbackLast);

        // 3. Timestamp out-of-range after valid ID must not corrupt committed state
        AtomicLong rangeClock = new AtomicLong(BASE_TIME + 600);
        var rangeGenerator = new SnowflakeIdGenerator(10, rangeClock::get);
        long beforeRangeFailure = rangeGenerator.nextId();
        rangeClock.set(Instant.parse("2026-01-01T00:00:00Z").toEpochMilli() + (1L << 41));
        var rangeError = assertThrows(IllegalStateException.class, rangeGenerator::nextId);
        assertTrue(rangeError.getMessage().contains("MS-R-0008"), rangeError.getMessage());
        rangeClock.set(BASE_TIME + 600);
        long afterRangeFailure = rangeGenerator.nextId();
        assertTrue(afterRangeFailure > beforeRangeFailure);
    }

    private static Set<Long> exhaustMillisecondUntilLastSequence(SnowflakeIdGenerator generator) {
        Set<Long> issued = new HashSet<>();
        for (int i = 0; i < 64; i++) {
            long id = generator.nextId();
            assertTrue(issued.add(id), "Duplicate ID while exhausting millisecond: " + id);
            if ((id & 0x3FL) == 63L) {
                return issued;
            }
        }
        throw new AssertionError("Failed to reach sequence 63 within 64 calls");
    }

    private static long maxOf(Set<Long> values) {
        long max = Long.MIN_VALUE;
        for (long value : values) {
            if (value > max) {
                max = value;
            }
        }
        return max;
    }

    @Test
    void generatesStrictlyUniqueIdsUnderConcurrency() throws Exception {
        var generator = new SnowflakeIdGenerator(7);
        int threads = 8;
        int perThread = 2_000;
        Set<Long> seen = ConcurrentHashMap.newKeySet(threads * perThread);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < perThread; i++) {
                        long id = generator.nextId();
                        assertTrue(id > 0);
                        assertTrue(seen.add(id), "Duplicate Snowflake ID generated: " + id);
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(threads * perThread, seen.size());
    }
}
