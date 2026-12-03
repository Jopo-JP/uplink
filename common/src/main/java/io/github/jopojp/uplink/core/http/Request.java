package io.github.jopojp.uplink.core.http;

import java.util.Map;
import java.util.Objects;

/**
 * An HTTP request, independent of the transport.
 *
 * @param headers header names in lower case, first value only
 * @param remoteAddress IP address of the TCP peer
 */
public record Request(String method, String path, Map<String, String> headers, byte[] body, String remoteAddress) {
    public Request {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        headers = Map.copyOf(headers);
        Objects.requireNonNull(body, "body");
    }
}
