package io.github.jopojp.uplink.core.http;

/**
 * Builds the router with every API route. The mod and the contract tests both use this, so the
 * tests cover exactly the routes the server exposes.
 */
public final class ApiRoutes {
    private ApiRoutes() {}

    public static Router create(Authorizer authorizer, ApiServices services) {
        Router router = new Router(authorizer);
        SystemRoutes.register(router);
        ServerRoutes.register(router, services);
        return router;
    }
}
