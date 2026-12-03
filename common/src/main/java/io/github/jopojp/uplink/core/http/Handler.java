package io.github.jopojp.uplink.core.http;

/** Handles a request for a single route. */
@FunctionalInterface
public interface Handler {
    Response handle(Request request) throws Exception;
}
