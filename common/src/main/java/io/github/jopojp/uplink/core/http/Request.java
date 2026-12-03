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
        BooleanSupplier stillAuthorized) {
    public Request {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        headers = Map.copyOf(headers);
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(stillAuthorized, "stillAuthorized");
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
                () -> true);
    }

    public Request withClient(ClientInfo client) {
        return new Request(method, path, headers, body, remoteAddress, client, principal, token, stillAuthorized);
    }

    public Request withPrincipal(Optional<Principal> principal) {
        return new Request(method, path, headers, body, remoteAddress, client, principal, token, stillAuthorized);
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
                stillAuthorized);
    }

    public Request withAuthorizationCheck(BooleanSupplier check) {
        return new Request(method, path, headers, body, remoteAddress, client, principal, token, check);
    }
}
