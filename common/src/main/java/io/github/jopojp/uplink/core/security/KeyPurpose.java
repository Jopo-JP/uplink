package io.github.jopojp.uplink.core.security;

import java.nio.charset.StandardCharsets;

/** Context strings for keys derived from the instance key. Never reuse one for another purpose. */
public enum KeyPurpose {
    SESSION("uplink session"),
    API_TOKEN("uplink api-token"),
    FINGERPRINT("uplink key-fingerprint");

    private final String context;

    KeyPurpose(String context) {
        this.context = context;
    }

    byte[] context() {
        return context.getBytes(StandardCharsets.UTF_8);
    }
}
