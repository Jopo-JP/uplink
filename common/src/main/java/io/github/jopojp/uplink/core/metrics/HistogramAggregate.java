package io.github.jopojp.uplink.core.metrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A distribution as bucket counts (with its {@link BucketSchema}), plus count, sum and max.
 * Histograms of the same schema merge exactly; percentiles are interpolated within buckets and
 * never averaged from other percentiles.
 */
public record HistogramAggregate(BucketSchema schema, List<Long> counts, long count, double sum, double max)
        implements Aggregate {
    public HistogramAggregate {
        Objects.requireNonNull(schema, "schema");
        counts = List.copyOf(counts);
        if (counts.size() != schema.size()) {
            throw new IllegalArgumentException("expected " + schema.size() + " buckets, got " + counts.size());
        }
    }

    public static HistogramAggregate empty(BucketSchema schema) {
        return new HistogramAggregate(schema, Collections.nCopies(schema.size(), 0L), 0, 0, Double.NEGATIVE_INFINITY);
    }

    public HistogramAggregate add(double value) {
        List<Long> next = new ArrayList<>(counts);
        int bucket = schema.bucketOf(value);
        next.set(bucket, next.get(bucket) + 1);
        return new HistogramAggregate(schema, next, count + 1, sum + value, Math.max(max, value));
    }

    public HistogramAggregate merge(HistogramAggregate other) {
        if (!schema.equals(other.schema)) {
            throw new IllegalArgumentException("bucket schema " + schema.version() + " cannot merge with "
                    + other.schema.version() + "; convert one first");
        }
        List<Long> merged = new ArrayList<>(counts.size());
        for (int i = 0; i < counts.size(); i++) {
            merged.add(counts.get(i) + other.counts.get(i));
        }
        return new HistogramAggregate(schema, merged, count + other.count, sum + other.sum, Math.max(max, other.max));
    }

    /**
     * The same samples in another schema: each bucket moves to the target bucket that contains its
     * upper bound. Lossy by nature, which is why histograms never merge across schemas silently.
     */
    public HistogramAggregate convertTo(BucketSchema target) {
        List<Long> converted = new ArrayList<>(Collections.nCopies(target.size(), 0L));
        for (int i = 0; i < counts.size(); i++) {
            int bucket = target.bucketOf(schema.upperBound(i));
            converted.set(bucket, converted.get(bucket) + counts.get(i));
        }
        return new HistogramAggregate(target, converted, count, sum, max);
    }

    public double mean() {
        return count == 0 ? Double.NaN : sum / count;
    }

    /**
     * The value below which {@code quantile} (0..1) of the samples lie, interpolated linearly in
     * the bucket that holds it. In the overflow bucket the largest sample is the answer. NaN
     * without samples.
     */
    public double percentile(double quantile) {
        if (count == 0) {
            return Double.NaN;
        }
        double rank = quantile * count;
        long seen = 0;
        for (int i = 0; i < counts.size(); i++) {
            long inBucket = counts.get(i);
            if (inBucket > 0 && seen + inBucket >= rank) {
                if (i == counts.size() - 1) {
                    return max;
                }
                double lower = schema.lowerBound(i);
                double upper = Math.min(schema.upperBound(i), max);
                double fraction = (rank - seen) / inBucket;
                return lower + Math.max(0, upper - lower) * fraction;
            }
            seen += inBucket;
        }
        return max;
    }

    @Override
    public Aggregate mergeWith(Aggregate other) {
        if (!(other instanceof HistogramAggregate same)) {
            throw new IllegalArgumentException("cannot merge " + getClass().getSimpleName() + " with " + other);
        }
        return merge(same);
    }
}
