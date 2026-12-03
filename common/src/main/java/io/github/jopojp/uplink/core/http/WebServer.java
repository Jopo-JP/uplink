package io.github.jopojp.uplink.core.http;

/** A running web server. Transport-specific implementations hide behind this interface. */
public interface WebServer {
    /** The bound port (useful when started with port 0). */
    int port();

    /** Stops accepting requests, closes connections and releases the port. Idempotent. */
    void stop();
}
