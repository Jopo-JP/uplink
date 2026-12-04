package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Authentication;
import io.github.jopojp.uplink.core.auth.Authenticator;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.TokenGrant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * An HTTP request, independent of the transport.
 *
 * @param headers header names in lower case; repeated headers are joined with {@code ", "}
 * @param remoteAddress IP address of the TCP peer
 * @param client the client after applying trusted proxy headers (set by {@link RequestGuard})
 * @param principal the authenticated player (set by the {@link Authenticator}), empty if anonymous
 * @param token the API token the request was sent with, if any
 * @param pathParams values of {@code {name}} segments in the matched route
 * @param query decoded query parameters; the first value wins when a name repeats
 * @param stillAuthorized re-checks session and access without side effects; long-lived responses
 *     (event streams) call it before every send
 */
public record Request(
        String method,
        String path,
        Map<String, String> headers,
        byte[] body,
        String remoteAddress,
        ClientInfo client,
        Optional<Principal> principal,
        Optional<TokenGrant> token,
        BooleanSupplier stillAuthorized,
        Map<String, String> pathParams,
        Map<String, String> query) {
    public Request {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        headers = Map.copyOf(headers);
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(stillAuthorized, "stillAuthorized");
        pathParams = Map.copyOf(pathParams);
        query = Map.copyOf(query);
    }

    /** A request whose client is the TCP peer, before the guard and authentication have run. */
    public Request(String method, String path, Map<String, String> headers, byte[] body, String remoteAddress) {
        this(
                method,
                path,
                headers,
                body,
                remoteAddress,
                new ClientInfo(remoteAddress, false, headers.get("host")),
                Optional.empty(),
                Optional.empty(),
                () -> true,
                Map.of(),
                Map.of());
    }

    public Request withClient(ClientInfo client) {
        return new Request(
                method,
                path,
                headers,
                body,
                remoteAddress,
                client,
                principal,
                token,
                stillAuthorized,
                pathParams,
                query);
    }

    public Request withPrincipal(Optional<Principal> principal) {
        return new Request(
                method,
                path,
                headers,
                body,
                remoteAddress,
                client,
                principal,
                token,
                stillAuthorized,
                pathParams,
                query);
    }

    /** The authenticated player and/or API token. */
    public Request withAuthentication(Authentication authentication) {
        return new Request(
                method,
                path,
                headers,
                body,
                remoteAddress,
                client,
                authentication.principal(),
                authentication.token(),
                stillAuthorized,
                pathParams,
                query);
    }

    /** Values of the route's {@code {name}} segments. */
    public Request withPathParams(Map<String, String> params) {
        return new Request(
                method, path, headers, body, remoteAddress, client, principal, token, stillAuthorized, params, query);
    }

    public Request withAuthorizationCheck(BooleanSupplier check) {
        return new Request(
                method, path, headers, body, remoteAddress, client, principal, token, check, pathParams, query);
    }

    /** Decoded query parameters from a raw query string (may be null). */
    public Request withRawQuery(String rawQuery) {
        Map<String, String> params = new java.util.LinkedHashMap<>();
        if (rawQuery != null && !rawQuery.isEmpty()) {
            for (String pair : rawQuery.split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                int equals = pair.indexOf('=');
                String name = decode(equals < 0 ? pair : pair.substring(0, equals));
                String value = equals < 0 ? "" : decode(pair.substring(equals + 1));
                if (name != null && value != null) {
                    params.putIfAbsent(name, value);
                }
            }
        }
        return new Request(
                method,
                path,
                headers,
                body,
                remoteAddress,
                client,
                principal,
                token,
                stillAuthorized,
                pathParams,
                params);
    }

    /** Null for malformed percent escapes; such parameters are ignored. */
    private static String decode(String text) {
        try {
            return java.net.URLDecoder.decode(text, java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
