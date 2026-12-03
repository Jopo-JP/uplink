package io.github.jopojp.uplink.core.auth;

import java.util.Objects;
import java.util.Set;

/** A request authenticated by an API token: which token and what it may read. */
public record TokenGrant(String id, String name, Set<String> scopes) {
    public TokenGrant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        scopes = Set.copyOf(scopes);
    }
}
