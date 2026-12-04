package io.github.jopojp.uplink.core.integration.flux;

import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.metrics.MetricDefinition;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Flux network history series (label {@code network} = network id) and who may read them. */
public final class FluxSeries {
    private static final Set<MetricDefinition> METRICS =
            Set.of(Metrics.FLUX_ENERGY_INPUT, Metrics.FLUX_ENERGY_OUTPUT, Metrics.FLUX_ENERGY_STORED);

    private FluxSeries() {}

    /** One gauge sample per network and series. */
    public static Map<HistoryRecorder.SeriesKey, Double> gauges(List<FluxNetwork> networks) {
        Map<HistoryRecorder.SeriesKey, Double> gauges = new HashMap<>();
        for (FluxNetwork network : networks) {
            Map<String, String> label = Map.of("network", Integer.toString(network.id()));
            FluxNetwork.Statistics stats = network.statistics();
            gauges.put(new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_INPUT, label), (double)
                    stats.energyInputPerTick());
            gauges.put(new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_OUTPUT, label), (double)
                    stats.energyOutputPerTick());
            gauges.put(new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_STORED, label), (double) stats.storedFe());
        }
        return gauges;
    }

    /**
     * Whether {@code viewer} may read a series. Non-Flux series are always visible here. Flux
     * series follow {@link FluxVisibility} for the network as it is now; series of networks that
     * no longer exist are visible to Uplink admins only, and API tokens (no viewer) see none.
     */
    public static boolean visible(
            HistoryRecorder.SeriesKey key, List<FluxNetwork> networks, Optional<UUID> viewer, boolean uplinkAdmin) {
        if (!METRICS.contains(key.metric())) {
            return true;
        }
        if (viewer.isEmpty()) {
            return false;
        }
        if (uplinkAdmin) {
            return true;
        }
        String id = key.labels().get("network");
        return networks.stream()
                .filter(network -> Integer.toString(network.id()).equals(id))
                .findFirst()
                .flatMap(network -> FluxVisibility.access(network, viewer.get(), false))
                .isPresent();
    }
}
