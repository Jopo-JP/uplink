package io.github.jopojp.uplink.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class TickStatsTest {
    private long now;
    private final TickStats stats = new TickStats(() -> now);

    private void advanceMillis(double millis) {
        now += (long) (millis * 1_000_000);
    }

    /** Runs {@code count} ticks taking {@code tickMillis} each, started every {@code intervalMillis}. */
    private void ticks(int count, double tickMillis, double intervalMillis) {
        for (int i = 0; i < count; i++) {
            stats.tickStarted();
            advanceMillis(tickMillis);
            stats.tickEnded();
            advanceMillis(intervalMillis - tickMillis);
        }
    }

    @Test
    void noTicksYet() {
        TickSnapshot snapshot = stats.snapshot();

        assertEquals(0, snapshot.ticks());
        assertEquals(0.0, snapshot.tps10s());
        assertNull(snapshot.msptMean10s());
        assertNull(snapshot.msptMax10s());
    }

    @Test
    void healthyServerRunsAtTwentyTps() {
        ticks(1200, 5, 50);

        TickSnapshot snapshot = stats.snapshot();

        assertEquals(20.0, snapshot.tps10s(), 0.01);
        assertEquals(20.0, snapshot.tps1m(), 0.01);
        assertEquals(5.0, snapshot.msptMean10s(), 0.001);
        assertEquals(5.0, snapshot.msptMax10s(), 0.001);
        assertEquals(1200, snapshot.ticks());
    }

    @Test
    void laggingServerHasLowerTpsAndHighMspt() {
        ticks(100, 100, 100);

        TickSnapshot snapshot = stats.snapshot();

        assertEquals(10.0, snapshot.tps10s(), 0.01);
        assertEquals(100.0, snapshot.msptMean10s(), 0.001);
    }

    @Test
    void tpsIsCappedAtTheTargetRateWhileCatchingUp() {
        ticks(400, 1, 25);

        assertEquals(TickStats.TARGET_TPS, stats.snapshot().tps10s());
    }

    @Test
    void windowsOnlyCountRecentTicks() {
        ticks(1200, 50, 50); // one minute at 20 TPS, 50 ms per tick
        ticks(100, 100, 100); // then 10 seconds at 10 TPS, 100 ms per tick

        TickSnapshot snapshot = stats.snapshot();

        assertEquals(10.0, snapshot.tps10s(), 0.01);
        assertEquals(100.0, snapshot.msptMean10s(), 0.001);
        // last minute: 50 s at 20 TPS (1000 ticks) + 10 s at 10 TPS (100 ticks) = 1100 / 60 s
        assertEquals(1100 / 60.0, snapshot.tps1m(), 0.05);
    }

    @Test
    void shortUptimeUsesTheTimeSinceTheFirstTick() {
        ticks(40, 5, 50); // two seconds

        assertEquals(20.0, stats.snapshot().tps10s(), 0.01);
    }

    @Test
    void stalledServerDropsToZero() {
        ticks(200, 5, 50);
        stats.tickStarted();
        now += TimeUnit.SECONDS.toNanos(30); // one tick hangs for 30 s

        TickSnapshot snapshot = stats.snapshot();

        assertEquals(0.0, snapshot.tps10s());
        assertNull(snapshot.msptMean10s());
    }

    @Test
    void maxIsTheLongestTickInTheWindow() {
        ticks(50, 5, 50);
        ticks(1, 400, 400);
        ticks(50, 5, 50);

        assertEquals(400.0, stats.snapshot().msptMax10s(), 0.001);
    }

    @Test
    void endWithoutStartIsIgnored() {
        stats.tickEnded();

        assertEquals(0, stats.snapshot().ticks());
    }

    @Test
    void pausedTimeDoesNotCountAsLostTicks() {
        ticks(400, 5, 50); // 20 s at 20 TPS
        now += TimeUnit.SECONDS.toNanos(45); // paused, e.g. the game lost focus
        ticks(100, 5, 50); // 5 s at 20 TPS

        TickSnapshot snapshot = stats.snapshot();

        assertEquals(20.0, snapshot.tps10s(), 0.05);
        assertEquals(20.0, snapshot.tps1m(), 0.05);
        assertFalse(snapshot.paused());
    }

    @Test
    void whilePausedTheLastValuesStayAndPausedIsReported() {
        ticks(400, 5, 50);
        now += TimeUnit.SECONDS.toNanos(30);

        TickSnapshot snapshot = stats.snapshot();

        assertTrue(snapshot.paused());
        assertEquals(20.0, snapshot.tps10s(), 0.05);
        assertEquals(5.0, snapshot.msptMean10s(), 0.001);
    }

    @Test
    void shortGapsBetweenTicksAreNotAPause() {
        ticks(100, 5, 50);
        now += TimeUnit.MILLISECONDS.toNanos(500); // a slow moment, but not a pause

        assertFalse(stats.snapshot().paused());
    }

    @Test
    void aHangingTickIsNotAPause() {
        ticks(200, 5, 50);
        stats.tickStarted();
        now += TimeUnit.SECONDS.toNanos(30);

        TickSnapshot snapshot = stats.snapshot();

        assertFalse(snapshot.paused());
        assertEquals(0.0, snapshot.tps10s());
    }

    @Test
    void sinceReturnsOnlyNewTickDurations() {
        ticks(3, 5, 50);
        TickStats.Recent first = stats.since(0);
        ticks(2, 8, 50);
        TickStats.Recent second = stats.since(first.total());

        assertEquals(3, first.durationsMillis().length);
        assertEquals(5.0, first.durationsMillis()[0], 1e-9);
        assertEquals(5, second.total());
        assertEquals(2, second.durationsMillis().length);
        assertEquals(8.0, second.durationsMillis()[1], 1e-9);
        assertEquals(0, stats.since(second.total()).durationsMillis().length);
    }
}
