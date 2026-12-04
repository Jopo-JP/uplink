package io.github.jopojp.uplink.core.metrics;

import java.util.Arrays;
import java.util.List;

/**
 * Upper bounds of histogram buckets, plus an implicit overflow bucket. The version is stored with
 * every histogram; histograms with different versions merge only after {@link
 * HistogramAggregate#convertTo}.
 */
public record BucketSchema(int version, List<Double> upperBounds) {
    public BucketSchema {
        upperBounds = List.copyOf(upperBounds);
        if (upperBounds.isEmpty()) {
            throw new IllegalArgumentException("at least one bucket bound");
        }
        for (int i = 1; i < upperBounds.size(); i++) {
            if (upperBounds.get(i) <= upperBounds.get(i - 1)) {
                throw new IllegalArgumentException("bucket bounds must increase: " + upperBounds);
            }
        }
    }

    public static BucketSchema of(int version, double... upperBounds) {
        return new BucketSchema(version, Arrays.stream(upperBounds).boxed().toList());
    }

    /** Bucket count including the overflow bucket. */
    public int size() {
        return upperBounds.size() + 1;
    }

    /** Index of the bucket that holds {@code value} ({@code value <= bound}). */
    public int bucketOf(double value) {
        for (int i = 0; i < upperBounds.size(); i++) {
            if (value <= upperBounds.get(i)) {
                return i;
            }
        }
        return upperBounds.size();
    }

    /** Upper bound of a bucket; infinity for the overflow bucket. */
    public double upperBound(int bucket) {
        return bucket < upperBounds.size() ? upperBounds.get(bucket) : Double.POSITIVE_INFINITY;
    }

    public double lowerBound(int bucket) {
        return bucket == 0 ? 0 : upperBounds.get(bucket - 1);
    }
}
