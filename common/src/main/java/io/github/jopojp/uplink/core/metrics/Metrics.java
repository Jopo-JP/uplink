package io.github.jopojp.uplink.core.metrics;

import java.util.List;
import java.util.Set;

/** The metric series Uplink records (MVP, plan §6). Integrations add their own later. */
public final class Metrics {
    /** Where a series comes from. */
    public enum Source {
        MINECRAFT,
        JVM,
        INTEGRATION
    }

    /** Tick durations in ms, version 1: fine below the 50 ms budget, coarse above. */
    public static final BucketSchema TICK_MS_V1 = BucketSchema.of(
            1, 1, 2, 3, 5, 7.5, 10, 15, 20, 25, 30, 40, 50, 60, 75, 100, 150, 200, 300, 500, 1000, 2000, 5000);

    public static final MetricDefinition TPS = gauge("tps", "1/s", Source.MINECRAFT, "Ticks per second");
    public static final MetricDefinition MSPT = new MetricDefinition(
            "mspt", MetricType.HISTOGRAM, "ms", Source.MINECRAFT, Set.of(), TICK_MS_V1, "Duration of each server tick");
    public static final MetricDefinition TICKS = new MetricDefinition(
            "ticks", MetricType.COUNTER, "count", Source.MINECRAFT, Set.of(), null, "Ticks since the server started");
    public static final MetricDefinition PLAYERS_ONLINE =
            gauge("players.online", "count", Source.MINECRAFT, "Players online");
    public static final MetricDefinition DIMENSION_TICK_MS = new MetricDefinition(
            "dimension.tick_ms",
            MetricType.HISTOGRAM,
            "ms",
            Source.MINECRAFT,
            Set.of("dimension"),
            TICK_MS_V1,
            "Duration of each dimension's own tick");
    public static final MetricDefinition DIMENSION_CHUNKS = new MetricDefinition(
            "dimension.chunks",
            MetricType.GAUGE,
            "count",
            Source.MINECRAFT,
            Set.of("dimension"),
            null,
            "Loaded chunks");
    public static final MetricDefinition DIMENSION_ENTITIES = new MetricDefinition(
            "dimension.entities", MetricType.GAUGE, "count", Source.MINECRAFT, Set.of("dimension"), null, "Entities");
    public static final MetricDefinition JVM_MEMORY_USED =
            gauge("jvm.memory.used", "bytes", Source.JVM, "Heap memory in use");
    public static final MetricDefinition JVM_CPU_PROCESS =
            gauge("jvm.cpu.process", "ratio", Source.JVM, "Share of all CPUs used by the server process");

    public static final MetricDefinition FLUX_ENERGY_INPUT = new MetricDefinition(
            "flux.energy.input",
            MetricType.GAUGE,
            "FE/t",
            Source.INTEGRATION,
            Set.of("network"),
            null,
            "Energy a Flux network receives from its plugs");
    public static final MetricDefinition FLUX_ENERGY_OUTPUT = new MetricDefinition(
            "flux.energy.output",
            MetricType.GAUGE,
            "FE/t",
            Source.INTEGRATION,
            Set.of("network"),
            null,
            "Energy a Flux network sends to its points");
    public static final MetricDefinition FLUX_ENERGY_STORED = new MetricDefinition(
            "flux.energy.stored",
            MetricType.GAUGE,
            "FE",
            Source.INTEGRATION,
            Set.of("network"),
            null,
            "Energy in a Flux network's storages");

    public static final List<MetricDefinition> ALL = List.of(
            TPS,
            MSPT,
            TICKS,
            PLAYERS_ONLINE,
            DIMENSION_TICK_MS,
            DIMENSION_CHUNKS,
            DIMENSION_ENTITIES,
            JVM_MEMORY_USED,
            JVM_CPU_PROCESS,
            FLUX_ENERGY_INPUT,
            FLUX_ENERGY_OUTPUT,
            FLUX_ENERGY_STORED);

    private Metrics() {}

    private static MetricDefinition gauge(String name, String unit, Source source, String description) {
        return new MetricDefinition(name, MetricType.GAUGE, unit, source, Set.of(), null, description);
    }
}
