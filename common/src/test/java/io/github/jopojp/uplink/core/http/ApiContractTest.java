package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Contract tests: the real router and web server against {@code api/openapi.yaml}. */
class ApiContractTest {
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static Router router;
    private static WebServer server;

    @BeforeAll
    static void start() throws Exception {
        router = ApiRoutes.create(Authorizer.publicOnly());
        server = WebServers.start(WebServerConfig.defaults().withPort(0), router);
    }

    @AfterAll
    static void stop() {
        server.stop();
    }

    private static HttpResponse<String> send(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void everyOperationDeclaresWhoMayCallIt() {
        for (ApiContract.Operation operation : ApiContract.operations()) {
            assertNotNull(operation.access(), operation + " has no x-uplink-access");
        }
    }

    @Test
    void routesAndSpecDescribeTheSameOperationsAndAccess() {
        Set<ApiContract.Operation> fromRouter = router.routes().stream()
                .map(route -> new ApiContract.Operation(
                        route.method(), route.path(), route.access().name().toLowerCase(Locale.ROOT)))
                .collect(Collectors.toSet());

        assertEquals(Set.copyOf(ApiContract.operations()), fromRouter);
    }

    @Test
    void publicGetRoutesMatchTheSpec() throws Exception {
        for (Router.RouteInfo route : router.routes()) {
            if (route.method().equals("GET") && route.access() == Access.PUBLIC) {
                ApiContract.assertMatches("GET", route.path(), send("GET", route.path()));
            }
        }
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        HttpResponse<String> notFound = send("GET", "/api/v1/does-not-exist");
        HttpResponse<String> notAllowed = send("DELETE", "/api/v1/health");

        assertEquals(404, notFound.statusCode());
        assertEquals(405, notAllowed.statusCode());
        ApiContract.assertValid("/components/schemas/Problem", notFound.body());
        ApiContract.assertValid("/components/schemas/Problem", notAllowed.body());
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
