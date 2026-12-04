package io.github.jopojp.uplink.core.integration.flux;

import io.github.jopojp.uplink.core.integration.Integration;
import java.util.List;

/** The Flux Networks adapter: implemented per loader against the installed Flux version. */
public interface FluxSource extends Integration {
    /** The mod id of Flux Networks. */
    String MOD_ID = "fluxnetworks";

    /** Copies all networks. Call on the server thread only. */
    List<FluxNetwork> networks();
}
