package io.github.jopojp.uplink.core.config;

import java.util.List;

/** Catalog of all settings in {@code config/uplink.json}, used for docs and the settings UI. */
public final class Settings {
    /** When a changed value takes effect. */
    public enum Apply {
        /** Applied while the server runs. */
        LIVE,
        /** Applied on the next server (or world) start. */
        RESTART
    }

    public record Setting(String path, Apply apply, String description) {}

    public static final List<Setting> ALL = List.of(
            new Setting("web.enabled", Apply.RESTART, "Start the embedded web server."),
            new Setting(
                    "web.bind",
                    Apply.RESTART,
                    "Address to listen on. 127.0.0.1 keeps it local; use a reverse proxy for public access."),
            new Setting("web.port", Apply.RESTART, "TCP port of the web server (1-65535)."),
            new Setting(
                    "web.publicUrl",
                    Apply.RESTART,
                    "URL users open when Uplink is behind a reverse proxy, e.g. https://mc.example.com. "
                            + "Its host is accepted in the Host header and it is the only accepted Origin."),
            new Setting(
                    "web.trustedProxies",
                    Apply.RESTART,
                    "IP addresses or CIDR ranges of reverse proxies whose X-Forwarded-* headers are trusted."),
            new Setting(
                    "history.enabled",
                    Apply.RESTART,
                    "Record long-term history in <world>/uplink/history.db. Off leaves the file untouched."),
            new Setting(
                    "history.maxSizeMb",
                    Apply.RESTART,
                    "Storage budget of the history in MiB (0 = no limit). Uplink warns at 80 % and, when"
                            + " the budget is reached, thins out the finest resolutions first."));

    private Settings() {}
}
