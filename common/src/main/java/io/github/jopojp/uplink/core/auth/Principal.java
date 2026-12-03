package io.github.jopojp.uplink.core.auth;

import java.util.Objects;
import java.util.UUID;

/** The player a request is authenticated as. */
public record Principal(UUID id, String name) {
    public Principal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
    }
}
