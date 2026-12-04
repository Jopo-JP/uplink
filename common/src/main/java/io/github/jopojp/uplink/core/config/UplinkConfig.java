package io.github.jopojp.uplink.core.config;

import io.github.jopojp.uplink.core.http.RequestGuard;
import io.github.jopojp.uplink.core.http.TrustedProxies;
import io.github.jopojp.uplink.core.http.WebServerConfig;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Server settings from {@code config/uplink.json}. Holds no secrets. Every setting is described in
 * {@link Settings}.
 */
public record UplinkConfig(Web web, History history) {
    /** Schema version written by this build. Raise it together with a migration in {@link ConfigMigrations}. */
    public static final int SCHEMA_VERSION = 1;

    public UplinkConfig {
        Objects.requireNonNull(web, "web");
        Objects.requireNonNull(history, "history");
    }

    public UplinkConfig(Web web) {
        this(web, History.defaults());
    }

    /**
     * Long-term history in {@code <world>/uplink/history.db}.
     *
     * @param enabled record history; off keeps the database file untouched
     * @param maxSizeMb storage budget in MiB (0 = no limit); when reached, the finest resolutions
     *     are thinned out first
     */
    public record History(boolean enabled, int maxSizeMb) {
        public static final int DEFAULT_MAX_SIZE_MB = 1024;

        public History {
            if (maxSizeMb < 0) {
                throw new IllegalArgumentException("maxSizeMb must not be negative");
            }
        }

        public static History defaults() {
            return new History(true, DEFAULT_MAX_SIZE_MB);
        }

        /** The budget in bytes; 0 means no limit. */
        public long maxSizeBytes() {
            return maxSizeMb * 1024L * 1024L;
        }
    }

    public static UplinkConfig defaults() {
        return new UplinkConfig(Web.defaults(), History.defaults());
    }

    /**
     * Embedded web server.
     *
     * @param port 1-65535
     * @param publicUrl the URL users open, e.g. {@code https://mc.example.com}, or empty
     * @param trustedProxies IP addresses or CIDR ranges of reverse proxies
     */
    public record Web(boolean enabled, String bind, int port, Optional<URI> publicUrl, List<String> trustedProxies) {
        public Web {
            Objects.requireNonNull(bind, "bind");
            Objects.requireNonNull(publicUrl, "publicUrl");
            trustedProxies = List.copyOf(trustedProxies);
            publicUrl.ifPresent(PublicUrls::validate);
            TrustedProxies.parse(trustedProxies);
            if (bind.isBlank()) {
                throw new IllegalArgumentException("bind must not be blank");
            }
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("port must be 1-65535: " + port);
            }
        }

        public static Web defaults() {
            WebServerConfig server = WebServerConfig.defaults();
            return new Web(server.enabled(), server.bind(), server.port(), Optional.empty(), List.of());
        }

        /** The request guard for these settings. */
        public RequestGuard requestGuard() {
            return new RequestGuard(publicUrl, TrustedProxies.parse(trustedProxies));
        }

        /** Server settings with these values and the built-in limits. */
        public WebServerConfig toServerConfig() {
            WebServerConfig limits = WebServerConfig.defaults();
            return new WebServerConfig(
                    enabled, bind, port, limits.threads(), limits.queueSize(), limits.maxRequestBytes());
        }
    }
}
