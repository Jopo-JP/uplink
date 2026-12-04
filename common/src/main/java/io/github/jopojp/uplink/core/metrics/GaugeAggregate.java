package io.github.jopojp.uplink.core.metrics;

/** Gauge samples over a time bucket: count, sum, min, max. Merging is exact and order independent. */
public record GaugeAggregate(long count, double sum, double min, double max) implements Aggregate {
    public static final GaugeAggregate EMPTY =
            new GaugeAggregate(0, 0, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);

    public GaugeAggregate add(double value) {
        return new GaugeAggregate(count + 1, sum + value, Math.min(min, value), Math.max(max, value));
    }

    public GaugeAggregate merge(GaugeAggregate other) {
        return new GaugeAggregate(
                count + other.count, sum + other.sum, Math.min(min, other.min), Math.max(max, other.max));
    }

    /** Mean of the samples; NaN without samples. */
    public double mean() {
        return count == 0 ? Double.NaN : sum / count;
    }

    @Override
    public Aggregate mergeWith(Aggregate other) {
        if (!(other instanceof GaugeAggregate same)) {
            throw new IllegalArgumentException("cannot merge " + getClass().getSimpleName() + " with " + other);
        }
        return merge(same);
    }
}
