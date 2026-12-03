package io.github.jopojp.uplink.core.auth;

import java.util.Map;
import java.util.UUID;

/**
 * Snapshot of vanilla operator levels, refreshed by the server thread so that HTTP threads never
 * read Minecraft state directly. The host of a singleplayer world is included with level 4.
 */
public final class OperatorLevels {
    private volatile Map<UUID, Integer> levels = Map.of();

    public void update(Map<UUID, Integer> newLevels) {
        newLevels.forEach((id, level) -> {
            if (level < 0 || level > 4) {
                throw new IllegalArgumentException("operator level out of range for " + id + ": " + level);
            }
        });
        levels = Map.copyOf(newLevels);
    }

    public int level(UUID player) {
        return levels.getOrDefault(player, 0);
    }
}
