package io.github.jopojp.uplink.core.command;

import java.util.Objects;

/**
 * Uplink's own permission check for commands. It decides both whether a command node is visible
 * in the command tree and whether it may run, so it does not depend on vanilla OP alone: the host
 * of a singleplayer world may run admin commands even when cheats are off.
 */
public final class CommandPermissions {
    private CommandPermissions() {}

    public static boolean allows(CommandAccess access, CommandSender sender) {
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(sender, "sender");
        return switch (access) {
            case EVERYONE -> true;
            case ADMIN -> sender.singleplayerOwner() || sender.permissionLevel() >= CommandSender.MAX_PERMISSION_LEVEL;
        };
    }
}
