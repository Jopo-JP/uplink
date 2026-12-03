package io.github.jopojp.uplink.core.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommandPermissionsTest {
    private static final CommandSender PLAYER = CommandSender.player(0, false);
    private static final CommandSender OPERATOR = CommandSender.player(4, false);
    private static final CommandSender MODERATOR = CommandSender.player(3, false);
    private static final CommandSender SINGLEPLAYER_HOST_WITHOUT_CHEATS = CommandSender.player(0, true);
    private static final CommandSender CONSOLE = CommandSender.other(4);
    private static final CommandSender COMMAND_BLOCK = CommandSender.other(2);

    @Test
    void everyoneMayRunPublicCommands() {
        for (CommandSender sender :
                new CommandSender[] {PLAYER, MODERATOR, SINGLEPLAYER_HOST_WITHOUT_CHEATS, CONSOLE, COMMAND_BLOCK}) {
            assertTrue(CommandPermissions.allows(CommandAccess.EVERYONE, sender));
        }
    }

    @Test
    void adminCommandsNeedOperatorLevelFour() {
        assertTrue(CommandPermissions.allows(CommandAccess.ADMIN, OPERATOR));
        assertFalse(CommandPermissions.allows(CommandAccess.ADMIN, MODERATOR));
        assertFalse(CommandPermissions.allows(CommandAccess.ADMIN, PLAYER));
    }

    @Test
    void singleplayerHostMayRunAdminCommandsWithoutCheats() {
        assertTrue(CommandPermissions.allows(CommandAccess.ADMIN, SINGLEPLAYER_HOST_WITHOUT_CHEATS));
    }

    @Test
    void consoleMayRunAdminCommandsButCommandBlocksMayNot() {
        assertTrue(CommandPermissions.allows(CommandAccess.ADMIN, CONSOLE));
        assertFalse(CommandPermissions.allows(CommandAccess.ADMIN, COMMAND_BLOCK));
    }

    @Test
    void rejectsInvalidPermissionLevels() {
        assertThrows(IllegalArgumentException.class, () -> CommandSender.player(5, false));
        assertThrows(IllegalArgumentException.class, () -> CommandSender.other(-1));
        assertThrows(IllegalArgumentException.class, () -> new CommandSender(4, false, true));
    }

    @Test
    void rejectsMissingArguments() {
        assertThrows(NullPointerException.class, () -> CommandPermissions.allows(null, PLAYER));
        assertThrows(NullPointerException.class, () -> CommandPermissions.allows(CommandAccess.ADMIN, null));
    }
}
