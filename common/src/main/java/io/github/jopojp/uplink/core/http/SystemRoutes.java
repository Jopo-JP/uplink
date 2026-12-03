package io.github.jopojp.uplink.core.http;

import java.util.Map;

/** Routes about the API itself. See {@code api/openapi.yaml}. */
public final class SystemRoutes {
    private SystemRoutes() {}

    public static void register(Router router) {
        // Public liveness check; deliberately reveals nothing (no version, no player count).
        router.add("GET", "/api/v1/health", Access.PUBLIC, request -> Response.json(200, Map.of("status", "ok")));
    }
}
