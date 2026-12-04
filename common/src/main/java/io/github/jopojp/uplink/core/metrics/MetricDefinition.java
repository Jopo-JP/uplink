package io.github.jopojp.uplink.core.metrics;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A metric series: name, type, unit, source and the label keys it allows. Labels are bounded: only
 * the declared keys, short values, never player UUIDs or item ids.
 *
 * @param buckets the bucket schema for histograms, null otherwise
 */
public record MetricDefinition(
        String name,
        MetricType type,
        String unit,
        Metrics.Source source,
        Set<String> labelKeys,
        BucketSchema buckets,
        String description) {
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_.]{0,63}");
    public static final int MAX_LABEL_VALUE_LENGTH = 100;

    public MetricDefinition {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid metric name: " + name);
        }
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(source, "source");
        labelKeys = Set.copyOf(labelKeys);
        if (labelKeys.size() > 3) {
            throw new IllegalArgumentException("at most 3 label keys");
        }
        if ((type == MetricType.HISTOGRAM) != (buckets != null)) {
            throw new IllegalArgumentException("histograms, and only histograms, have a bucket schema");
        }
        Objects.requireNonNull(description, "description");
    }

    /** Validates a sample's labels against this series. */
    public Map<String, String> labels(Map<String, String> labels) {
        if (!labelKeys.equals(labels.keySet())) {
            throw new IllegalArgumentException(name + " takes labels " + labelKeys + ", not " + labels.keySet());
        }
        labels.forEach((key, value) -> {
            if (value == null || value.isEmpty() || value.length() > MAX_LABEL_VALUE_LENGTH) {
                throw new IllegalArgumentException("invalid value for label " + key + " of " + name);
            }
        });
        return Map.copyOf(labels);
    }
}
