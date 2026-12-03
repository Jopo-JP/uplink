package io.github.jopojp.uplink.core.metrics;

/**
 * Tick rate and tick duration at one moment.
 *
 * @param tps10s ticks per second over the last 10 s of active time, capped at {@link TickStats#TARGET_TPS}
 * @param tps1m ticks per second over the last minute of active time, capped at {@link TickStats#TARGET_TPS}
 * @param msptMean10s mean milliseconds per tick over the last 10 s, null without finished ticks
 * @param msptMax10s longest tick in the last 10 s in milliseconds, null without finished ticks
 * @param ticks ticks finished since the server started
 * @param paused whether the server is paused right now; the windows above use active time, so a
 *     pause neither lowers TPS nor drops the last values
 */
public record TickSnapshot(
        double tps10s, double tps1m, Double msptMean10s, Double msptMax10s, long ticks, boolean paused) {}
