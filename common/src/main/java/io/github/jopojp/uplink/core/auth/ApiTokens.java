package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.security.SecretHasher;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * API tokens for scripts and monitoring ({@code Authorization: Bearer <token>}). A token is {@code
 * uplink_<id>_<secret>}: the 8-character id is public and identifies it in lists; the 256-bit
 * secret is shown once and only its HMAC is stored. Tokens never appear in URLs, logs or errors.
 */
public final class ApiTokens {
    public static final int MAX_TOKENS = 50;
    private static final String PREFIX = "uplink_";
    private static final String ID_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";
    private static final int ID_LENGTH = 8;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9 ._-]{1,40}");
    private static final Pattern FORMAT = Pattern.compile("uplink_([a-z0-9]{8})_([A-Za-z0-9_-]{43})");

    private final CredentialStore store;
    private final SecretHasher hasher;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ApiTokens(CredentialStore store, SecretHasher hasher, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** @param token the full token, to show once; never store or log it */
    public record Created(String token, CredentialStore.Token info) {
        @Override
        public String toString() {
            return "Created[" + info.id() + "]";
        }
    }

    /**
     * @param lifetime empty for a token without expiry
     * @throws IllegalArgumentException for an invalid name, unknown scopes or too many tokens
     */
    public Created create(String name, Set<String> scopes, String createdBy, Optional<Duration> lifetime) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("name must be 1-40 letters, digits, spaces, '.', '_' or '-'");
        }
        if (scopes.isEmpty() || !Scopes.ALL.containsAll(scopes)) {
            throw new IllegalArgumentException("scopes must be one or more of " + Scopes.ALL);
        }
        if (store.tokens().size() >= MAX_TOKENS) {
            throw new IllegalArgumentException("at most " + MAX_TOKENS + " tokens");
        }
        String id;
        do {
            id = newId();
        } while (store.token(id).isPresent());
        String token = PREFIX + id + "_" + SecretHasher.newSecret();
        Instant now = clock.instant();
        CredentialStore.Token info = new CredentialStore.Token(
                id,
                hasher.hash(token),
                name,
                scopes,
                createdBy,
                now,
                lifetime.map(now::plus).orElse(null),
                null);
        store.putToken(info);
        return new Created(token, info);
    }

    /** The grant for a presented token, and records its use. Empty if invalid, revoked or expired. */
    public Optional<TokenGrant> authenticate(String token) {
        return check(token, true);
    }

    /** Like {@link #authenticate} but without recording a use (re-checks of open streams). */
    public Optional<TokenGrant> peek(String token) {
        return check(token, false);
    }

    public boolean revoke(String id) {
        return store.removeToken(id);
    }

    public List<CredentialStore.Token> list() {
        return store.tokens();
    }

    private Optional<TokenGrant> check(String token, boolean recordUse) {
        var matcher = FORMAT.matcher(token);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Optional<CredentialStore.Token> stored = store.token(matcher.group(1));
        if (stored.isEmpty() || !hasher.matches(token, stored.get().hash())) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        CredentialStore.Token info = stored.get();
        if (info.expiresAt() != null && !now.isBefore(info.expiresAt())) {
            return Optional.empty();
        }
        if (recordUse) {
            store.touchToken(info.id(), now);
        }
        return Optional.of(new TokenGrant(info.id(), info.name(), info.scopes()));
    }

    private String newId() {
        StringBuilder id = new StringBuilder(ID_LENGTH);
        for (int i = 0; i < ID_LENGTH; i++) {
            id.append(ID_ALPHABET.charAt(random.nextInt(ID_ALPHABET.length())));
        }
        return id.toString();
    }
}
