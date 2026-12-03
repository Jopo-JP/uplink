package io.github.jopojp.uplink.core.auth;

import java.util.Set;

/** What an API token may read. Routes declare at most one scope; tokens may hold several. */
public final class Scopes {
    /** Server overview, tick, players, dimensions, JVM and the event stream. */
    public static final String SERVER_READ = "server:read";

    public static final Set<String> ALL = Set.of(SERVER_READ);

    private Scopes() {}
}
