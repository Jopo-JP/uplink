package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.BearerAuthenticator;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.OperatorLevels;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.RoleAuthorizer;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.auth.SessionAuthenticator;
import io.github.jopojp.uplink.core.auth.Sessions;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.security.InstanceKey;
import io.github.jopojp.uplink.core.security.KeyPurpose;
import io.github.jopojp.uplink.core.security.SecretHasher;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Sessions end to end: real authenticator, authorizer, router and web server. */
class SessionFlowTest {
    private static final Principal ALEX =
            new Principal(UUID.fromString("00000000-0000-0000-0000-00000000a1e4"), "Alex");

    @TempDir
    Path dir;

    private final HttpClient client = HttpClient.newHttpClient();
    private final OperatorLevels operators = new OperatorLevels();
    private AdminGrants grants;
    private Sessions sessions;
    private final LoginChallenges login = new LoginChallenges(Clock.systemUTC());
    private final TickStats ticks = new TickStats();
    private EventHub events;
    private ApiTokens tokens;
    private WebServer server;

    @BeforeEach
    void start() throws Exception {
        events = new EventHub();
        LiveEvents.start(events, ticks, TestFacts.world());
        grants = AdminGrants.load(dir.resolve("admins.json"), Runnable::run);
        CredentialStore store = CredentialStore.load(dir.resolve("credentials.json"), Runnable::run);
        InstanceKey key = InstanceKey.generate();
        sessions = new Sessions(store, new SecretHasher(key, KeyPurpose.SESSION), Clock.systemUTC());
        tokens = new ApiTokens(store, new SecretHasher(key, KeyPurpose.API_TOKEN), Clock.systemUTC());
        RoleAuthorizer authorizer = new RoleAuthorizer(operators, grants);
        Router router = ApiRoutes.create(
                new BearerAuthenticator(tokens, new SessionAuthenticator(sessions, authorizer::isAdmin)),
                authorizer,
                RequestGuard.local(),
                new ApiServices(
                        TestFacts.FACTS,
                        ticks,
                        TestFacts.world(),
                        Optional.of(sessions),
                        Optional.of(login),
                        Optional.of(tokens),
                        authorizer::isAdmin,
                        events,
                        TestFacts.settings(),
                        Optional.empty(),
                        List::of,
                        new FluxState()));
        server = WebServers.start(WebServerConfig.defaults().withPort(0), router);
    }

    @AfterEach
    void stop() {
        events.close();
        server.stop();
    }

    private HttpResponse<String> send(String method, String path, String cookie) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://127.0.0.1:" + server.port())
                .header("X-Uplink-CSRF", "1");
        if (cookie != null) {
            builder.header("Cookie", "uplink_session=" + cookie);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void sessionCookieAuthenticatesUntilLogout() throws Exception {
        String secret = sessions.issue(ALEX, false);

        assertEquals(401, send("GET", "/api/v1/session", null).statusCode());
        HttpResponse<String> me = send("GET", "/api/v1/session", secret);
        assertEquals(200, me.statusCode());
        assertTrue(me.body().contains("\"name\":\"Alex\""));
        assertTrue(me.body().contains("\"role\":\"player\""));
        assertEquals(200, send("GET", "/api/v1/server/tick", secret).statusCode());

        assertEquals(204, send("DELETE", "/api/v1/session", secret).statusCode());
        assertEquals(401, send("GET", "/api/v1/session", secret).statusCode());
    }

    @Test
    void invalidCookieIsClearedInTheBrowser() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/session", "forged");

        assertEquals(401, response.statusCode());
        assertTrue(response.headers().firstValue("Set-Cookie").orElse("").contains("Max-Age=0"));
    }

    @Test
    void becomingAdminRotatesTheSession() throws Exception {
        String secret = sessions.issue(ALEX, false);
        grants.grant(ALEX.id(), ALEX.name(), "console", Instant.now());
        operators.update(Map.of(ALEX.id(), 4));

        HttpResponse<String> response = send("GET", "/api/v1/session", secret);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"role\":\"admin\""));
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(cookie.contains("HttpOnly") && cookie.contains("SameSite=Strict"), cookie);
        String rotated = cookie.substring("uplink_session=".length(), cookie.indexOf(';'));
        assertEquals(401, send("GET", "/api/v1/session", secret).statusCode(), "old id is invalid");
        assertEquals(200, send("GET", "/api/v1/session", rotated).statusCode());
    }

    private HttpResponse<String> post(String path, String cookies) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .POST(HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://127.0.0.1:" + server.port())
                .header("X-Uplink-CSRF", "1");
        if (cookies != null) {
            builder.header("Cookie", cookies);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String cookieValue(HttpResponse<String> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(cookie -> cookie.startsWith(name + "="))
                .map(cookie -> cookie.substring(name.length() + 1, cookie.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + name + " cookie in " + response.headers()));
    }

    @Test
    void loginByCodeEndToEnd() throws Exception {
        HttpResponse<String> challenge = post("/api/v1/login/challenges", null);
        assertEquals(201, challenge.statusCode(), challenge.body());
        ApiContract.assertMatches("POST", "/api/v1/login/challenges", challenge);
        String loginCookie = "uplink_login=" + cookieValue(challenge, "uplink_login");
        String code = challenge.body().replaceAll(".*\"code\":\"([A-Z0-9]{6})\".*", "$1");

        HttpResponse<String> pending = post("/api/v1/login/session", loginCookie);
        assertEquals(202, pending.statusCode());
        ApiContract.assertMatches("POST", "/api/v1/login/session", pending);

        // The player types /uplink link <code> in game.
        assertTrue(login.link(code, ALEX) instanceof LoginChallenges.LinkSucceeded);

        HttpResponse<String> done = post("/api/v1/login/session", loginCookie);
        assertEquals(200, done.statusCode());
        ApiContract.assertMatches("POST", "/api/v1/login/session", done);
        String session = cookieValue(done, "uplink_session");
        assertEquals("", cookieValue(done, "uplink_login"), "the login cookie is deleted");

        assertEquals(200, send("GET", "/api/v1/session", session).statusCode());
        HttpResponse<String> again = post("/api/v1/login/session", loginCookie);
        assertEquals(410, again.statusCode(), "a challenge logs in only once");
        ApiContract.assertMatches("POST", "/api/v1/login/session", again);
    }

    @Test
    void loginEndpointsNeedCsrfHeaders() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + "/api/v1/login/challenges"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        assertEquals(
                403, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void tooManyChallengesAreRejected() throws Exception {
        for (int i = 0; i < LoginChallenges.MAX_CHALLENGES_PER_IP; i++) {
            assertEquals(201, post("/api/v1/login/challenges", null).statusCode());
        }

        HttpResponse<String> limited = post("/api/v1/login/challenges", null);

        assertEquals(429, limited.statusCode());
        assertTrue(limited.headers().firstValue("Retry-After").isPresent());
        ApiContract.assertMatches("POST", "/api/v1/login/challenges", limited);
    }

    @Test
    void logoutClosesTheEventStream() throws Exception {
        String secret = sessions.issue(ALEX, false);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/api/v1/events"))
                .header("Cookie", "uplink_session=" + secret)
                .build();
        HttpResponse<java.io.InputStream> stream = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, stream.statusCode());
        java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(stream.body(), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("retry: 5000", reader.readLine());

        assertEquals(204, send("DELETE", "/api/v1/session", secret).statusCode());

        // After revocation no further events arrive and the server ends the stream.
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        String line;
        int events = 0;
        while ((line = reader.readLine()) != null) {
            if (line.startsWith("event:")) {
                events++;
            }
            assertTrue(System.nanoTime() < deadline, "stream was not closed after logout");
        }
        // On connect a stream gets the latest value of each event (tick, players, dimensions, jvm); at
        // most one more tick can be queued before the logout takes effect.
        assertTrue(events <= 5, "at most the events queued before logout: " + events);
        // The stream ends before the hub drops the connection, so wait for that briefly.
        long dropDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(2);
        while (this.events.connectionCount() > 0 && System.nanoTime() < dropDeadline) {
            Thread.sleep(10);
        }
        assertEquals(0, this.events.connectionCount());
    }

    @Test
    void anonymousEventStreamIsRejected() throws Exception {
        assertEquals(401, send("GET", "/api/v1/events", null).statusCode());
    }

    private HttpResponse<String> withToken(String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .header("Authorization", "Bearer " + token)
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void apiTokensReachOnlyRoutesWithTheirScope() throws Exception {
        String token = tokens.create("grafana", Set.of(Scopes.SERVER_READ), "Alex", Optional.empty())
                .token();

        assertEquals(200, withToken("/api/v1/server/tick", token).statusCode());
        assertEquals(200, withToken("/api/v1/server/players", token).statusCode());
        assertEquals(401, withToken("/api/v1/session", token).statusCode(), "a token is not a player");
        assertEquals(401, withToken("/api/v1/server/mods", token).statusCode(), "admin routes have no scope");
        assertEquals(401, withToken("/api/v1/server/tick", token + "x").statusCode());
        assertEquals(
                401,
                send("GET", "/api/v1/server/tick?access_token=" + token, null).statusCode(),
                "tokens only count in the Authorization header");
    }

    @Test
    void revokingATokenClosesItsEventStream() throws Exception {
        ApiTokens.Created created = tokens.create("stream", Set.of(Scopes.SERVER_READ), "Alex", Optional.empty());
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/api/v1/events"))
                .header("Authorization", "Bearer " + created.token())
                .build();
        HttpResponse<java.io.InputStream> stream = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, stream.statusCode());
        java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(stream.body(), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("retry: 5000", reader.readLine());

        tokens.revoke(created.info().id());

        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while (reader.readLine() != null) {
            assertTrue(System.nanoTime() < deadline, "stream was not closed after the token was revoked");
        }
    }

    private HttpResponse<String> json(String method, String path, String cookie, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .header("Origin", "http://127.0.0.1:" + server.port())
                .header("X-Uplink-CSRF", "1")
                .header("Content-Type", "application/json")
                .header("Cookie", "uplink_session=" + cookie)
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void adminsManageTokensInTheApi() throws Exception {
        grants.grant(ALEX.id(), ALEX.name(), "console", Instant.now());
        operators.update(Map.of(ALEX.id(), 4));
        String admin = sessions.issue(ALEX, true);

        HttpResponse<String> created = json(
                "POST",
                "/api/v1/tokens",
                admin,
                "{\"name\":\"grafana\",\"scopes\":[\"server:read\"],\"expiresInDays\":30}");
        assertEquals(201, created.statusCode(), created.body());
        ApiContract.assertMatches("POST", "/api/v1/tokens", created);
        String token = created.body().replaceAll(".*\"token\":\"(uplink_[^\"]+)\".*", "$1");
        String id = token.substring("uplink_".length(), "uplink_".length() + 8);
        assertEquals(200, withToken("/api/v1/server/tick", token).statusCode());

        HttpResponse<String> list = send("GET", "/api/v1/tokens", admin);
        assertEquals(200, list.statusCode());
        ApiContract.assertMatches("GET", "/api/v1/tokens", list);
        assertTrue(list.body().contains(id) && !list.body().contains(token), "the list never contains tokens");

        assertEquals(
                400,
                json("POST", "/api/v1/tokens", admin, "{\"name\":\"x\",\"scopes\":[\"admin\"]}")
                        .statusCode());
        assertEquals(400, json("POST", "/api/v1/tokens", admin, "not json").statusCode());

        HttpResponse<String> revoked = json("DELETE", "/api/v1/tokens/" + id, admin, "");
        assertEquals(204, revoked.statusCode());
        ApiContract.assertMatches("DELETE", "/api/v1/tokens/{id}", revoked);
        assertEquals(401, withToken("/api/v1/server/tick", token).statusCode());
        assertEquals(404, json("DELETE", "/api/v1/tokens/" + id, admin, "").statusCode());
    }

    @Test
    void playersCannotManageTokens() throws Exception {
        String player = sessions.issue(ALEX, false);

        assertEquals(401, send("GET", "/api/v1/tokens", player).statusCode());
        assertEquals(
                401,
                json("POST", "/api/v1/tokens", player, "{\"name\":\"x\",\"scopes\":[\"server:read\"]}")
                        .statusCode());
    }

    @Test
    void playersKeepTheirOwnSettings() throws Exception {
        String alex = sessions.issue(ALEX, false);
        String steve = sessions.issue(new Principal(UUID.randomUUID(), "Steve"), false);

        HttpResponse<String> defaults = send("GET", "/api/v1/me/settings", alex);
        assertEquals(200, defaults.statusCode());
        ApiContract.assertMatches("GET", "/api/v1/me/settings", defaults);

        HttpResponse<String> saved =
                json("PUT", "/api/v1/me/settings", alex, "{\"theme\":\"dark\",\"startPage\":\"dimensions\"}");
        assertEquals(200, saved.statusCode());
        ApiContract.assertMatches("PUT", "/api/v1/me/settings", saved);
        assertTrue(send("GET", "/api/v1/me/settings", alex).body().contains("\"theme\":\"dark\""));
        assertTrue(send("GET", "/api/v1/me/settings", steve).body().contains("\"theme\":\"system\""));

        assertEquals(
                400,
                json("PUT", "/api/v1/me/settings", alex, "{\"theme\":\"purple\",\"startPage\":\"overview\"}")
                        .statusCode());
        assertEquals(
                400,
                json("PUT", "/api/v1/me/settings", alex, "{\"theme\":\"dark\",\"startPage\":\"overview\",\"x\":1}")
                        .statusCode());
        assertEquals(
                400,
                json("PUT", "/api/v1/me/settings", alex, "{\"theme\":\"dark\"}").statusCode());
    }
}
