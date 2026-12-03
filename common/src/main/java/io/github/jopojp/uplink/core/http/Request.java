package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Authenticator;
import io.github.jopojp.uplink.core.auth.Principal;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An HTTP request, independent of the transport.
 *
 * @param headers header names in lower case; repeated headers are joined with {@code ", "}
 * @param remoteAddress IP address of the TCP peer
 * @param client the client after applying trusted proxy headers (set by {@link RequestGuard})
 * @param principal the authenticated player (set by the {@link Authenticator}), empty if anonymous
 */
public record Request(
        String method,
        String path,
        Map<String, String> headers,
        byte[] body,
        String remoteAddress,
        ClientInfo client,
        Optional<Principal> principal) {
    public Request {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        headers = Map.copyOf(headers);
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(principal, "principal");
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
                Optional.empty());
    }

    public Request withClient(ClientInfo client) {
        return new Request(method, path, headers, body, remoteAddress, client, principal);
    }

    public Request withPrincipal(Optional<Principal> principal) {
        return new Request(method, path, headers, body, remoteAddress, client, principal);
    }
}
