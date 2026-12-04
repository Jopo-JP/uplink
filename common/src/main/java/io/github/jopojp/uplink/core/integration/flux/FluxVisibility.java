package io.github.jopojp.uplink.core.integration.flux;

import java.util.Optional;
import java.util.UUID;

/**
 * Which Flux networks a player may see in Uplink (#32), and why.
 *
 * <ul>
 *   <li>Owners and members see their networks, whatever the security level.
 *   <li>Public networks are visible to every player, as anyone may use them in game.
 *   <li>A player blocked in a network never sees it, even if it is public.
 *   <li>Uplink admins see every network.
 * </ul>
 */
public final class FluxVisibility {
    /** The viewer's relation to a visible network. */
    public enum ViewerAccess {
        OWNER,
        ADMIN,
        USER,
        /** Not a member; the network is public. */
        PUBLIC,
        /** Not a member; visible because the viewer is an Uplink admin. */
        SERVER_ADMIN
    }

    private FluxVisibility() {}

    /** Empty if {@code viewer} may not see {@code network}. */
    public static Optional<ViewerAccess> access(FluxNetwork network, UUID viewer, boolean uplinkAdmin) {
        Optional<ViewerAccess> own = ownAccess(network, viewer);
        if (own.isPresent()) {
            return own;
        }
        return uplinkAdmin ? Optional.of(ViewerAccess.SERVER_ADMIN) : Optional.empty();
    }

    private static Optional<ViewerAccess> ownAccess(FluxNetwork network, UUID viewer) {
        if (viewer.equals(network.owner())) {
            return Optional.of(ViewerAccess.OWNER);
        }
        FluxNetwork.Access member = network.members().get(viewer);
        if (member != null) {
            return switch (member) {
                case OWNER -> Optional.of(ViewerAccess.OWNER);
                case ADMIN -> Optional.of(ViewerAccess.ADMIN);
                case USER -> Optional.of(ViewerAccess.USER);
                case BLOCKED -> Optional.empty();
            };
        }
        return network.security() == FluxNetwork.Security.PUBLIC ? Optional.of(ViewerAccess.PUBLIC) : Optional.empty();
    }
}
