package io.github.jopojp.uplink.core.auth;

import java.util.List;
import java.util.Optional;

/**
 * Result of authenticating a request: a player (session), an API token, or nobody.
 *
 * @param principal the player, or empty
 * @param token the API token, or empty; a token never makes a request a player
 * @param cookies {@code Set-Cookie} values to send with the response (e.g. a rotated session)
 */
public record Authentication(Optional<Principal> principal, Optional<TokenGrant> token, List<String> cookies) {
    private static final Authentication ANONYMOUS = new Authentication(Optional.empty(), Optional.empty(), List.of());

    public Authentication {
        cookies = List.copyOf(cookies);
    }

    public Authentication(Optional<Principal> principal, List<String> cookies) {
        this(principal, Optional.empty(), cookies);
    }

    public static Authentication anonymous() {
        return ANONYMOUS;
    }

    public static Authentication of(Principal principal) {
        return new Authentication(Optional.of(principal), Optional.empty(), List.of());
    }

    public static Authentication of(TokenGrant token) {
        return new Authentication(Optional.empty(), Optional.of(token), List.of());
    }
}
