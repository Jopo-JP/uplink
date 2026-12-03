package io.github.jopojp.uplink.core.http;

/**
 * Who the client is after applying trusted proxy headers.
 *
 * @param ip client IP address (the TCP peer unless a trusted proxy forwarded the request)
 * @param https whether the client used HTTPS (only known through a trusted proxy)
 * @param host host the client addressed, from {@code Host} or a trusted {@code X-Forwarded-Host};
 *     may be null if the request had none
 */
public record ClientInfo(String ip, boolean https, String host) {}
