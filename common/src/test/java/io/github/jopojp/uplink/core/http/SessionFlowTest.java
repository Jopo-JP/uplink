package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.auth.OperatorLevels;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.RoleAuthorizer;
import io.github.jopojp.uplink.core.auth.SessionAuthenticator;
import io.github.jopojp.uplink.core.auth.SessionStore;
import io.github.jopojp.uplink.core.auth.Sessions;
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
import java.util.Map;
import java.util.Optional;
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
    private WebServer server;

    @BeforeEach
    void start() throws Exception {
        grants = AdminGrants.load(dir.resolve("admins.json"), Runnable::run);
        SessionStore store = SessionStore.load(dir.resolve("sessions.json"), Runnable::run);
        sessions = new Sessions(store, new SecretHasher(InstanceKey.generate(), KeyPurpose.SESSION), Clock.systemUTC());
        RoleAuthorizer authorizer = new RoleAuthorizer(operators, grants);
        Router router = ApiRoutes.create(
                new SessionAuthenticator(sessions, authorizer::isAdmin),
                authorizer,
                RequestGuard.local(),
                new ApiServices(new TickStats(), Optional.of(sessions), authorizer::isAdmin));
        server = WebServers.start(WebServerConfig.defaults().withPort(0), router);
    }

    @AfterEach
    void stop() {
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
}
