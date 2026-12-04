package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.integration.IntegrationStatus;
import io.github.jopojp.uplink.core.integration.flux.FluxNetwork;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import io.github.jopojp.uplink.core.integration.flux.FluxVisibility;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Integration routes. See {@code api/openapi.yaml}, tag {@code integrations}. */
public final class IntegrationRoutes {
    private IntegrationRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/integrations", Access.PLAYER, Scopes.SERVER_READ, request -> {
            List<Map<String, Object>> list = services.integrations().get().stream()
                    .map(status -> {
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("id", status.modId());
                        entry.put("name", status.name());
                        entry.put("active", status.state() == IntegrationStatus.State.ACTIVE);
                        return entry;
                    })
                    .toList();
            return Response.json(200, Map.of("integrations", list));
        });
        // Players only: which networks a token could see is not decided yet (tokens are no players).
        router.add("GET", "/api/v1/integrations/flux/networks", Access.PLAYER, request -> {
            boolean active = services.integrations().get().stream()
                    .anyMatch(status -> status.modId().equals(FluxSource.MOD_ID)
                            && status.state() == IntegrationStatus.State.ACTIVE);
            if (!active) {
                return Response.problem(404, "The Flux Networks integration is not active");
            }
            Principal viewer = request.principal().orElseThrow();
            boolean admin = services.isAdmin().test(viewer);
            List<Map<String, Object>> visible = new ArrayList<>();
            services.flux().networks().stream()
                    .sorted(Comparator.comparing(FluxNetwork::name, String.CASE_INSENSITIVE_ORDER)
                            .thenComparingInt(FluxNetwork::id))
                    .forEach(network -> FluxVisibility.access(network, viewer.id(), admin)
                            .ifPresent(access -> visible.add(network(network, access))));
            return Response.json(200, Map.of("networks", visible));
        });
    }

    private static Map<String, Object> network(FluxNetwork network, FluxVisibility.ViewerAccess access) {
        Map<String, Object> owner = new LinkedHashMap<>();
        owner.put(
                "id", Optional.ofNullable(network.owner()).map(Object::toString).orElse(null));
        owner.put("name", network.ownerName());
        FluxNetwork.Statistics stats = network.statistics();
        Map<String, Object> statistics = new LinkedHashMap<>();
        statistics.put("energyInputPerTick", stats.energyInputPerTick());
        statistics.put("energyOutputPerTick", stats.energyOutputPerTick());
        statistics.put("bufferFe", stats.bufferFe());
        statistics.put("storedFe", stats.storedFe());
        statistics.put("plugs", stats.plugs());
        statistics.put("points", stats.points());
        statistics.put("controllers", stats.controllers());
        statistics.put("storages", stats.storages());
        statistics.put("averageTickMicros", stats.averageTickMicros());
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", network.id());
        entry.put("name", network.name());
        entry.put("color", String.format(Locale.ROOT, "#%06x", network.color() & 0xFFFFFF));
        entry.put("security", network.security().name().toLowerCase(Locale.ROOT));
        entry.put(
                "yourAccess",
                switch (access) {
                    case OWNER -> "owner";
                    case ADMIN -> "admin";
                    case USER -> "user";
                    case PUBLIC -> "public";
                    case SERVER_ADMIN -> "serverAdmin";
                });
        entry.put("owner", owner);
        entry.put(
                "memberCount",
                network.members().values().stream()
                        .filter(level -> level != FluxNetwork.Access.BLOCKED)
                        .count());
        entry.put("statistics", statistics);
        return entry;
    }
}
