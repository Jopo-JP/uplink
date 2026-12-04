package io.github.jopojp.uplink.core.integration.flux;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A Flux Networks network as Uplink sees it: copied from Flux on the server thread, then read
 * from any thread. Independent of Flux classes.
 *
 * @param color RGB
 * @param ownerName the owner's last known name, null if unknown
 * @param members players with an explicit access level; the owner is not among them
 */
public record FluxNetwork(
        int id,
        String name,
        int color,
        UUID owner,
        String ownerName,
        Security security,
        Map<UUID, Access> members,
        Statistics statistics) {

    /** Who may connect without being a member. */
    public enum Security {
        /** Everyone may use the network. */
        PUBLIC,
        /** Members and players who know the password. */
        ENCRYPTED,
        /** Members only. */
        PRIVATE
    }

    public enum Access {
        OWNER,
        ADMIN,
        USER,
        BLOCKED
    }

    /**
     * Updated by Flux once per second.
     *
     * @param energyInputPerTick average FE/t received from plugs
     * @param energyOutputPerTick average FE/t sent to points
     * @param bufferFe energy in the transfer buffers of plugs and points
     * @param storedFe energy in Flux storages
     * @param averageTickMicros average time Flux spends on this network per tick
     */
    public record Statistics(
            long energyInputPerTick,
            long energyOutputPerTick,
            long bufferFe,
            long storedFe,
            int plugs,
            int points,
            int controllers,
            int storages,
            int averageTickMicros) {}

    public FluxNetwork {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(security, "security");
        members = Map.copyOf(members);
        Objects.requireNonNull(statistics, "statistics");
    }
}
