package io.github.jopojp.uplink.core.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/**
 * HMAC-SHA-256 of secrets (session IDs, API tokens) with a key derived for one purpose. Only these
 * hashes are stored; the secrets themselves are never persisted or logged.
 */
public final class SecretHasher {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();

    private final byte[] key;

    public SecretHasher(InstanceKey instanceKey, KeyPurpose purpose) {
        this.key = Objects.requireNonNull(instanceKey, "instanceKey").derive(purpose);
    }

    /** A new random 256-bit secret, URL-safe Base64 without padding (43 characters). */
    public static String newSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return BASE64URL.encodeToString(bytes);
    }

    public String hash(String secret) {
        return BASE64URL.encodeToString(Hkdf.hmac(key, secret.getBytes(StandardCharsets.UTF_8)));
    }

    /** Whether {@code secret} hashes to {@code storedHash}, compared in constant time. */
    public boolean matches(String secret, String storedHash) {
        byte[] expected = hash(secret).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = storedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    @Override
    public String toString() {
        return "SecretHasher";
    }
}
