//? if forge {
package io.github.jopojp.uplink.integration.flux;

import com.mojang.authlib.GameProfile;
import io.github.jopojp.uplink.core.integration.flux.FluxNetwork;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;
import sonar.fluxnetworks.api.network.NetworkMember;
import sonar.fluxnetworks.common.connection.FluxNetworkData;
import sonar.fluxnetworks.common.connection.NetworkStatistics;

/**
 * Flux Networks 7.2.1.15 on Forge 1.20.1. Loaded by class name only after Flux was detected in
 * a tested version (see {@code UplinkIntegrations}); every call is guarded by the integration
 * handle. Reads only, on the server thread.
 */
public final class FluxNetworksAdapter implements FluxSource {
    @Override
    public void start() {
        // Touch the classes Uplink relies on now, so a changed Flux API fails at start.
        FluxNetworkData.getAllNetworks();
    }

    @Override
    public List<FluxNetwork> networks() {
        List<FluxNetwork> result = new ArrayList<>();
        for (sonar.fluxnetworks.common.connection.FluxNetwork network : FluxNetworkData.getAllNetworks()) {
            Map<UUID, FluxNetwork.Access> members = new HashMap<>();
            for (NetworkMember member : network.getAllMembers()) {
                if (member.getPlayerUUID() != null && !member.getPlayerUUID().equals(network.getOwnerUUID())) {
                    members.put(member.getPlayerUUID(), access(member.getAccessLevel().name()));
                }
            }
            NetworkStatistics stats = network.getStatistics();
            result.add(new FluxNetwork(
                    network.getNetworkID(),
                    network.getNetworkName(),
                    network.getNetworkColor() & 0xFFFFFF,
                    network.getOwnerUUID(),
                    ownerName(network.getOwnerUUID()),
                    security(network.getSecurityLevel().name()),
                    members,
                    new FluxNetwork.Statistics(
                            stats.energyInput,
                            stats.energyOutput,
                            stats.totalBuffer,
                            stats.totalEnergy,
                            stats.fluxPlugCount,
                            stats.fluxPointCount,
                            stats.fluxControllerCount,
                            stats.fluxStorageCount,
                            stats.averageTickMicro)));
        }
        return result;
    }

    /** From the server's profile cache (in memory); null if unknown. */
    private static String ownerName(UUID owner) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (owner == null || server == null || server.getProfileCache() == null) {
            return null;
        }
        return server.getProfileCache().get(owner).map(GameProfile::getName).orElse(null);
    }

    /** By name, so that a new Flux level never grants more than it should. */
    private static FluxNetwork.Access access(String level) {
        return switch (level) {
            case "OWNER" -> FluxNetwork.Access.OWNER;
            case "ADMIN", "SUPER_ADMIN" -> FluxNetwork.Access.ADMIN;
            case "USER" -> FluxNetwork.Access.USER;
            default -> FluxNetwork.Access.BLOCKED;
        };
    }

    /** Unknown levels count as private, the most restrictive. */
    private static FluxNetwork.Security security(String level) {
        return switch (level) {
            case "PUBLIC" -> FluxNetwork.Security.PUBLIC;
            case "ENCRYPTED" -> FluxNetwork.Security.ENCRYPTED;
            default -> FluxNetwork.Security.PRIVATE;
        };
    }
}
//?}
