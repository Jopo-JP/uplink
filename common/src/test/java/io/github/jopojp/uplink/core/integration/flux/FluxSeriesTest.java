package io.github.jopojp.uplink.core.integration.flux;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FluxSeriesTest {
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-00000000000d");

    private static FluxNetwork network(int id, FluxNetwork.Security security) {
        return new FluxNetwork(
                id,
                "Net " + id,
                0,
                OWNER,
                null,
                security,
                Map.of(),
                new FluxNetwork.Statistics(1200, 900, 4000, 250_000, 1, 1, 1, 1, 10));
    }

    private static HistoryRecorder.SeriesKey key(int network) {
        return new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_STORED, Map.of("network", Integer.toString(network)));
    }

    @Test
    void recordsInputOutputAndStoredEnergyPerNetwork() {
        Map<HistoryRecorder.SeriesKey, Double> gauges =
                FluxSeries.gauges(List.of(network(3, FluxNetwork.Security.PRIVATE)));

        assertEquals(3, gauges.size());
        assertEquals(250_000.0, gauges.get(key(3)));
        assertEquals(
                1200.0, gauges.get(new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_INPUT, Map.of("network", "3"))));
    }

    @Test
    void fluxSeriesFollowTheNetworkVisibility() {
        List<FluxNetwork> networks =
                List.of(network(1, FluxNetwork.Security.PRIVATE), network(2, FluxNetwork.Security.PUBLIC));

        assertTrue(FluxSeries.visible(key(1), networks, Optional.of(OWNER), false));
        assertFalse(FluxSeries.visible(key(1), networks, Optional.of(STRANGER), false));
        assertTrue(FluxSeries.visible(key(2), networks, Optional.of(STRANGER), false));
        assertTrue(FluxSeries.visible(key(1), networks, Optional.of(STRANGER), true), "admins see all");
        assertFalse(FluxSeries.visible(key(9), networks, Optional.of(OWNER), false), "gone networks: admins only");
        assertTrue(FluxSeries.visible(key(9), networks, Optional.of(STRANGER), true));
        assertFalse(FluxSeries.visible(key(2), networks, Optional.empty(), false), "API tokens see no Flux series");
        assertTrue(
                FluxSeries.visible(
                        new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of()), networks, Optional.empty(), false),
                "other series are not affected");
    }
}
