package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.metrics.TickStats;
import java.time.Duration;

/** Publishes live values to the {@link EventHub}. Events are listed in {@code api/sse.md}. */
public final class LiveEvents {
    public static final Duration TICK_INTERVAL = Duration.ofSeconds(1);

    private LiveEvents() {}

    /** Publishes {@code server.tick} every second, from the hub's scheduler (not the server thread). */
    public static void start(EventHub hub, TickStats ticks) {
        hub.every(
                TICK_INTERVAL,
                () -> hub.publish("server.tick", Response.GSON.toJson(ServerRoutes.tickStatus(ticks.snapshot()))));
    }
}
