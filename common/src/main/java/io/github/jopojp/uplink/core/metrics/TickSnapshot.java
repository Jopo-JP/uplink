package io.github.jopojp.uplink.core.metrics;

/**
 * Tick rate and tick duration at one moment.
 *
 * @param tps10s ticks per second over the last 10 s, capped at {@link TickStats#TARGET_TPS}
 * @param tps1m ticks per second over the last minute, capped at {@link TickStats#TARGET_TPS}
 * @param msptMean10s mean milliseconds per tick over the last 10 s, null without finished ticks
 * @param msptMax10s longest tick in the last 10 s in milliseconds, null without finished ticks
 * @param ticks ticks finished since the server started
 */
public record TickSnapshot(double tps10s, double tps1m, Double msptMean10s, Double msptMax10s, long ticks) {}
