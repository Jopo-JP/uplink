package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.http.Request;
import java.util.Optional;

/** Finds out who sent a request, e.g. from its session cookie. */
@FunctionalInterface
public interface Authenticator {
    Optional<Principal> authenticate(Request request);

    /** Recognizes nobody; every request is anonymous. */
    static Authenticator none() {
        return request -> Optional.empty();
    }
}
