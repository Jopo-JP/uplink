package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Authenticator;

/**
 * Builds the router with every API route. The mod and the contract tests both use this, so the
 * tests cover exactly the routes the server exposes.
 */
public final class ApiRoutes {
    private ApiRoutes() {}

    public static Router create(
            Authenticator authenticator, Authorizer authorizer, RequestGuard guard, ApiServices services) {
        Router router = new Router(authenticator, authorizer, guard);
        SystemRoutes.register(router);
        ServerRoutes.register(router, services);
        SessionRoutes.register(router, services);
        LoginRoutes.register(router, services);
        EventRoutes.register(router, services);
        return router;
    }
}
