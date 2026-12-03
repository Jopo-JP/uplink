package io.github.jopojp.uplink.core.http;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Checks every request before routing:
 *
 * <ul>
 *   <li><b>Trusted proxies:</b> {@code X-Forwarded-For/-Proto/-Host} only count when the TCP peer
 *       is a trusted proxy.
 *   <li><b>Host:</b> only IP literals, {@code localhost} and the host of {@code publicUrl} are
 *       accepted, which blocks DNS rebinding.
 *   <li><b>CSRF:</b> methods other than GET/HEAD/OPTIONS need an {@code Origin} equal to the
 *       expected origin and the header {@value #CSRF_HEADER}{@code : 1}.
 * </ul>
 *
 * CORS stays off: Uplink never sends {@code Access-Control-*} headers.
 */
public final class RequestGuard {
    public static final String CSRF_HEADER = "X-Uplink-CSRF";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final Optional<URI> publicUrl;
    private final TrustedProxies proxies;

    public RequestGuard(Optional<URI> publicUrl, TrustedProxies proxies) {
        this.publicUrl = Objects.requireNonNull(publicUrl, "publicUrl");
        this.proxies = Objects.requireNonNull(proxies, "proxies");
    }

    /** No public URL, no proxies: for local use and tests. */
    public static RequestGuard local() {
        return new RequestGuard(Optional.empty(), TrustedProxies.none());
    }

    /** Either a rejection to send, or the resolved client. */
    public record Result(Optional<Response> rejection, ClientInfo client) {}

    public Result check(Request request) {
        ClientInfo client = resolve(request);
        if (!hostAllowed(client.host())) {
            return new Result(Optional.of(Response.problem(400, "Bad Request")), client);
        }
        if (!SAFE_METHODS.contains(request.method()) && !sameOrigin(request, client)) {
            return new Result(Optional.of(Response.problem(403, "Forbidden")), client);
        }
        return new Result(Optional.empty(), client);
    }

    ClientInfo resolve(Request request) {
        String peer = request.remoteAddress();
        String host = request.headers().get("host");
        if (!proxies.contains(peer)) {
            return new ClientInfo(peer, false, host);
        }
        String forwardedHost = first(request.headers().get("x-forwarded-host"));
        String proto = first(request.headers().get("x-forwarded-proto"));
        return new ClientInfo(
                clientIp(peer, request.headers().get("x-forwarded-for")),
                "https".equalsIgnoreCase(proto),
                forwardedHost == null ? host : forwardedHost);
    }

    private String clientIp(String peer, String forwardedFor) {
        if (forwardedFor == null) {
            return peer;
        }
        String[] hops = forwardedFor.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = hops[i].strip();
            if (!proxies.contains(hop)) {
                return IpLiterals.parse(hop).isPresent() ? hop : peer;
            }
        }
        return peer;
    }

    private boolean hostAllowed(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String name = hostName(host);
        if (name.equals("localhost") || IpLiterals.parse(name).isPresent()) {
            return true;
        }
        return publicUrl.map(url -> name.equalsIgnoreCase(url.getHost())).orElse(false);
    }

    private boolean sameOrigin(Request request, ClientInfo client) {
        String origin = request.headers().get("origin");
        if (origin == null
                || origin.equals("null")
                || !"1".equals(request.headers().get("x-uplink-csrf"))) {
            return false;
        }
        String expected = publicUrl
                .map(url -> url.getScheme() + "://" + url.getHost() + (url.getPort() == -1 ? "" : ":" + url.getPort()))
                .orElse((client.https() ? "https" : "http") + "://" + client.host());
        return origin.strip().equalsIgnoreCase(expected);
    }

    /** Host name without port and without IPv6 brackets, in lower case. */
    private static String hostName(String host) {
        String value = host.strip().toLowerCase(Locale.ROOT);
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            return end < 0 ? value : value.substring(1, end);
        }
        int colon = value.lastIndexOf(':');
        return colon < 0 || value.indexOf(':') != colon ? value : value.substring(0, colon);
    }

    private static String first(String list) {
        if (list == null) {
            return null;
        }
        String value = list.split(",", 2)[0].strip();
        return value.isEmpty() ? null : value;
    }
}
