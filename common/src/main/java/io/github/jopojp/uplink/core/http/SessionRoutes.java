package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.SessionCookies;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Login state of the calling browser. See {@code api/openapi.yaml}, tag {@code session}. */
public final class SessionRoutes {
    private SessionRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/session", Access.PLAYER, request -> {
            Principal principal = request.principal().orElseThrow();
            Map<String, Object> player = new LinkedHashMap<>();
            player.put("id", principal.id().toString());
            player.put("name", principal.name());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("player", player);
            body.put("role", services.isAdmin().test(principal) ? "admin" : "player");
            return Response.json(200, body);
        });
        router.add("DELETE", "/api/v1/session", Access.PLAYER, request -> {
            SessionCookies.read(request.headers().get("cookie"))
                    .ifPresent(secret -> services.sessions().ifPresent(sessions -> sessions.revoke(secret)));
            return Response.empty(204)
                    .withCookies(List.of(SessionCookies.clear(request.client().https())));
        });
    }
}
