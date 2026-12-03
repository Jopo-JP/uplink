package io.github.jopojp.uplink.core.server;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Players and dimensions of the running server, sampled on the server thread once per second so
 * that HTTP and event threads never read Minecraft state themselves.
 */
public record WorldSnapshot(List<Player> players, int maxPlayers, List<Dimension> dimensions) {
    public static final WorldSnapshot EMPTY = new WorldSnapshot(List.of(), 0, List.of());

    /** A player as others may see them: name and ping only, never position or dimension. */
    public record Player(UUID id, String name, int pingMs) {
        public Player {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
        }
    }

    /**
     * @param tickMsMean10s mean duration of this dimension's tick over the last 10 s, null if none
     * @param tickMsMax10s longest tick of this dimension in the last 10 s, null if none
     */
    public record Dimension(String id, int loadedChunks, int entities, Double tickMsMean10s, Double tickMsMax10s) {
        public Dimension {
            Objects.requireNonNull(id, "id");
        }
    }

    public WorldSnapshot {
        players = players.stream()
                .sorted(Comparator.comparing(Player::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        dimensions = List.copyOf(dimensions);
    }
}
