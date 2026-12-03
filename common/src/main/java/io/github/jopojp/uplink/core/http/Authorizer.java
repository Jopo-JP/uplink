package io.github.jopojp.uplink.core.http;

/** Decides whether a request may use a route with the given access level. */
@FunctionalInterface
public interface Authorizer {
    boolean permits(Access access, Request request);

    /** Default-deny until authentication exists: only {@link Access#PUBLIC} routes are allowed. */
    static Authorizer publicOnly() {
        return (access, request) -> access == Access.PUBLIC;
    }
}
