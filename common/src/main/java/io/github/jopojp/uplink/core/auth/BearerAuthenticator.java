package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.http.Request;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Authenticates {@code Authorization: Bearer <token>} requests with an API token and hands every
 * other request to the next authenticator (sessions). Tokens are only accepted in this header,
 * never in URLs or cookies.
 */
public final class BearerAuthenticator implements Authenticator {
    private final ApiTokens tokens;
    private final Authenticator next;

    public BearerAuthenticator(ApiTokens tokens, Authenticator next) {
        this.tokens = Objects.requireNonNull(tokens, "tokens");
        this.next = Objects.requireNonNull(next, "next");
    }

    @Override
    public Authentication authenticate(Request request) {
        return bearer(request)
                .map(token -> tokens.authenticate(token).map(Authentication::of).orElse(Authentication.anonymous()))
                .orElseGet(() -> next.authenticate(request));
    }

    @Override
    public Authentication recheck(Request request) {
        return bearer(request)
                .map(token -> tokens.peek(token).map(Authentication::of).orElse(Authentication.anonymous()))
                .orElseGet(() -> next.recheck(request));
    }

    private static Optional<String> bearer(Request request) {
        String header = request.headers().get("authorization");
        if (header == null || !header.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
            return Optional.empty();
        }
        return Optional.of(header.substring("bearer ".length()).strip());
    }
}
