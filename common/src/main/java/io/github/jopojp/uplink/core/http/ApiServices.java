package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.metrics.TickStats;
import java.util.Objects;

/** What the API routes read from the running server. */
public record ApiServices(TickStats tickStats) {
    public ApiServices {
        Objects.requireNonNull(tickStats, "tickStats");
    }
}
