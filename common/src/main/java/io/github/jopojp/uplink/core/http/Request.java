package io.github.jopojp.uplink.core.http;

import java.util.Map;
import java.util.Objects;

/**
 * An HTTP request, independent of the transport.
 *
 * @param headers header names in lower case; repeated headers are joined with {@code ", "}
 * @param remoteAddress IP address of the TCP peer
 * @param client the client after applying trusted proxy headers (set by {@link RequestGuard})
 */
public record Request(
        String method, String path, Map<String, String> headers, byte[] body, String remoteAddress, ClientInfo client) {
    public Request {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        headers = Map.copyOf(headers);
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(client, "client");
    }

    /** A request whose client is the TCP peer, before the guard has run. */
    public Request(String method, String path, Map<String, String> headers, byte[] body, String remoteAddress) {
        this(method, path, headers, body, remoteAddress, new ClientInfo(remoteAddress, false, headers.get("host")));
    }

    public Request withClient(ClientInfo client) {
        return new Request(method, path, headers, body, remoteAddress, client);
    }
}
