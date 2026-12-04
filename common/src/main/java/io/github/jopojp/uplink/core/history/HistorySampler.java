package io.github.jopojp.uplink.core.history;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.CounterAggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.MetricDefinition;
import io.github.jopojp.uplink.core.metrics.Metrics;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Turns the live measurements (and the gauges of active integrations, such as Flux networks) into one set of history samples per active second (plan §6 MVP
 * series). Seconds without a finished tick (paused, not started yet) are skipped, so they do not
 * advance the runtime axis. Reads only in-memory state; call {@link #sample} from one thread.
 */
public final class HistorySampler {
    /** Receives one active second; {@link HistoryRecorder#recordSecond} in production. */
    @FunctionalInterface
    public interface Sink {
        void recordSecond(Instant time, Map<HistoryRecorder.SeriesKey, Aggregate> samples);
    }

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private final TickStats server;
    private final Supplier<Map<String, TickStats>> dimensions;
    private final Supplier<WorldSnapshot> world;
    private final Supplier<JvmStats.Snapshot> jvm;
    private final Supplier<Map<HistoryRecorder.SeriesKey, Double>> integrationGauges;
    private final Sink sink;
    private final LongSupplier nanoClock;
    private final Map<String, Long> seenByDimension = new HashMap<>();
    private long seen = -1;
    private long lastSample;

    public HistorySampler(
            TickStats server,
            Supplier<Map<String, TickStats>> dimensions,
            Supplier<WorldSnapshot> world,
            Supplier<JvmStats.Snapshot> jvm,
            Supplier<Map<HistoryRecorder.SeriesKey, Double>> integrationGauges,
            Sink sink,
            LongSupplier nanoClock) {
        this.server = server;
        this.dimensions = dimensions;
        this.world = world;
        this.jvm = jvm;
        this.integrationGauges = integrationGauges;
        this.sink = sink;
        this.nanoClock = nanoClock;
    }

    /** Samples the second since the last call; the first call only sets the baseline. */
    public void sample(Instant time) {
        long now = nanoClock.getAsLong();
        TickStats.Recent recent = server.since(Math.max(seen, 0));
        Map<String, TickStats.Recent> dimensionTicks = new HashMap<>();
        dimensions.get().forEach((id, stats) -> {
            TickStats.Recent fresh = stats.since(seenByDimension.getOrDefault(id, 0L));
            seenByDimension.put(id, fresh.total());
            dimensionTicks.put(id, fresh);
        });
        boolean baseline = seen < 0;
        long elapsed = now - lastSample;
        seen = recent.total();
        lastSample = now;
        if (baseline || recent.durationsMillis().length == 0) {
            return;
        }

        Map<HistoryRecorder.SeriesKey, Aggregate> samples = new HashMap<>();
        int ticks = recent.durationsMillis().length;
        double tps = Math.min(TickStats.TARGET_TPS, ticks / Math.max(elapsed / NANOS_PER_SECOND, 1e-3));
        samples.put(key(Metrics.TPS), GaugeAggregate.EMPTY.add(tps));
        samples.put(key(Metrics.MSPT), histogram(recent.durationsMillis()));
        samples.put(key(Metrics.TICKS), new CounterAggregate(ticks, 0, recent.total()));

        WorldSnapshot snapshot = world.get();
        samples.put(
                key(Metrics.PLAYERS_ONLINE),
                GaugeAggregate.EMPTY.add(snapshot.players().size()));
        for (WorldSnapshot.Dimension dimension : snapshot.dimensions()) {
            Map<String, String> label = Map.of("dimension", dimension.id());
            samples.put(
                    new HistoryRecorder.SeriesKey(Metrics.DIMENSION_CHUNKS, label),
                    GaugeAggregate.EMPTY.add(dimension.loadedChunks()));
            samples.put(
                    new HistoryRecorder.SeriesKey(Metrics.DIMENSION_ENTITIES, label),
                    GaugeAggregate.EMPTY.add(dimension.entities()));
        }
        dimensionTicks.forEach((id, fresh) -> {
            if (fresh.durationsMillis().length > 0) {
                samples.put(
                        new HistoryRecorder.SeriesKey(Metrics.DIMENSION_TICK_MS, Map.of("dimension", id)),
                        histogram(fresh.durationsMillis()));
            }
        });

        JvmStats.Snapshot memory = jvm.get();
        samples.put(key(Metrics.JVM_MEMORY_USED), GaugeAggregate.EMPTY.add(memory.usedBytes()));
        if (memory.processCpuLoad() != null) {
            samples.put(key(Metrics.JVM_CPU_PROCESS), GaugeAggregate.EMPTY.add(memory.processCpuLoad()));
        }
        integrationGauges.get().forEach((key, value) -> samples.put(key, GaugeAggregate.EMPTY.add(value)));
        sink.recordSecond(time, samples);
    }

    private static HistoryRecorder.SeriesKey key(MetricDefinition metric) {
        return new HistoryRecorder.SeriesKey(metric, Map.of());
    }

    private static HistogramAggregate histogram(double[] millis) {
        HistogramAggregate histogram = HistogramAggregate.empty(Metrics.TICK_MS_V1);
        for (double value : millis) {
            histogram = histogram.add(value);
        }
        return histogram;
    }
}
