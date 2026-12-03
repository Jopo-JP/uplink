package io.github.jopojp.uplink.core.metrics;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Measures TPS and MSPT from tick start and end hooks. The tick thread calls
 * {@link #tickStarted()} and {@link #tickEnded()}; any thread may call {@link #snapshot()}. Both
 * sides only hold a short lock, so the tick thread never waits for I/O.
 */
public final class TickStats {
    /** Vanilla tick rate. TPS above it (catching up after lag) is reported as this value. */
    public static final double TARGET_TPS = 20.0;

    private static final long WINDOW_10S = TimeUnit.SECONDS.toNanos(10);
    private static final long WINDOW_1M = TimeUnit.MINUTES.toNanos(1);
    /** Enough for one minute even while catching up at several times the target rate. */
    private static final int CAPACITY = 4096;

    private final LongSupplier clock;
    private final long[] ends = new long[CAPACITY];
    private final long[] durations = new long[CAPACITY];
    private int next;
    private int size;
    private long ticks;
    private long firstStart;
    private long currentStart;
    private boolean started;
    private boolean inTick;

    public TickStats() {
        this(System::nanoTime);
    }

    public TickStats(LongSupplier nanoClock) {
        this.clock = Objects.requireNonNull(nanoClock, "nanoClock");
    }

    public void tickStarted() {
        long now = clock.getAsLong();
        synchronized (this) {
            if (!started) {
                started = true;
                firstStart = now;
            }
            currentStart = now;
            inTick = true;
        }
    }

    public void tickEnded() {
        long now = clock.getAsLong();
        synchronized (this) {
            if (!inTick) {
                return;
            }
            inTick = false;
            ends[next] = now;
            durations[next] = now - currentStart;
            next = (next + 1) % CAPACITY;
            size = Math.min(size + 1, CAPACITY);
            ticks++;
        }
    }

    public TickSnapshot snapshot() {
        long now = clock.getAsLong();
        synchronized (this) {
            if (!started) {
                return new TickSnapshot(0.0, 0.0, null, null, 0);
            }
            int count10s = 0;
            int count1m = 0;
            long sum10s = 0;
            long max10s = 0;
            for (int i = 0; i < size; i++) {
                int index = Math.floorMod(next - 1 - i, CAPACITY);
                long age = now - ends[index];
                if (age >= WINDOW_1M) {
                    break;
                }
                count1m++;
                if (age < WINDOW_10S) {
                    count10s++;
                    sum10s += durations[index];
                    max10s = Math.max(max10s, durations[index]);
                }
            }
            Double mean = count10s == 0 ? null : sum10s / (double) count10s / 1_000_000.0;
            Double max = count10s == 0 ? null : max10s / 1_000_000.0;
            return new TickSnapshot(tps(count10s, WINDOW_10S, now), tps(count1m, WINDOW_1M, now), mean, max, ticks);
        }
    }

    private double tps(int count, long window, long now) {
        long span = Math.min(window, now - firstStart);
        if (count == 0 || span <= 0) {
            return 0.0;
        }
        return Math.min(TARGET_TPS, count / (span / 1_000_000_000.0));
    }
}
