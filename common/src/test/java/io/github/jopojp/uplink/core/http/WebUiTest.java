package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Authenticator;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The bundled web UI, served next to the API by the real router and web server. */
class WebUiTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private WebServer server;

    @BeforeEach
    void start() throws Exception {
        WebUi ui = WebUi.load(WebUiTest.class, "test-web");
        Router router = new Router(Authenticator.none(), Authorizer.publicOnly(), RequestGuard.local(), ui);
        SystemRoutes.register(router);
        server = WebServers.start(WebServerConfig.defaults().withPort(0), router);
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpResponse<byte[]> get(String path, String... headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
        for (int i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static String text(HttpResponse<byte[]> response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    @Test
    void rootServesTheAppWithStrictSecurityHeaders() throws Exception {
        HttpResponse<byte[]> response = get("/");

        assertEquals(200, response.statusCode());
        assertEquals(
                "text/html; charset=utf-8",
                response.headers().firstValue("Content-Type").orElseThrow());
        assertTrue(text(response).contains("<div id=\"root\">"));
        String csp = response.headers().firstValue("Content-Security-Policy").orElseThrow();
        assertTrue(csp.contains("default-src 'self'"), csp);
        assertTrue(csp.contains("frame-ancestors 'none'"), csp);
        assertFalse(csp.contains("unsafe-eval"), csp);
        assertEquals("no-cache", response.headers().firstValue("Cache-Control").orElseThrow());
        assertEquals("DENY", response.headers().firstValue("X-Frame-Options").orElseThrow());
    }

    @Test
    void unknownPagesFallBackToTheAppForClientSideRouting() throws Exception {
        HttpResponse<byte[]> response = get("/server/players");

        assertEquals(200, response.statusCode());
        assertTrue(text(response).contains("<div id=\"root\">"));
    }

    @Test
    void hashedAssetsAreCachedForeverAndGzipped() throws Exception {
        HttpResponse<byte[]> plain = get("/assets/app-1a2b3c.js");
        HttpResponse<byte[]> gzipped = get("/assets/app-1a2b3c.js", "Accept-Encoding", "gzip, br");

        assertEquals(200, plain.statusCode());
        assertEquals(
                "text/javascript; charset=utf-8",
                plain.headers().firstValue("Content-Type").orElseThrow());
        assertEquals(
                "public, max-age=31536000, immutable",
                plain.headers().firstValue("Cache-Control").orElseThrow());
        assertTrue(plain.headers().firstValue("Content-Encoding").isEmpty());
        assertEquals("gzip", gzipped.headers().firstValue("Content-Encoding").orElseThrow());
        assertEquals("Accept-Encoding", gzipped.headers().firstValue("Vary").orElseThrow());
        assertTrue(gzipped.body().length < plain.body().length);
        byte[] unzipped = new GZIPInputStream(new ByteArrayInputStream(gzipped.body())).readAllBytes();
        assertEquals(text(plain), new String(unzipped, StandardCharsets.UTF_8));
    }

    @Test
    void binaryAssetsHaveTheirTypeAndNoCharset() throws Exception {
        HttpResponse<byte[]> font = get("/assets/font-9z8y.woff2", "Accept-Encoding", "gzip");

        assertEquals("font/woff2", font.headers().firstValue("Content-Type").orElseThrow());
        assertTrue(
                font.headers().firstValue("Content-Encoding").isEmpty(), "already compressed formats stay as they are");
    }

    @Test
    void missingAssetsAreNotAnsweredWithTheApp() throws Exception {
        assertEquals(404, get("/assets/missing.js").statusCode());
        assertEquals(404, get("/assets/../index.html").statusCode());
    }

    @Test
    void theApiIsUnaffected() throws Exception {
        assertEquals(200, get("/api/v1/health").statusCode());
        HttpResponse<byte[]> missing = get("/api/v1/nope");
        assertEquals(404, missing.statusCode());
        assertEquals(
                "application/problem+json; charset=utf-8",
                missing.headers().firstValue("Content-Type").orElseThrow());
    }

    @Test
    void withoutABundledUiThereIsNoFallback() throws Exception {
        WebUi none = WebUi.load(WebUiTest.class, "no-such-dir");

        assertTrue(none.isEmpty());
    }
}
