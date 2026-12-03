package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.http.Request;
import java.util.List;

/** Finds out who sent a request, e.g. from its session cookie. */
@FunctionalInterface
public interface Authenticator {
    Authentication authenticate(Request request);

    /**
     * Who sent the request, without side effects (no session rotation, no last-seen update). Used
     * to re-authorize long-lived responses such as event streams.
     */
    default Authentication recheck(Request request) {
        Authentication authentication = authenticate(request);
        return new Authentication(authentication.principal(), authentication.token(), List.of());
    }

    /** Recognizes nobody; every request is anonymous. */
    static Authenticator none() {
        return request -> Authentication.anonymous();
    }
}
