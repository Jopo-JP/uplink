package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.security.SecretHasher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Browser sessions. A session ID is a random 256-bit secret that only the browser holds (in an
 * {@code HttpOnly} cookie); the store keeps its HMAC.
 *
 * <ul>
 *   <li>Absolute lifetime {@link #ABSOLUTE_LIFETIME} from login, idle timeout {@link #IDLE_TIMEOUT}.
 *   <li>When the player's role changes (admin or not), the session gets a new ID.
 * </ul>
 */
public final class Sessions {
    public static final Duration ABSOLUTE_LIFETIME = Duration.ofDays(30);
    public static final Duration IDLE_TIMEOUT = Duration.ofDays(7);
    static final int MAX_SESSIONS_PER_PLAYER = 20;

    private final CredentialStore store;
    private final SecretHasher hasher;
    private final Clock clock;

    public Sessions(CredentialStore store, SecretHasher hasher, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * @param rotatedSecret a new session ID to send to the browser, if the old one was replaced
     * @param expiresAt end of the absolute lifetime
     */
    public record Resolved(Principal principal, Optional<String> rotatedSecret, Instant expiresAt) {}

    /** Starts a session and returns its ID. Called after a successful login. */
    public String issue(Principal principal, boolean admin) {
        Instant now = clock.instant();
        return store(principal, admin, now, now);
    }

    /**
     * Looks up a session ID. Expired sessions are deleted. If {@code isAdminNow} differs from the
     * role at issue time, the session is moved to a new ID.
     */
    public Optional<Resolved> resolve(String secret, Predicate<Principal> isAdminNow) {
        String hash = hasher.hash(secret);
        Optional<CredentialStore.Entry> found = store.get(hash);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CredentialStore.Entry entry = found.get();
        Instant now = clock.instant();
        Instant expiresAt = entry.createdAt().plus(ABSOLUTE_LIFETIME);
        if (now.isAfter(expiresAt) || now.isAfter(entry.lastSeenAt().plus(IDLE_TIMEOUT))) {
            store.remove(hash);
            return Optional.empty();
        }
        Principal principal = new Principal(entry.player(), entry.name());
        boolean admin = isAdminNow.test(principal);
        if (admin != entry.admin()) {
            store.remove(hash);
            String rotated = store(principal, admin, entry.createdAt(), now);
            return Optional.of(new Resolved(principal, Optional.of(rotated), expiresAt));
        }
        store.touch(hash, now);
        return Optional.of(new Resolved(principal, Optional.empty(), expiresAt));
    }

    /** The player of a valid session ID, without updating or rotating anything. */
    public Optional<Principal> peek(String secret) {
        Optional<CredentialStore.Entry> found = store.get(hasher.hash(secret));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CredentialStore.Entry entry = found.get();
        Instant now = clock.instant();
        if (now.isAfter(entry.createdAt().plus(ABSOLUTE_LIFETIME))
                || now.isAfter(entry.lastSeenAt().plus(IDLE_TIMEOUT))) {
            return Optional.empty();
        }
        return Optional.of(new Principal(entry.player(), entry.name()));
    }

    /** Remaining absolute lifetime, for the cookie's {@code Max-Age}. */
    public Duration remaining(Resolved resolved) {
        Duration left = Duration.between(clock.instant(), resolved.expiresAt());
        return left.isNegative() ? Duration.ZERO : left;
    }

    /** Ends the session with this ID (logout). */
    public boolean revoke(String secret) {
        return store.remove(hasher.hash(secret));
    }

    /** Ends every session of a player. */
    public int revokeAll(UUID player) {
        return store.removeAll(player);
    }

    /** Sessions of a player, oldest first. */
    public List<CredentialStore.Entry> list(UUID player) {
        return store.forPlayer(player);
    }

    private String store(Principal principal, boolean admin, Instant createdAt, Instant now) {
        String secret = SecretHasher.newSecret();
        store.put(
                new CredentialStore.Entry(hasher.hash(secret), principal.id(), principal.name(), createdAt, now, admin),
                MAX_SESSIONS_PER_PLAYER);
        return secret;
    }
}
