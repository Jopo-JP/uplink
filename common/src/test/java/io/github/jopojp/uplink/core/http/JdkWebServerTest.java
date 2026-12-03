package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Authenticator;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdkWebServerTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private WebServer server;

    @BeforeEach
    void start() throws Exception {
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local());
        SystemRoutes.register(router);
        router.add(
                "POST", "/echo", Access.PUBLIC, request -> Response.json(200, Map.of("bytes", request.body().length)));
        server = WebServers.start(WebServerConfig.defaults().withPort(0).withMaxRequestBytes(16), router);
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpRequest.Builder withCsrf(HttpRequest.Builder builder) {
        return builder.header("Origin", "http://127.0.0.1:" + server.port()).header("X-Uplink-CSRF", "1");
    }

    private HttpResponse<String> send(HttpRequest.Builder builder, String path) throws Exception {
        return client.send(
                builder.uri(URI.create("http://127.0.0.1:" + server.port() + path))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void servesHealth() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder().GET(), "/api/v1/health");

        assertEquals(200, response.statusCode());
        assertEquals("{\"status\":\"ok\"}", response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals(
                "nosniff",
                response.headers().firstValue("X-Content-Type-Options").orElse(""));
    }

    @Test
    void unknownPathIsProblemJson() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder().GET(), "/missing");

        assertEquals(404, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"));
    }

    @Test
    void acceptsBodyWithinLimit() throws Exception {
        HttpResponse<String> response = send(
                withCsrf(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString("0123456789"))), "/echo");

        assertEquals(200, response.statusCode());
        assertEquals("{\"bytes\":10}", response.body());
    }

    @Test
    void rejectsBodyOverLimit() throws Exception {
        HttpResponse<String> response = send(
                withCsrf(HttpRequest.newBuilder().POST(HttpRequest.BodyPublishers.ofString("x".repeat(17)))), "/echo");

        assertEquals(413, response.statusCode());
    }

    @Test
    void stopReleasesThePort() throws Exception {
        int port = server.port();
        server.stop();

        try (ServerSocket socket = new ServerSocket(port)) {
            assertEquals(port, socket.getLocalPort());
        }
    }
}
