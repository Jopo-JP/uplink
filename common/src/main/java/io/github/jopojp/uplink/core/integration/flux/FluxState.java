package io.github.jopojp.uplink.core.integration.flux;

import java.util.List;

/** The latest Flux networks, sampled on the server thread; read from any thread. */
public final class FluxState {
    private volatile List<FluxNetwork> networks = List.of();

    public List<FluxNetwork> networks() {
        return networks;
    }

    public void set(List<FluxNetwork> networks) {
        this.networks = List.copyOf(networks);
    }
}
