package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.ServerFacts;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server performance routes. See {@code api/openapi.yaml}, tag {@code server}. */
public final class ServerRoutes {
    private ServerRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/server", Access.PLAYER, Scopes.SERVER_READ, request -> {
            ServerFacts facts = services.facts();
            Map<String, Object> loader = new LinkedHashMap<>();
            loader.put("name", facts.loaderName());
            loader.put("version", facts.loaderVersion());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("minecraftVersion", facts.minecraftVersion());
            body.put("loader", loader);
            body.put("uplinkVersion", facts.uplinkVersion());
            body.put("singleplayer", facts.singleplayer());
            body.put(
                    "startedAt",
                    facts.startedAt().truncatedTo(ChronoUnit.SECONDS).toString());
            body.put(
                    "uptimeSeconds",
                    Math.max(
                            0,
                            Duration.between(facts.startedAt(), Instant.now()).toSeconds()));
            return Response.json(200, body);
        });
        router.add(
                "GET",
                "/api/v1/server/players",
                Access.PLAYER,
                Scopes.SERVER_READ,
                request -> Response.json(200, playerList(services.world().get())));
        router.add(
                "GET",
                "/api/v1/server/dimensions",
                Access.PLAYER,
                Scopes.SERVER_READ,
                request -> Response.json(200, dimensionList(services.world().get())));
        router.add(
                "GET",
                "/api/v1/server/jvm",
                Access.PLAYER,
                Scopes.SERVER_READ,
                request -> Response.json(200, jvmStatus(JvmStats.snapshot())));
        // Admins only: exact versions show which known vulnerabilities to try.
        router.add("GET", "/api/v1/server/mods", Access.ADMIN, request -> {
            List<Map<String, Object>> mods = services.facts().mods().stream()
                    .map(mod -> {
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("id", mod.id());
                        entry.put("name", mod.name());
                        entry.put("version", mod.version());
                        return entry;
                    })
                    .toList();
            return Response.json(200, Map.of("mods", mods));
        });
        router.add(
                "GET",
                "/api/v1/server/tick",
                Access.PLAYER,
                Scopes.SERVER_READ,
                request -> Response.json(200, tickStatus(services.tickStats().snapshot())));
    }

    /** The {@code JvmStatus} body, shared by the endpoint and the {@code server.jvm} event. */
    static Map<String, Object> jvmStatus(JvmStats.Snapshot jvm) {
        Map<String, Object> memory = new LinkedHashMap<>();
        memory.put("usedBytes", jvm.usedBytes());
        memory.put("committedBytes", jvm.committedBytes());
        memory.put("maxBytes", jvm.maxBytes());
        Map<String, Object> cpu = new LinkedHashMap<>();
        cpu.put("process", jvm.processCpuLoad() == null ? null : round(jvm.processCpuLoad()));
        cpu.put("system", jvm.systemCpuLoad() == null ? null : round(jvm.systemCpuLoad()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("javaVersion", jvm.javaVersion());
        body.put("availableProcessors", jvm.availableProcessors());
        body.put("memory", memory);
        body.put("cpu", cpu);
        return body;
    }

    /** The {@code PlayerList} body, shared by the endpoint and the {@code server.players} event. */
    static Map<String, Object> playerList(WorldSnapshot world) {
        List<Map<String, Object>> players = world.players().stream()
                .map(player -> {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", player.id().toString());
                    entry.put("name", player.name());
                    entry.put("pingMs", Math.max(0, player.pingMs()));
                    return entry;
                })
                .toList();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("online", players.size());
        body.put("max", world.maxPlayers());
        body.put("players", players);
        return body;
    }

    /** The {@code DimensionList} body, shared by the endpoint and the {@code server.dimensions} event. */
    static Map<String, Object> dimensionList(WorldSnapshot world) {
        List<Map<String, Object>> dimensions = world.dimensions().stream()
                .map(dimension -> {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", dimension.id());
                    entry.put("loadedChunks", dimension.loadedChunks());
                    entry.put("entities", dimension.entities());
                    entry.put(
                            "tickMsMean10s",
                            dimension.tickMsMean10s() == null ? null : round(dimension.tickMsMean10s()));
                    entry.put(
                            "tickMsMax10s", dimension.tickMsMax10s() == null ? null : round(dimension.tickMsMax10s()));
                    return entry;
                })
                .toList();
        return Map.of("dimensions", dimensions);
    }

    /** The {@code TickStatus} body, shared by the endpoint and the {@code server.tick} event. */
    static Map<String, Object> tickStatus(TickSnapshot tick) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tps10s", round(tick.tps10s()));
        body.put("tps1m", round(tick.tps1m()));
        body.put("msptMean10s", tick.msptMean10s() == null ? null : round(tick.msptMean10s()));
        body.put("msptMax10s", tick.msptMax10s() == null ? null : round(tick.msptMax10s()));
        body.put("targetTps", TickStats.TARGET_TPS);
        body.put("ticks", tick.ticks());
        body.put("paused", tick.paused());
        return body;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
