package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Authentication;
import io.github.jopojp.uplink.core.auth.Authenticator;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.metrics.TickStats;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Contract tests: the real router and web server against {@code api/openapi.yaml}. One server uses
 * the production authorizer (anonymous requests), the other allows everything so that the bodies
 * of protected routes can be checked too.
 */
class ApiContractTest {
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final Principal TEST_PLAYER =
            new Principal(UUID.fromString("00000000-0000-0000-0000-00000000a1e4"), "Alex");
    private static Router router;
    private static WebServer anonymous;
    private static WebServer authorized;
    private static EventHub events;

    @BeforeAll
    static void start() throws Exception {
        TickStats ticks = new TickStats();
        for (int i = 0; i < 3; i++) {
            ticks.tickStarted();
            ticks.tickEnded();
        }
        events = new EventHub();
        LiveEvents.start(events, ticks, TestFacts.world());
        ApiServices services = new ApiServices(
                TestFacts.FACTS,
                ticks,
                TestFacts.world(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(TestFacts.tokens()),
                principal -> false,
                events,
                TestFacts.settings());
        router = ApiRoutes.create(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local(), services);
        anonymous = WebServers.start(WebServerConfig.defaults().withPort(0), router);
        authorized = WebServers.start(
                WebServerConfig.defaults().withPort(0),
                ApiRoutes.create(
                        request -> Authentication.of(TEST_PLAYER),
                        (access, request) -> true,
                        RequestGuard.local(),
                        services));
    }

    @AfterAll
    static void stop() {
        events.close();
        anonymous.stop();
        authorized.stop();
    }

    private static HttpResponse<String> send(String method, String path) throws Exception {
        return send(anonymous, method, path);
    }

    private static HttpResponse<String> send(WebServer server, String method, String path, String... headers)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
        for (int i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        HttpRequest request =
                builder.method(method, HttpRequest.BodyPublishers.noBody()).build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void everyOperationDeclaresWhoMayCallIt() {
        for (ApiContract.Operation operation : ApiContract.operations()) {
            assertNotNull(operation.access(), operation + " has no x-uplink-access");
            assertEquals(
                    operation.access().equals("public"),
                    ApiContract.documentedAsAnonymous(operation),
                    operation + ": only public operations may have `security: []`");
            assertEquals(
                    operation.scope() != null,
                    ApiContract.acceptsTokens(operation),
                    operation + ": operations with x-uplink-scopes, and only those, list apiToken in security");
        }
    }

    @Test
    void routesAndSpecDescribeTheSameOperationsAndAccess() {
        Set<ApiContract.Operation> fromRouter = router.routes().stream()
                .map(route -> new ApiContract.Operation(
                        route.method(), route.path(), route.access().name().toLowerCase(Locale.ROOT), route.scope()))
                .collect(Collectors.toSet());

        assertEquals(Set.copyOf(ApiContract.operations()), fromRouter);
    }

    @Test
    void getRoutesMatchTheSpec() throws Exception {
        for (Router.RouteInfo route : router.routes()) {
            if (route.method().equals("GET") && !ApiContract.isEventStream("GET", route.path())) {
                HttpResponse<String> response = send(authorized, "GET", route.path());
                assertEquals(200, response.statusCode(), route + ": " + response.body());
                ApiContract.assertMatches("GET", route.path(), response);
            }
        }
    }

    @Test
    void protectedRoutesRejectAnonymousRequests() throws Exception {
        for (Router.RouteInfo route : router.routes()) {
            if (route.access() != Access.PUBLIC) {
                String path = route.path().replaceAll("\\{[^}]+}", "example");
                HttpResponse<String> response = send(anonymous, route.method(), path, csrfHeaders(anonymous));
                assertEquals(401, response.statusCode(), route.toString());
                ApiContract.assertMatches(route.method(), route.path(), response);
            }
        }
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        HttpResponse<String> notFound = send("GET", "/api/v1/does-not-exist");
        HttpResponse<String> forbidden = send("DELETE", "/api/v1/health");
        HttpResponse<String> notAllowed = send(
                anonymous,
                "DELETE",
                "/api/v1/health",
                "Origin",
                "http://127.0.0.1:" + anonymous.port(),
                "X-Uplink-CSRF",
                "1");

        assertEquals(404, notFound.statusCode());
        assertEquals(403, forbidden.statusCode(), "writes without Origin and CSRF header are rejected");
        assertEquals(405, notAllowed.statusCode());
        for (HttpResponse<String> response : List.of(notFound, forbidden, notAllowed)) {
            ApiContract.assertValid("/components/schemas/Problem", response.body());
        }
    }

    @Test
    void logoutClearsTheSessionCookie() throws Exception {
        HttpResponse<String> response = send(authorized, "DELETE", "/api/v1/session", csrfHeaders(authorized));

        assertEquals(204, response.statusCode());
        ApiContract.assertMatches("DELETE", "/api/v1/session", response);
        assertTrue(response.headers().allValues("Set-Cookie").stream()
                .anyMatch(cookie -> cookie.startsWith("uplink_session=;") && cookie.contains("Max-Age=0")));
    }

    private static String[] csrfHeaders(WebServer server) {
        return new String[] {"Origin", "http://127.0.0.1:" + server.port(), "X-Uplink-CSRF", "1"};
    }

    @Test
    void eventStreamStartsWithRetryAndCurrentValues() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + authorized.port() + "/api/v1/events"))
                .header("Accept", "text/event-stream")
                .build();
        HttpResponse<java.util.stream.Stream<String>> response =
                CLIENT.send(request, HttpResponse.BodyHandlers.ofLines());

        assertEquals(200, response.statusCode());
        assertEquals(
                "text/event-stream",
                response.headers().firstValue("Content-Type").orElse("").split(";")[0]);
        try (java.util.stream.Stream<String> lines = response.body()) {
            List<String> first = lines.limit(5).toList();
            assertEquals("retry: 5000", first.get(0));
            assertEquals("event: server.tick", first.get(2));
            assertTrue(first.get(3).startsWith("data: "), first.toString());
            ApiContract.assertValid(
                    "/components/schemas/TickStatus", first.get(3).substring("data: ".length()));
        }
    }

    @Test
    void corsStaysOff() throws Exception {
        HttpResponse<String> response = send(anonymous, "GET", "/api/v1/health", "Origin", "http://evil.example");

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().map().keySet().stream()
                .noneMatch(name -> name.toLowerCase(Locale.ROOT).startsWith("access-control-")));
    }

    @Test
    void validatorRejectsBodiesThatDoNotMatch() {
        // Guards the harness itself: $ref resolution and const must be enforced.
        String health = "/paths/~1api~1v1~1health/get/responses/200/content/application~1json/schema";

        assertFalse(ApiContract.errors(health, "{\"status\":\"broken\"}").isEmpty());
        assertFalse(ApiContract.errors(health, "{\"status\":\"ok\",\"version\":\"1\"}")
                .isEmpty());
        assertFalse(ApiContract.errors("/components/schemas/Problem", "{\"title\":\"x\"}")
                .isEmpty());
    }
}
