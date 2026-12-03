package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.http.Request;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Authenticates requests by their {@code uplink_session} cookie. A rotated session ID is sent back
 * as a new cookie; an invalid or expired one is cleared.
 */
public final class SessionAuthenticator implements Authenticator {
    private final Sessions sessions;
    private final Predicate<Principal> isAdmin;

    /** @param isAdmin the current admin check, used to rotate the session when the role changes */
    public SessionAuthenticator(Sessions sessions, Predicate<Principal> isAdmin) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.isAdmin = Objects.requireNonNull(isAdmin, "isAdmin");
    }

    @Override
    public Authentication recheck(Request request) {
        return SessionCookies.read(request.headers().get("cookie"))
                .flatMap(sessions::peek)
                .map(Authentication::of)
                .orElse(Authentication.anonymous());
    }

    @Override
    public Authentication authenticate(Request request) {
        Optional<String> secret = SessionCookies.read(request.headers().get("cookie"));
        if (secret.isEmpty()) {
            return Authentication.anonymous();
        }
        boolean secure = request.client().https();
        Optional<Sessions.Resolved> resolved = sessions.resolve(secret.get(), isAdmin);
        if (resolved.isEmpty()) {
            return new Authentication(Optional.empty(), List.of(SessionCookies.clear(secure)));
        }
        List<String> cookies = resolved.get()
                .rotatedSecret()
                .map(rotated -> List.of(SessionCookies.session(rotated, sessions.remaining(resolved.get()), secure)))
                .orElse(List.of());
        return new Authentication(Optional.of(resolved.get().principal()), cookies);
    }
}
