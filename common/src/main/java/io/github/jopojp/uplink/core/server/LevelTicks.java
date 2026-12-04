package io.github.jopojp.uplink.core.server;

import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.metrics.TickStats;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Tick duration per dimension: wall-clock time of each dimension's own tick (not the whole server
 * tick, so not called MSPT). Called on the server thread around every dimension tick.
 */
public final class LevelTicks {
    private final Map<String, TickStats> byDimension = new ConcurrentHashMap<>();
    private final LongSupplier nanoClock;

    public LevelTicks() {
        this(System::nanoTime);
    }

    LevelTicks(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    public void started(String dimension) {
        byDimension.computeIfAbsent(dimension, id -> new TickStats(nanoClock)).tickStarted();
    }

    public void ended(String dimension) {
        TickStats stats = byDimension.get(dimension);
        if (stats != null) {
            stats.tickEnded();
        }
    }

    /** The tick statistics per dimension seen so far. */
    public Map<String, TickStats> all() {
        return Map.copyOf(byDimension);
    }

    public Optional<TickSnapshot> snapshot(String dimension) {
        return Optional.ofNullable(byDimension.get(dimension)).map(TickStats::snapshot);
    }
}
