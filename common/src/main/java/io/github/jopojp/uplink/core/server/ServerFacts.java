package io.github.jopojp.uplink.core.server;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * What does not change while a server runs: versions, loader, start time and installed mods.
 *
 * @param loaderName {@code fabric}, {@code forge} or {@code neoforge}
 * @param singleplayer an integrated (singleplayer or LAN) server
 * @param mods installed mods, sorted by id
 */
public record ServerFacts(
        String minecraftVersion,
        String loaderName,
        String loaderVersion,
        String uplinkVersion,
        boolean singleplayer,
        Instant startedAt,
        List<Mod> mods) {

    public record Mod(String id, String name, String version) {
        public Mod {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(version, "version");
        }
    }

    public ServerFacts {
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        Objects.requireNonNull(loaderName, "loaderName");
        Objects.requireNonNull(loaderVersion, "loaderVersion");
        Objects.requireNonNull(uplinkVersion, "uplinkVersion");
        Objects.requireNonNull(startedAt, "startedAt");
        mods = mods.stream().sorted(Comparator.comparing(Mod::id)).toList();
    }

    /** The version of the mod with this id, e.g. the loader itself ({@code forge}). */
    public static String versionOf(List<Mod> mods, String id) {
        return mods.stream()
                .filter(mod -> mod.id().equals(id))
                .map(Mod::version)
                .findFirst()
                .orElse("unknown");
    }
}
