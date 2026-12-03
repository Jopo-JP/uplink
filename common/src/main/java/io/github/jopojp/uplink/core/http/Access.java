package io.github.jopojp.uplink.core.http;

/** Who may call a route. Every route must declare one; there is no implicit default. */
public enum Access {
    /** Anyone, without authentication. Only for endpoints that reveal nothing sensitive. */
    PUBLIC,
    /** An authenticated player. */
    PLAYER,
    /** An authenticated admin. */
    ADMIN
}
