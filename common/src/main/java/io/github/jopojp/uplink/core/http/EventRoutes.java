package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.auth.TokenGrant;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The live event stream. See {@code api/sse.md}. */
public final class EventRoutes {
    private EventRoutes() {}

    private static Principal tokenOwner(TokenGrant token) {
        return new Principal(
                UUID.nameUUIDFromBytes(("uplink token " + token.id()).getBytes(StandardCharsets.UTF_8)),
                "token " + token.name());
    }

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/events", Access.PLAYER, Scopes.SERVER_READ, request -> {
            // Limits count per player; a token counts as its own owner.
            Principal principal = request.principal()
                    .orElseGet(() -> tokenOwner(request.token().orElseThrow()));
            if (!services.events().hasRoomFor(principal)) {
                return Response.problem(429, "Too Many Requests").withHeader("Retry-After", "5");
            }
            return Response.eventStream(services.events().stream(principal, request.stillAuthorized()));
        });
    }
}
