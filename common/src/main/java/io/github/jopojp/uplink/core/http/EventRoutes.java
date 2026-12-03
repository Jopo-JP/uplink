package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;

/** The live event stream. See {@code api/sse.md}. */
public final class EventRoutes {
    private EventRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/events", Access.PLAYER, request -> {
            Principal principal = request.principal().orElseThrow();
            if (!services.events().hasRoomFor(principal)) {
                return Response.problem(429, "Too Many Requests").withHeader("Retry-After", "5");
            }
            return Response.eventStream(services.events().stream(principal, request.stillAuthorized()));
        });
    }
}
