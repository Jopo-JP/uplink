package io.github.jopojp.uplink.core.integration.flux;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FluxVisibilityTest {
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID BLOCKED = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-00000000000d");
    private static final FluxNetwork.Statistics NO_STATS = new FluxNetwork.Statistics(0, 0, 0, 0, 0, 0, 0, 0, 0);

    private static Optional<FluxVisibility.ViewerAccess> access(
            FluxNetwork.Security security, UUID viewer, boolean admin) {
        FluxNetwork network = new FluxNetwork(
                1,
                "Base",
                0x3a7bd5,
                OWNER,
                "Owner",
                security,
                Map.of(MEMBER, FluxNetwork.Access.USER, BLOCKED, FluxNetwork.Access.BLOCKED),
                NO_STATS);
        return FluxVisibility.access(network, viewer, admin);
    }

    @Test
    void ownersAndMembersSeePrivateNetworks() {
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.OWNER), access(FluxNetwork.Security.PRIVATE, OWNER, false));
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.USER), access(FluxNetwork.Security.PRIVATE, MEMBER, false));
    }

    @Test
    void strangersDoNotSeePrivateOrEncryptedNetworks() {
        assertEquals(Optional.empty(), access(FluxNetwork.Security.PRIVATE, STRANGER, false));
        assertEquals(Optional.empty(), access(FluxNetwork.Security.ENCRYPTED, STRANGER, false));
    }

    @Test
    void everyoneSeesPublicNetworksExceptBlockedPlayers() {
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.PUBLIC), access(FluxNetwork.Security.PUBLIC, STRANGER, false));
        assertEquals(Optional.empty(), access(FluxNetwork.Security.PUBLIC, BLOCKED, false));
    }

    @Test
    void blockedMembersNeverSeeTheNetwork() {
        assertEquals(Optional.empty(), access(FluxNetwork.Security.PRIVATE, BLOCKED, false));
    }

    @Test
    void uplinkAdminsSeeEverything() {
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.SERVER_ADMIN),
                access(FluxNetwork.Security.PRIVATE, STRANGER, true));
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.SERVER_ADMIN),
                access(FluxNetwork.Security.PRIVATE, BLOCKED, true));
        assertEquals(
                Optional.of(FluxVisibility.ViewerAccess.OWNER),
                access(FluxNetwork.Security.PRIVATE, OWNER, true),
                "their own relation wins");
    }
}
