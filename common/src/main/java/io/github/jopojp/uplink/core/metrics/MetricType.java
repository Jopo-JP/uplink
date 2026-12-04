package io.github.jopojp.uplink.core.metrics;

/** How a metric's samples combine over time (ADR 0009). */
public enum MetricType {
    /** A current value (TPS, players online); aggregated as count, sum, min and max. */
    GAUGE,
    /** A total that only grows (ticks); aggregated as deltas, with resets detected. */
    COUNTER,
    /** A value per second derived from a counter; aggregated like a gauge. */
    RATE,
    /** A distribution (tick durations); aggregated as mergeable buckets, percentiles from buckets. */
    HISTOGRAM
}
