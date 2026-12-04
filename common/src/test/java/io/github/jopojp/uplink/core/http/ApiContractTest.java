package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Authentication;
import io.github.jopojp.uplink.core.auth.Authenticator;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.history.HistoryDatabase;
import io.github.jopojp.uplink.core.history.HistoryQueries;
import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.history.HistorySchema;
import io.github.jopojp.uplink.core.history.Tier;
import io.github.jopojp.uplink.core.integration.IntegrationStatus;
import io.github.jopojp.uplink.core.integration.flux.FluxNetwork;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.core.metrics.CounterAggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import io.github.jopojp.uplink.core.metrics.Metrics;
import io.github.jopojp.uplink.core.metrics.TickStats;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-0000000000b0");
    private static Router router;
    private static WebServer anonymous;
    private static WebServer authorized;
    private static EventHub events;
    private static Path historyDir;
    private static HistoryDatabase history;
    /** Query strings for GET routes that need parameters. */
    private static final Map<String, String> EXAMPLE_QUERIES =
            Map.of("/api/v1/history", "?series=dimension.tick_ms&dimension=minecraft%3Aoverworld&resolution=1s");

    @BeforeAll
    static void start() throws Exception {
        TickStats ticks = new TickStats();
        for (int i = 0; i < 3; i++) {
            ticks.tickStarted();
            ticks.tickEnded();
        }
        events = new EventHub();
        LiveEvents.start(events, ticks, TestFacts.world());
        historyDir = Files.createTempDirectory("uplink-contract");
        history = HistoryDatabase.open(historyDir.resolve("history.db"), HistorySchema.MIGRATIONS);
        HistoryRecorder recorder = HistoryRecorder.start(history, Tier.DEFAULTS, Instant.now(), "test");
        for (int i = 0; i < 3; i++) {
            recorder.recordSecond(
                    Instant.now(),
                    Map.of(
                            new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of()),
                            GaugeAggregate.EMPTY.add(20),
                            new HistoryRecorder.SeriesKey(Metrics.TICKS, Map.of()),
                            new CounterAggregate(20, 0, 20L * (i + 1)),
                            new HistoryRecorder.SeriesKey(
                                    Metrics.DIMENSION_TICK_MS, Map.of("dimension", "minecraft:overworld")),
                            HistogramAggregate.empty(Metrics.TICK_MS_V1).add(3).add(12)));
        }
        for (String network : List.of("1", "3")) { // own private network, foreign private network
            recorder.recordSecond(
                    Instant.now(),
                    Map.of(
                            new HistoryRecorder.SeriesKey(Metrics.FLUX_ENERGY_STORED, Map.of("network", network)),
                            GaugeAggregate.EMPTY.add(250_000)));
        }
        recorder.close(Instant.now());
        assertTrue(history.flush(java.time.Duration.ofSeconds(10)));
        HistoryQueries queries = new HistoryQueries(history, Tier.DEFAULTS, recorder::runtime);
        FluxState flux = new FluxState();
        flux.set(List.of(
                fluxNetwork(1, "Own base", TEST_PLAYER.id(), FluxNetwork.Security.PRIVATE),
                fluxNetwork(2, "Spawn grid", STRANGER, FluxNetwork.Security.PUBLIC),
                fluxNetwork(3, "Secret vault", STRANGER, FluxNetwork.Security.PRIVATE)));
        ApiServices services = new ApiServices(
                TestFacts.FACTS,
                ticks,
                TestFacts.world(),
                Optional.empty(),
                Optional.empty(),
                Optional.of(TestFacts.tokens()),
                principal -> false,
                events,
                TestFacts.settings(),
                Optional.of(queries),
                () -> List.of(new IntegrationStatus(
                        "fluxnetworks", "Flux Networks", "7.2.1.15", IntegrationStatus.State.ACTIVE, "")),
                flux);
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
    static void stop() throws Exception {
        events.close();
        anonymous.stop();
        authorized.stop();
        history.close();
        try (var files = Files.walk(historyDir)) {
            files.sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> path.toFile().delete());
        }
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
                HttpResponse<String> response =
                        send(authorized, "GET", route.path() + EXAMPLE_QUERIES.getOrDefault(route.path(), ""));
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
    void historyRejectsInvalidQueries() throws Exception {
        for (String query : List.of(
                "",
                "?series=nope",
                "?series=dimension.tick_ms",
                "?series=tps&dimension=minecraft%3Aoverworld",
                "?series=tps&from=10&to=5",
                "?series=tps&from=-1",
                "?series=tps&resolution=5m",
                "?series=tps&from=0&to=999999&resolution=1s")) {
            HttpResponse<String> response = send(authorized, "GET", "/api/v1/history" + query);
            assertEquals(400, response.statusCode(), query + ": " + response.body());
            ApiContract.assertMatches("GET", "/api/v1/history", response);
        }
    }

    @Test
    void historyStatsMatchTheSeriesType() throws Exception {
        for (String series : List.of("tps", "ticks")) {
            HttpResponse<String> response = send(authorized, "GET", "/api/v1/history?series=" + series);
            assertEquals(200, response.statusCode(), response.body());
            ApiContract.assertMatches("GET", "/api/v1/history", response);
            assertTrue(
                    response.body().contains(series.equals("tps") ? "\"mean\":20.0" : "\"rate\":20.0"),
                    response.body());
        }
    }

    private static FluxNetwork fluxNetwork(int id, String name, UUID owner, FluxNetwork.Security security) {
        return new FluxNetwork(
                id,
                name,
                0x3a7bd5,
                owner,
                null,
                security,
                Map.of(),
                new FluxNetwork.Statistics(1200, 900, 4000, 250_000, 2, 5, 1, 1, 35));
    }

    @Test
    void playersSeeOnlyTheirOwnAndPublicFluxNetworks() throws Exception {
        HttpResponse<String> response = send(authorized, "GET", "/api/v1/integrations/flux/networks");

        assertEquals(200, response.statusCode(), response.body());
        ApiContract.assertMatches("GET", "/api/v1/integrations/flux/networks", response);
        assertTrue(response.body().contains("\"Own base\"") && response.body().contains("\"yourAccess\":\"owner\""));
        assertTrue(response.body().contains("\"Spawn grid\"") && response.body().contains("\"yourAccess\":\"public\""));
        assertFalse(response.body().contains("Secret vault"), "a foreign private network leaked: " + response.body());
        assertFalse(response.body().contains("\"id\":3"), response.body());
    }

    @Test
    void fluxHistoryFollowsTheNetworkVisibility() throws Exception {
        HttpResponse<String> series = send(authorized, "GET", "/api/v1/history/series");
        assertTrue(series.body().contains("\"network\":\"1\""), series.body());
        assertFalse(series.body().contains("\"network\":\"3\""), "foreign network listed: " + series.body());

        HttpResponse<String> own = send(authorized, "GET", "/api/v1/history?series=flux.energy.stored&network=1");
        assertEquals(200, own.statusCode(), own.body());
        ApiContract.assertMatches("GET", "/api/v1/history", own);

        HttpResponse<String> foreign = send(authorized, "GET", "/api/v1/history?series=flux.energy.stored&network=3");
        assertEquals(403, foreign.statusCode(), foreign.body());
        ApiContract.assertMatches("GET", "/api/v1/history", foreign);
        assertFalse(foreign.body().contains("250000"));
    }

    @Test
    void historyIsUnavailableWhenOff() throws Exception {
        ApiServices off = new ApiServices(
                TestFacts.FACTS,
                new TickStats(),
                TestFacts.world(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                principal -> false,
                events,
                TestFacts.settings(),
                Optional.empty(),
                List::of,
                new FluxState());
        WebServer server = WebServers.start(
                WebServerConfig.defaults().withPort(0),
                ApiRoutes.create(
                        request -> Authentication.of(TEST_PLAYER),
                        (access, request) -> true,
                        RequestGuard.local(),
                        off));
        try {
            for (String path : List.of("/api/v1/history?series=tps", "/api/v1/history/series")) {
                HttpResponse<String> response = send(server, "GET", path);
                assertEquals(503, response.statusCode(), path);
                ApiContract.assertMatches("GET", path.split("\\?")[0], response);
            }
            HttpResponse<String> flux = send(server, "GET", "/api/v1/integrations/flux/networks");
            assertEquals(404, flux.statusCode(), "Flux is not active without the integration");
            ApiContract.assertMatches("GET", "/api/v1/integrations/flux/networks", flux);
        } finally {
            server.stop();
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
