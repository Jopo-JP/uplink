package io.github.jopojp.uplink.core.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.CounterAggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.Metrics;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class HistorySamplerTest {
    private static final HistoryRecorder.SeriesKey FLUX_STORED =
            new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_STORED, Map.of("network", "3"));
    private final AtomicLong nanos = new AtomicLong(1_000_000_000L);
    private final TickStats server = new TickStats(nanos::get);
    private final TickStats overworld = new TickStats(nanos::get);
    private final List<Map<HistoryRecorder.SeriesKey, Aggregate>> seconds = new ArrayList<>();
    private final WorldSnapshot world = new WorldSnapshot(
            List.of(new WorldSnapshot.Player(UUID.randomUUID(), "Alex", 20)),
            10,
            List.of(new WorldSnapshot.Dimension("minecraft:overworld", 400, 120, null, null)));
    private final HistorySampler sampler = new HistorySampler(
            server,
            () -> Map.of("minecraft:overworld", overworld),
            () -> world,
            () -> new JvmStats.Snapshot("21", 4, 512, 1024, 2048, 0.25, 0.5),
            () -> Map.of(FLUX_STORED, 5000.0),
            (time, samples) -> seconds.add(samples),
            nanos::get);

    /** Runs {@code count} ticks of {@code millis} each, 50 ms apart. */
    private void ticks(int count, long millis) {
        for (int i = 0; i < count; i++) {
            server.tickStarted();
            overworld.tickStarted();
            nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(millis));
            overworld.tickEnded();
            server.tickEnded();
            nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(50 - millis));
        }
    }

    private static Aggregate get(Map<HistoryRecorder.SeriesKey, Aggregate> second, HistoryRecorder.SeriesKey key) {
        return second.get(key);
    }

    private static HistoryRecorder.SeriesKey key(io.github.jopojp.uplink.core.metrics.MetricDefinition metric) {
        return new HistoryRecorder.SeriesKey(metric, Map.of());
    }

    @Test
    void recordsOneSecondOfTicksAndWorldState() {
        sampler.sample(Instant.EPOCH); // baseline: nothing ticked yet
        assertTrue(seconds.isEmpty());

        ticks(20, 10);
        sampler.sample(Instant.EPOCH);

        assertEquals(1, seconds.size());
        Map<HistoryRecorder.SeriesKey, Aggregate> second = seconds.get(0);
        assertEquals(20.0, ((GaugeAggregate) get(second, key(Metrics.TPS))).max(), 0.01);
        HistogramAggregate mspt = (HistogramAggregate) get(second, key(Metrics.MSPT));
        assertEquals(20, mspt.count());
        assertEquals(10.0, mspt.max(), 0.001);
        assertEquals(20, ((CounterAggregate) get(second, key(Metrics.TICKS))).delta());
        assertEquals(1.0, ((GaugeAggregate) get(second, key(Metrics.PLAYERS_ONLINE))).max());
        assertEquals(512.0, ((GaugeAggregate) get(second, key(Metrics.JVM_MEMORY_USED))).max());
        assertEquals(0.25, ((GaugeAggregate) get(second, key(Metrics.JVM_CPU_PROCESS))).max());
        assertEquals(5000.0, ((GaugeAggregate) second.get(FLUX_STORED)).max(), "integration gauges are recorded");
        Map<String, String> overworldLabel = Map.of("dimension", "minecraft:overworld");
        HistogramAggregate dimension = (HistogramAggregate)
                second.get(new HistoryRecorder.SeriesKey(Metrics.DIMENSION_TICK_MS, overworldLabel));
        assertEquals(20, dimension.count());
        assertEquals(
                400.0,
                ((GaugeAggregate) second.get(new HistoryRecorder.SeriesKey(Metrics.DIMENSION_CHUNKS, overworldLabel)))
                        .max());
        assertEquals(
                120.0,
                ((GaugeAggregate) second.get(new HistoryRecorder.SeriesKey(Metrics.DIMENSION_ENTITIES, overworldLabel)))
                        .max());
    }

    @Test
    void pausedSecondsAreNotRecorded() {
        sampler.sample(Instant.EPOCH);
        ticks(20, 5);
        sampler.sample(Instant.EPOCH);
        nanos.addAndGet(TimeUnit.SECONDS.toNanos(30)); // paused: no ticks
        sampler.sample(Instant.EPOCH);
        sampler.sample(Instant.EPOCH);
        assertEquals(1, seconds.size());

        ticks(10, 5); // resumed for half a second
        sampler.sample(Instant.EPOCH);
        assertEquals(2, seconds.size());
        assertEquals(10, ((CounterAggregate) get(seconds.get(1), key(Metrics.TICKS))).delta());
    }
}
