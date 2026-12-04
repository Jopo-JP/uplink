package io.github.jopojp.uplink.core.metrics;

/** One time bucket of a series; merges with a bucket of the same kind. */
public sealed interface Aggregate permits GaugeAggregate, CounterAggregate, HistogramAggregate {
    Aggregate mergeWith(Aggregate other);
}
