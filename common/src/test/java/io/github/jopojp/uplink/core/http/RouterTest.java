package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Authenticator;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RouterTest {
    private static Request get(String path) {
        return new Request("GET", path, Map.of("host", "localhost"), new byte[0], "127.0.0.1");
    }

    private static String body(Response response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    @Test
    void dispatchesPublicRoute() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/api/v1/health", Access.PUBLIC, request -> Response.json(200, Map.of("status", "ok")));

        Response response = router.dispatch(get("/api/v1/health"));

        assertEquals(200, response.status());
        assertEquals("{\"status\":\"ok\"}", body(response));
    }

    @Test
    void unknownPathIsProblemNotFound() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());

        Response response = router.dispatch(get("/api/v1/nope"));

        assertEquals(404, response.status());
        assertEquals("application/problem+json", response.contentType());
        assertTrue(body(response).contains("\"title\":\"Not Found\""));
    }

    @Test
    void wrongMethodIsMethodNotAllowedWithAllowHeader() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/api/v1/health", Access.PUBLIC, request -> Response.json(200, Map.of()));

        Response response = router.dispatch(new Request(
                "POST",
                "/api/v1/health",
                Map.of("host", "localhost", "origin", "http://localhost", "x-uplink-csrf", "1"),
                new byte[0],
                "127.0.0.1"));

        assertEquals(405, response.status());
        assertEquals("GET", response.headers().get("Allow"));
    }

    @Test
    void nonPublicRoutesAreDeniedByDefault() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/api/v1/admin", Access.ADMIN, request -> Response.json(200, Map.of()));

        Response response = router.dispatch(get("/api/v1/admin"));

        assertEquals(401, response.status());
    }

    @Test
    void routeWithoutAccessIsRejectedAtRegistration() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());

        assertThrows(NullPointerException.class, () -> router.add("GET", "/x", null, request -> null));
    }

    @Test
    void duplicateRouteIsRejected() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/x", Access.PUBLIC, request -> Response.json(200, Map.of()));

        assertThrows(
                IllegalStateException.class,
                () -> router.add("GET", "/x", Access.PUBLIC, request -> Response.json(200, Map.of())));
    }

    @Test
    void handlerExceptionBecomesInternalServerErrorWithoutDetails() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/boom", Access.PUBLIC, request -> {
            throw new IllegalStateException("secret internals");
        });

        Response response = router.dispatch(get("/boom"));

        assertEquals(500, response.status());
        assertTrue(!body(response).contains("secret internals"));
    }

    @Test
    void listsRegisteredRoutesWithTheirAccess() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add("GET", "/a", Access.PUBLIC, request -> Response.json(200, Map.of()));
        router.add("POST", "/a", Access.ADMIN, request -> Response.json(200, Map.of()));

        assertEquals(
                List.of(
                        new Router.RouteInfo("GET", "/a", Access.PUBLIC),
                        new Router.RouteInfo("POST", "/a", Access.ADMIN)),
                router.routes());
    }

    @Test
    void matchesPathParameters() {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        router.add(
                "GET",
                "/api/v1/tokens/{id}",
                Access.PUBLIC,
                request -> Response.json(200, Map.of("id", request.pathParams().get("id"))));
        router.add("GET", "/api/v1/tokens/new", Access.PUBLIC, request -> Response.json(200, Map.of("exact", true)));

        assertEquals("{\"id\":\"ab12cd34\"}", body(router.dispatch(get("/api/v1/tokens/ab12cd34"))));
        assertEquals("{\"exact\":true}", body(router.dispatch(get("/api/v1/tokens/new"))), "exact paths win");
        assertEquals(404, router.dispatch(get("/api/v1/tokens/ab12cd34/more")).status());
        assertEquals(404, router.dispatch(get("/api/v1/tokens/")).status());
    }
}
