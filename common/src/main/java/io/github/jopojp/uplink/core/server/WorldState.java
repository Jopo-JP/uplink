package io.github.jopojp.uplink.core.server;

import java.util.Objects;

/** The latest {@link WorldSnapshot}; written by the server thread, read by any thread. */
public final class WorldState {
    private volatile WorldSnapshot current = WorldSnapshot.EMPTY;

    public WorldSnapshot get() {
        return current;
    }

    public void set(WorldSnapshot snapshot) {
        current = Objects.requireNonNull(snapshot, "snapshot");
    }
}
