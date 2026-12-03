package io.github.jopojp.uplink.core.command;

/**
 * Loader-independent view of a command source.
 *
 * @param permissionLevel vanilla permission level, 0 to 4 (console and RCON have 4)
 * @param player whether the source is a player
 * @param singleplayerOwner whether the source is the player hosting an integrated server
 */
public record CommandSender(int permissionLevel, boolean player, boolean singleplayerOwner) {
    public static final int MAX_PERMISSION_LEVEL = 4;

    public CommandSender {
        if (permissionLevel < 0 || permissionLevel > MAX_PERMISSION_LEVEL) {
            throw new IllegalArgumentException("permission level out of range: " + permissionLevel);
        }
        if (singleplayerOwner && !player) {
            throw new IllegalArgumentException("only a player can own a singleplayer world");
        }
    }

    public static CommandSender player(int permissionLevel, boolean singleplayerOwner) {
        return new CommandSender(permissionLevel, true, singleplayerOwner);
    }

    /** Console, RCON, command blocks, functions and other non-player sources. */
    public static CommandSender other(int permissionLevel) {
        return new CommandSender(permissionLevel, false, false);
    }
}
