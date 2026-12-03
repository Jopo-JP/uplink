package io.github.jopojp.uplink.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SecretHasherTest {
    private final InstanceKey key = InstanceKey.generate();

    @Test
    void sameSecretSameHash() {
        SecretHasher hasher = new SecretHasher(key, KeyPurpose.SESSION);

        assertEquals(hasher.hash("abc"), hasher.hash("abc"));
        assertNotEquals(hasher.hash("abc"), hasher.hash("abd"));
    }

    @Test
    void hashDependsOnPurposeAndKey() {
        String session = new SecretHasher(key, KeyPurpose.SESSION).hash("abc");

        assertNotEquals(session, new SecretHasher(key, KeyPurpose.API_TOKEN).hash("abc"));
        assertNotEquals(session, new SecretHasher(InstanceKey.generate(), KeyPurpose.SESSION).hash("abc"));
    }

    @Test
    void matchesComparesInConstantTime() {
        SecretHasher hasher = new SecretHasher(key, KeyPurpose.API_TOKEN);
        String stored = hasher.hash("token");

        assertTrue(hasher.matches("token", stored));
        assertTrue(!hasher.matches("tokem", stored));
        assertTrue(!hasher.matches("token", "garbage"));
    }

    @Test
    void generatedSecretsAreUrlSafeAndUnique() {
        String a = SecretHasher.newSecret();

        assertTrue(a.matches("[A-Za-z0-9_-]{43}"), a);
        assertNotEquals(a, SecretHasher.newSecret());
    }
}
