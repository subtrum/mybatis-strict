package io.github.subtrum.mybatisstrict.spi;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongSupplier;

/**
 * Snowflake ID generator using a 41-bit millisecond timestamp, 16-bit node ID, and 6-bit sequence
 * layout (epoch {@code 2026-01-01T00:00:00Z}, ~69.7-year lifespan, tolerates clock rollbacks up to
 * 5 ms). Automatic node IDs are randomly sampled from {@code 0..65535} without cross-node
 * coordination; declare a custom {@link IdGenerator} bean for strict multi-instance uniqueness.
 */
public final class SnowflakeIdGenerator implements IdGenerator {
    /** Maximum supported 16-bit node identifier ({@value}). */
    public static final int MAX_NODE_ID = 65535;

    private static final int NODE_COUNT = MAX_NODE_ID + 1;
    private static final int SEQUENCE_BITS = 6;
    private static final long SEQUENCE_MASK = (1L << SEQUENCE_BITS) - 1L;
    private static final int RANDOM_SEQUENCE_BOUND = 16;
    private static final long MAX_BACKWARD_MS = 5L;
    private static final long MAX_WAIT_NANOS = 15_000_000L;
    private static final long EPOCH = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();
    private final int nodeId;
    private final LongSupplier clock;
    private long lastTime = -1;
    private long sequence;

    /** Creates a generator with a randomly sampled node ID in {@code 0..MAX_NODE_ID}. */
    public SnowflakeIdGenerator() {
        this(automaticNode(), System::currentTimeMillis);
    }

    /**
     * Creates a generator bound to an explicit node identifier.
     *
     * @param nodeId node identifier in {@code 0..MAX_NODE_ID}
     */
    public SnowflakeIdGenerator(int nodeId) {
        this(nodeId, System::currentTimeMillis);
    }

    SnowflakeIdGenerator(int nodeId, LongSupplier clock) {
        if (nodeId < 0 || nodeId > MAX_NODE_ID) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("nodeId must be 0.." + MAX_NODE_ID);
        }
        if (clock == null) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("clock must not be null");
        }
        this.nodeId = nodeId;
        this.clock = clock;
    }

    private static int automaticNode() {
        return new SecureRandom().nextInt(NODE_COUNT);
    }

    /**
     * Returns the 16-bit node identifier configured for this generator.
     *
     * @return node identifier in {@code 0..MAX_NODE_ID}
     */
    public int getNodeId() {
        return nodeId;
    }

    @Override
    public synchronized long nextId() {
        long now = clock.getAsLong();
        if (now < lastTime) {
            long backward = lastTime - now;
            if (backward > MAX_BACKWARD_MS) {
                throw StrictErrorCode.MS_R_0008.illegalState(
                        "Clock moved backwards by " + backward + "ms; ID generation stopped");
            }
            now = waitUntilAtLeast(lastTime);
        }
        long candidateSequence;
        if (now == lastTime) {
            candidateSequence = (sequence + 1) & SEQUENCE_MASK;
            if (candidateSequence == 0) {
                now = waitNextMillis(lastTime);
                candidateSequence = ThreadLocalRandom.current().nextInt(RANDOM_SEQUENCE_BOUND);
            }
        } else {
            candidateSequence = ThreadLocalRandom.current().nextInt(RANDOM_SEQUENCE_BOUND);
        }
        long elapsed = now - EPOCH;
        if (elapsed < 0 || elapsed >= (1L << 41)) {
            throw StrictErrorCode.MS_R_0008.illegalState("Snowflake timestamp out of range");
        }
        lastTime = now;
        sequence = candidateSequence;
        return (elapsed << 22) | ((long) nodeId << SEQUENCE_BITS) | candidateSequence;
    }

    private long waitUntilAtLeast(long targetMillis) {
        long deadline = System.nanoTime() + MAX_WAIT_NANOS;
        long now = clock.getAsLong();
        while (now < targetMillis) {
            if (Thread.currentThread().isInterrupted()) {
                throw StrictErrorCode.MS_R_0008.illegalState("ID generation interrupted");
            }
            if (targetMillis - now > MAX_BACKWARD_MS) {
                throw StrictErrorCode.MS_R_0008.illegalState(
                        "Clock moved backwards by " + (targetMillis - now) + "ms; ID generation stopped");
            }
            if (System.nanoTime() - deadline > 0) {
                throw StrictErrorCode.MS_R_0008.illegalState("Clock stalled while waiting for rollback recovery");
            }
            LockSupport.parkNanos(100_000);
            now = clock.getAsLong();
        }
        return now;
    }

    private long waitNextMillis(long currentLastTime) {
        long deadline = System.nanoTime() + MAX_WAIT_NANOS;
        long now = clock.getAsLong();
        while (now <= currentLastTime) {
            if (Thread.currentThread().isInterrupted()) {
                throw StrictErrorCode.MS_R_0008.illegalState("ID generation interrupted");
            }
            if (currentLastTime - now > MAX_BACKWARD_MS) {
                throw StrictErrorCode.MS_R_0008.illegalState("Clock moved backwards");
            }
            if (System.nanoTime() - deadline > 0) {
                throw StrictErrorCode.MS_R_0008.illegalState("Clock stalled while waiting for next millisecond");
            }
            LockSupport.parkNanos(100_000);
            now = clock.getAsLong();
        }
        return now;
    }
}
