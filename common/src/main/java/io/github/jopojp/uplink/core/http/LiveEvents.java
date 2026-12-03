package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import io.github.jopojp.uplink.core.server.WorldState;
import java.time.Duration;

/** Publishes live values to the {@link EventHub}. Events are listed in {@code api/sse.md}. */
public final class LiveEvents {
    public static final Duration TICK_INTERVAL = Duration.ofSeconds(1);
    public static final Duration WORLD_INTERVAL = Duration.ofSeconds(5);

    private LiveEvents() {}

    /**
     * Publishes {@code server.tick} every second and {@code server.players}, {@code
     * server.dimensions} and {@code server.jvm} every 5 s, from the hub's scheduler (never the server
     * thread).
     */
    public static void start(EventHub hub, TickStats ticks, WorldState world) {
        hub.every(
                TICK_INTERVAL,
                () -> hub.publish("server.tick", Response.GSON.toJson(ServerRoutes.tickStatus(ticks.snapshot()))));
        hub.every(WORLD_INTERVAL, () -> {
            WorldSnapshot snapshot = world.get();
            hub.publish("server.players", Response.GSON.toJson(ServerRoutes.playerList(snapshot)));
            hub.publish("server.dimensions", Response.GSON.toJson(ServerRoutes.dimensionList(snapshot)));
            hub.publish("server.jvm", Response.GSON.toJson(ServerRoutes.jvmStatus(JvmStats.snapshot())));
        });
    }
}
