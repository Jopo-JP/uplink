package io.github.jopojp.uplink.core;

/** Which kind of logical server Uplink runs on. */
public enum ServerKind {
    /** A dedicated server process. */
    DEDICATED,
    /** The integrated server of a singleplayer or LAN world. */
    INTEGRATED
}
