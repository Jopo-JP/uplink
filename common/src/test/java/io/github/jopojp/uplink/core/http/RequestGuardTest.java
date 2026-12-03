package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RequestGuardTest {
    private static final RequestGuard LOCAL = new RequestGuard(Optional.empty(), TrustedProxies.none());
    private static final RequestGuard PROXIED = new RequestGuard(
            Optional.of(URI.create("https://mc.example.com")), TrustedProxies.parse(List.of("172.18.0.0/16")));

    private static Request request(String method, String peer, String... headers) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < headers.length; i += 2) {
            map.put(headers[i], headers[i + 1]);
        }
        return new Request(method, "/api/v1/x", map, new byte[0], peer);
    }

    private static int status(RequestGuard guard, Request request) {
        return guard.check(request).rejection().map(Response::status).orElse(0);
    }

    @Test
    void acceptsLocalhostAndIpLiterals() {
        assertEquals(0, status(LOCAL, request("GET", "127.0.0.1", "host", "localhost:25580")));
        assertEquals(0, status(LOCAL, request("GET", "127.0.0.1", "host", "127.0.0.1:25580")));
        assertEquals(0, status(LOCAL, request("GET", "192.168.7.20", "host", "192.168.7.13:25580")));
        assertEquals(0, status(LOCAL, request("GET", "::1", "host", "[::1]:25580")));
    }

    @Test
    void rejectsUnknownHostNamesAgainstDnsRebinding() {
        assertEquals(400, status(LOCAL, request("GET", "127.0.0.1", "host", "evil.example:25580")));
        assertEquals(400, status(LOCAL, request("GET", "127.0.0.1")));
    }

    @Test
    void acceptsThePublicUrlHost() {
        RequestGuard guard =
                new RequestGuard(Optional.of(URI.create("http://mc.example.com:25580")), TrustedProxies.none());

        assertEquals(0, status(guard, request("GET", "10.0.0.5", "host", "mc.example.com:25580")));
        assertEquals(0, status(guard, request("GET", "10.0.0.5", "host", "MC.example.com:25580")));
        assertEquals(400, status(guard, request("GET", "10.0.0.5", "host", "other.example.com")));
    }

    @Test
    void ignoresForwardedHeadersFromUntrustedPeers() {
        RequestGuard.Result result = PROXIED.check(request(
                "GET",
                "203.0.113.9",
                "host",
                "203.0.113.1",
                "x-forwarded-for",
                "1.2.3.4",
                "x-forwarded-proto",
                "https"));

        assertTrue(result.rejection().isEmpty());
        assertEquals(new ClientInfo("203.0.113.9", false, "203.0.113.1"), result.client());
    }

    @Test
    void usesForwardedHeadersFromTrustedProxies() {
        RequestGuard.Result result = PROXIED.check(request(
                "GET",
                "172.18.0.2",
                "host",
                "uplink:25580",
                "x-forwarded-for",
                "6.6.6.6, 198.51.100.7, 172.18.0.3",
                "x-forwarded-proto",
                "https",
                "x-forwarded-host",
                "mc.example.com"));

        assertTrue(result.rejection().isEmpty());
        // Rightmost address that is not a trusted proxy; anything left of it could be forged.
        assertEquals(new ClientInfo("198.51.100.7", true, "mc.example.com"), result.client());
    }

    @Test
    void writesNeedMatchingOriginAndCsrfHeader() {
        assertEquals(403, status(LOCAL, request("POST", "127.0.0.1", "host", "localhost:25580")));
        assertEquals(403, status(LOCAL, request("POST", "127.0.0.1", "host", "localhost:25580", "x-uplink-csrf", "1")));
        assertEquals(
                403,
                status(
                        LOCAL,
                        request(
                                "POST",
                                "127.0.0.1",
                                "host",
                                "localhost:25580",
                                "origin",
                                "null",
                                "x-uplink-csrf",
                                "1")));
        assertEquals(
                403,
                status(
                        LOCAL,
                        request(
                                "POST",
                                "127.0.0.1",
                                "host",
                                "localhost:25580",
                                "origin",
                                "http://evil.example",
                                "x-uplink-csrf",
                                "1")));
        assertEquals(
                403,
                status(
                        LOCAL,
                        request("POST", "127.0.0.1", "host", "localhost:25580", "origin", "http://localhost:25580")));
        assertEquals(
                0,
                status(
                        LOCAL,
                        request(
                                "POST",
                                "127.0.0.1",
                                "host",
                                "localhost:25580",
                                "origin",
                                "http://localhost:25580",
                                "x-uplink-csrf",
                                "1")));
    }

    @Test
    void behindAProxyTheOriginMustBeThePublicUrl() {
        String[] base = {
            "host",
            "uplink:25580",
            "x-forwarded-proto",
            "https",
            "x-forwarded-host",
            "mc.example.com",
            "x-uplink-csrf",
            "1"
        };

        assertEquals(0, status(PROXIED, withOrigin("https://mc.example.com", base)));
        assertEquals(403, status(PROXIED, withOrigin("http://mc.example.com", base)));
    }

    @Test
    void readsNeedNoOrigin() {
        assertFalse(LOCAL.check(request("GET", "127.0.0.1", "host", "localhost"))
                .rejection()
                .isPresent());
        assertFalse(LOCAL.check(request("HEAD", "127.0.0.1", "host", "localhost"))
                .rejection()
                .isPresent());
    }

    private static Request withOrigin(String origin, String... headers) {
        String[] all = new String[headers.length + 2];
        System.arraycopy(headers, 0, all, 0, headers.length);
        all[headers.length] = "origin";
        all[headers.length + 1] = origin;
        return request("POST", "172.18.0.2", all);
    }
}
