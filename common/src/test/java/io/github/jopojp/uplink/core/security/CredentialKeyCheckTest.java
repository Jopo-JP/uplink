package io.github.jopojp.uplink.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class CredentialKeyCheckTest {
    /** Minimal store: a fingerprint and whether credentials exist. */
    static final class FakeStore implements CredentialKeyCheck.Store {
        String fingerprint;
        boolean hasCredentials = true;
        int clears;

        @Override
        public Optional<String> keyFingerprint() {
            return Optional.ofNullable(fingerprint);
        }

        @Override
        public void replaceKeyFingerprint(String newFingerprint) {
            hasCredentials = false;
            clears++;
            fingerprint = newFingerprint;
        }
    }

    private final InstanceKey key = InstanceKey.generate();

    @Test
    void newWorldRecordsTheFingerprint() {
        FakeStore store = new FakeStore();
        store.hasCredentials = false;

        assertEquals(CredentialKeyCheck.Outcome.RECORDED, CredentialKeyCheck.reconcile(store, key));
        assertEquals(key.fingerprint(), store.fingerprint);
    }

    @Test
    void matchingKeyKeepsCredentials() {
        FakeStore store = new FakeStore();
        store.fingerprint = key.fingerprint();

        assertEquals(CredentialKeyCheck.Outcome.MATCHED, CredentialKeyCheck.reconcile(store, key));
        assertTrue(store.hasCredentials);
        assertEquals(0, store.clears);
    }

    @Test
    void changedKeyClearsCredentials() {
        FakeStore store = new FakeStore();
        store.fingerprint = InstanceKey.generate().fingerprint();

        assertEquals(CredentialKeyCheck.Outcome.CLEARED, CredentialKeyCheck.reconcile(store, key));
        assertFalse(store.hasCredentials);
        assertEquals(key.fingerprint(), store.fingerprint);
    }
}
