package io.github.jopojp.uplink.core.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AggregatesTest {
    @Test
    void gaugeKeepsCountSumMinAndMaxAndMerges() {
        GaugeAggregate first = GaugeAggregate.EMPTY.add(20.0).add(19.0);
        GaugeAggregate second = GaugeAggregate.EMPTY.add(12.5);

        GaugeAggregate merged = first.merge(second);

        assertEquals(3, merged.count());
        assertEquals(12.5, merged.min());
        assertEquals(20.0, merged.max());
        assertEquals((20.0 + 19.0 + 12.5) / 3, merged.mean(), 1e-9);
        assertEquals(merged, second.merge(first), "merging is order independent");
        assertEquals(first, first.merge(GaugeAggregate.EMPTY));
    }

    @Test
    void counterSumsDeltasAndHandlesResets() {
        CounterAggregate counter = CounterAggregate.start(100)
                .observe(130) // +30
                .observe(150) // +20
                .observe(5) // reset (restart): counts from 0, +5
                .observe(25); // +20

        assertEquals(75, counter.delta());
        assertEquals(1, counter.resets());
        assertEquals(25, counter.last());
        assertEquals(80, counter.merge(CounterAggregate.start(0).observe(5)).delta());
    }

    @Test
    void histogramCountsIntoBucketsAndMerges() {
        BucketSchema schema = BucketSchema.of(1, 1, 2, 5, 10);
        HistogramAggregate histogram = HistogramAggregate.empty(schema)
                .add(0.5)
                .add(1.0)
                .add(1.5)
                .add(4)
                .add(7)
                .add(50); // overflow bucket

        assertEquals(6, histogram.count());
        assertEquals(64.0, histogram.sum(), 1e-9);
        assertEquals(java.util.List.of(2L, 1L, 1L, 1L, 1L), histogram.counts());

        HistogramAggregate merged =
                histogram.merge(HistogramAggregate.empty(schema).add(3));
        assertEquals(7, merged.count());
        assertEquals(2, merged.counts().get(2));
    }

    @Test
    void percentilesComeFromBucketsNotAverages() {
        BucketSchema schema = BucketSchema.of(1, 10, 20, 50, 100);
        HistogramAggregate histogram = HistogramAggregate.empty(schema);
        for (int i = 0; i < 90; i++) {
            histogram = histogram.add(5); // 90 fast ticks
        }
        for (int i = 0; i < 10; i++) {
            histogram = histogram.add(80); // 10 slow ticks
        }

        assertTrue(histogram.percentile(0.50) <= 10, "P50 in the first bucket");
        assertTrue(histogram.percentile(0.95) > 50 && histogram.percentile(0.95) <= 100, "P95 in the slow bucket");
        assertEquals(12.5, histogram.mean(), 1e-9, "the mean hides the slow ticks");
    }

    @Test
    void histogramsWithDifferentSchemasMergeOnlyThroughConversion() {
        HistogramAggregate v1 =
                HistogramAggregate.empty(BucketSchema.of(1, 1, 2, 5)).add(1.5).add(4);
        HistogramAggregate v2 =
                HistogramAggregate.empty(BucketSchema.of(2, 2, 4, 8)).add(3);

        assertThrows(IllegalArgumentException.class, () -> v1.merge(v2));
        HistogramAggregate converted = v1.convertTo(v2.schema());
        assertEquals(2, converted.count());
        assertEquals(3, converted.merge(v2).count());
        // A bucket moves to the new bucket that contains its upper bound (2 -> "<= 2", 5 -> "<= 8").
        assertEquals(java.util.List.of(1L, 0L, 1L, 0L), converted.counts());
    }

    @Test
    void bucketBoundsMustIncrease() {
        assertThrows(IllegalArgumentException.class, () -> BucketSchema.of(1, 5, 2));
        assertThrows(IllegalArgumentException.class, () -> BucketSchema.of(1));
    }

    @Test
    void labelsAreBounded() {
        MetricDefinition dimensionTick = Metrics.DIMENSION_TICK_MS;

        assertEquals(
                Map.of("dimension", "minecraft:overworld"),
                dimensionTick.labels(Map.of("dimension", "minecraft:overworld")));
        assertThrows(IllegalArgumentException.class, () -> dimensionTick.labels(Map.of("player", "Alex")));
        assertThrows(IllegalArgumentException.class, () -> dimensionTick.labels(Map.of("dimension", "x".repeat(200))));
        assertThrows(
                IllegalArgumentException.class, () -> Metrics.TPS.labels(Map.of("dimension", "minecraft:overworld")));
    }

    @Test
    void theRegistryDescribesEveryMvpMetric() {
        assertEquals(MetricType.GAUGE, Metrics.TPS.type());
        assertEquals(MetricType.HISTOGRAM, Metrics.MSPT.type());
        assertEquals("ms", Metrics.MSPT.unit());
        assertEquals(Metrics.Source.JVM, Metrics.JVM_MEMORY_USED.source());
        assertTrue(Metrics.ALL.stream().map(MetricDefinition::name).distinct().count() == Metrics.ALL.size());
    }
}
