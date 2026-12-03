package io.github.jopojp.uplink.core.metrics;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;

/** Memory and CPU of the JVM the server runs in. Safe to call from any thread. */
public final class JvmStats {
    /**
     * @param processCpuLoad share of all CPUs used by this process, 0 to 1, or null if unknown
     * @param systemCpuLoad share of all CPUs used by the whole machine (or container), 0 to 1, or
     *     null if unknown
     */
    public record Snapshot(
            String javaVersion,
            int availableProcessors,
            long usedBytes,
            long committedBytes,
            long maxBytes,
            Double processCpuLoad,
            Double systemCpuLoad) {}

    private JvmStats() {}

    public static Snapshot snapshot() {
        Runtime runtime = Runtime.getRuntime();
        long committed = runtime.totalMemory();
        Double process = null;
        Double system = null;
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        // HotSpot-based JVMs (Temurin, the Mojang runtime) offer CPU load; others may not.
        if (os instanceof com.sun.management.OperatingSystemMXBean hotspot) {
            process = load(hotspot.getProcessCpuLoad());
            system = load(hotspot.getCpuLoad());
        }
        return new Snapshot(
                Runtime.version().toString(),
                runtime.availableProcessors(),
                committed - runtime.freeMemory(),
                committed,
                runtime.maxMemory() == Long.MAX_VALUE ? committed : runtime.maxMemory(),
                process,
                system);
    }

    /** The MXBean reports a negative value when the load is not available yet. */
    private static Double load(double value) {
        return value < 0 || Double.isNaN(value) ? null : Math.min(1.0, value);
    }
}
