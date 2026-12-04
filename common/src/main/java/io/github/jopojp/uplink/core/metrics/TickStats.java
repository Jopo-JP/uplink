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
    /**
     * A running server starts the next tick at most about one tick after the last one ended. Idle
     * time longer than this, outside a tick, means the server is paused (singleplayer pause menu
     * or lost focus, or a dedicated server pausing while empty). A hanging tick is not a pause.
     */
    static final long PAUSE_THRESHOLD = TimeUnit.SECONDS.toNanos(1);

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
    /** Time spent paused; all windows use active time (wall time minus pauses). */
    private long pausedTotal;

    private long lastEnd;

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
            } else if (!inTick && ticks > 0 && now - lastEnd > PAUSE_THRESHOLD) {
                pausedTotal += now - lastEnd;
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
            lastEnd = now;
            ends[next] = now - pausedTotal;
            durations[next] = now - currentStart;
            next = (next + 1) % CAPACITY;
            size = Math.min(size + 1, CAPACITY);
            ticks++;
        }
    }

    /**
     * Ticks finished after the first {@code seen} ticks, for recording history.
     *
     * @param total ticks finished so far; pass it as {@code seen} next time
     * @param durationsMillis durations of the new ticks (at most the last {@value #CAPACITY})
     * @param paused whether the server is paused right now
     */
    public record Recent(long total, double[] durationsMillis, boolean paused) {}

    public Recent since(long seen) {
        long now = clock.getAsLong();
        synchronized (this) {
            int fresh = (int) Math.min(Math.max(0, ticks - seen), size);
            double[] result = new double[fresh];
            for (int i = 0; i < fresh; i++) {
                int index = Math.floorMod(next - fresh + i, CAPACITY);
                result[i] = durations[index] / 1_000_000.0;
            }
            boolean paused = !inTick && ticks > 0 && now - lastEnd > PAUSE_THRESHOLD;
            return new Recent(ticks, result, paused);
        }
    }

    public TickSnapshot snapshot() {
        long now = clock.getAsLong();
        synchronized (this) {
            if (!started) {
                return new TickSnapshot(0.0, 0.0, null, null, 0, false);
            }
            boolean paused = !inTick && ticks > 0 && now - lastEnd > PAUSE_THRESHOLD;
            // While paused, active time stands still at the end of the last tick.
            long active = (paused ? lastEnd : now) - pausedTotal;
            int count10s = 0;
            int count1m = 0;
            long sum10s = 0;
            long max10s = 0;
            for (int i = 0; i < size; i++) {
                int index = Math.floorMod(next - 1 - i, CAPACITY);
                long age = active - ends[index];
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
            return new TickSnapshot(
                    tps(count10s, WINDOW_10S, active), tps(count1m, WINDOW_1M, active), mean, max, ticks, paused);
        }
    }

    private double tps(int count, long window, long active) {
        long span = Math.min(window, active - firstStart);
        if (count == 0 || span <= 0) {
            return 0.0;
        }
        return Math.min(TARGET_TPS, count / (span / 1_000_000_000.0));
    }
}
