package io.github.jopojp.uplink.core.auth;

import java.util.List;
import java.util.Optional;

/**
 * Result of authenticating a request.
 *
 * @param principal the player, or empty for an anonymous request
 * @param cookies {@code Set-Cookie} values to send with the response (e.g. a rotated session)
 */
public record Authentication(Optional<Principal> principal, List<String> cookies) {
    private static final Authentication ANONYMOUS = new Authentication(Optional.empty(), List.of());

    public Authentication {
        cookies = List.copyOf(cookies);
    }

    public static Authentication anonymous() {
        return ANONYMOUS;
    }

    public static Authentication of(Principal principal) {
        return new Authentication(Optional.of(principal), List.of());
    }
}
