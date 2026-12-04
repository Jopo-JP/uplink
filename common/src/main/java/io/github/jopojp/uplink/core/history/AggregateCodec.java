package io.github.jopojp.uplink.core.history;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.BucketSchema;
import io.github.jopojp.uplink.core.metrics.CounterAggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Compact text form of aggregates in the {@code samples} table. The first letter names the kind:
 * {@code g:count,sum,min,max}, {@code c:delta,resets,last}, {@code h:schema;count,sum,max;b0,b1,...}.
 */
final class AggregateCodec {
    private AggregateCodec() {}

    static String encode(Aggregate aggregate) {
        if (aggregate instanceof GaugeAggregate gauge) {
            return "g:" + gauge.count() + "," + number(gauge.sum()) + "," + number(gauge.min()) + ","
                    + number(gauge.max());
        }
        if (aggregate instanceof CounterAggregate counter) {
            return "c:" + counter.delta() + "," + counter.resets() + "," + counter.last();
        }
        HistogramAggregate histogram = (HistogramAggregate) aggregate;
        StringBuilder buckets = new StringBuilder();
        for (Long count : histogram.counts()) {
            if (!buckets.isEmpty()) {
                buckets.append(',');
            }
            buckets.append(count);
        }
        return "h:" + histogram.schema().version() + ";" + histogram.count() + "," + number(histogram.sum()) + ","
                + number(histogram.max()) + ";" + buckets;
    }

    /** @param schemas bucket schemas by version, to decode histograms */
    static Aggregate decode(String text, Map<Integer, BucketSchema> schemas) {
        String body = text.substring(2);
        switch (text.charAt(0)) {
            case 'g' -> {
                String[] parts = body.split(",");
                return new GaugeAggregate(
                        Long.parseLong(parts[0]),
                        Double.parseDouble(parts[1]),
                        Double.parseDouble(parts[2]),
                        Double.parseDouble(parts[3]));
            }
            case 'c' -> {
                String[] parts = body.split(",");
                return new CounterAggregate(
                        Long.parseLong(parts[0]), Long.parseLong(parts[1]), Long.parseLong(parts[2]));
            }
            case 'h' -> {
                String[] sections = body.split(";");
                BucketSchema schema = schemas.get(Integer.parseInt(sections[0]));
                if (schema == null) {
                    throw new IllegalArgumentException("unknown bucket schema " + sections[0]);
                }
                String[] totals = sections[1].split(",");
                List<Long> counts = new ArrayList<>();
                for (String count : sections[2].split(",")) {
                    counts.add(Long.parseLong(count));
                }
                return new HistogramAggregate(
                        schema,
                        counts,
                        Long.parseLong(totals[0]),
                        Double.parseDouble(totals[1]),
                        Double.parseDouble(totals[2]));
            }
            default -> throw new IllegalArgumentException("unknown aggregate: " + text);
        }
    }

    private static String number(double value) {
        if (Double.isInfinite(value)) {
            return value > 0 ? "Infinity" : "-Infinity";
        }
        // Integers stay short; everything else uses the shortest exact form.
        return value == Math.rint(value) && Math.abs(value) < 1e15
                ? Long.toString((long) value)
                : Double.toString(value);
    }
}
