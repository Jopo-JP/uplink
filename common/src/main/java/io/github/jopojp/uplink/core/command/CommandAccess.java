package io.github.jopojp.uplink.core.command;

/** Who may see and run an Uplink command. Every command node declares one. */
public enum CommandAccess {
    /** Any command source, including players without operator rights. */
    EVERYONE,
    /** Console, operators with level 4, or the host of a singleplayer world (even without cheats). */
    ADMIN
}
