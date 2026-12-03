package io.github.jopojp.uplink.core.security;

import java.util.Optional;

/**
 * Compares the instance key with the fingerprint stored next to the credentials of a world. A
 * missing or different fingerprint means the stored hashes cannot be trusted (copied world, new or
 * rotated key), so all sessions and tokens are deleted.
 */
public final class CredentialKeyCheck {
    /** World storage for sessions and API tokens. */
    public interface Store {
        Optional<String> keyFingerprint();

        /** Atomically deletes all sessions and API tokens and stores {@code fingerprint}. */
        void replaceKeyFingerprint(String fingerprint);
    }

    public enum Outcome {
        /** The fingerprint matches; credentials stay valid. */
        MATCHED,
        /** No fingerprint was stored yet (new world); it was recorded. */
        RECORDED,
        /** The key changed; all sessions and tokens were deleted. */
        CLEARED
    }

    private CredentialKeyCheck() {}

    public static Outcome reconcile(Store store, InstanceKey key) {
        Optional<String> stored = store.keyFingerprint();
        if (stored.isPresent() && stored.get().equals(key.fingerprint())) {
            return Outcome.MATCHED;
        }
        store.replaceKeyFingerprint(key.fingerprint());
        return stored.isPresent() ? Outcome.CLEARED : Outcome.RECORDED;
    }
}
