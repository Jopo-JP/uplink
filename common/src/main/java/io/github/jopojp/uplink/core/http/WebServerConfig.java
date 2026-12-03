package io.github.jopojp.uplink.core.http;

import java.util.Objects;

/**
 * Settings for the embedded web server.
 *
 * @param port 1-65535, or 0 for an ephemeral port (tests)
 * @param threads worker threads handling requests
 * @param queueSize requests waiting for a worker before new ones get 503
 * @param maxRequestBytes maximum request body size, larger bodies get 413
 */
public record WebServerConfig(boolean enabled, String bind, int port, int threads, int queueSize, int maxRequestBytes) {
    public static final int DEFAULT_PORT = 25580;

    public WebServerConfig {
        Objects.requireNonNull(bind, "bind");
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("port must be 0-65535: " + port);
        }
        if (threads < 1 || queueSize < 0 || maxRequestBytes < 0) {
            throw new IllegalArgumentException("threads >= 1, queueSize >= 0, maxRequestBytes >= 0");
        }
    }

    public static WebServerConfig defaults() {
        return new WebServerConfig(true, "127.0.0.1", DEFAULT_PORT, 8, 64, 64 * 1024);
    }

    public boolean bindsAllInterfaces() {
        return bind.equals("0.0.0.0") || bind.equals("::") || bind.equals("[::]");
    }

    public WebServerConfig withBind(String bind) {
        return new WebServerConfig(enabled, bind, port, threads, queueSize, maxRequestBytes);
    }

    public WebServerConfig withPort(int port) {
        return new WebServerConfig(enabled, bind, port, threads, queueSize, maxRequestBytes);
    }

    public WebServerConfig withMaxRequestBytes(int maxRequestBytes) {
        return new WebServerConfig(enabled, bind, port, threads, queueSize, maxRequestBytes);
    }
}
