package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.security.CredentialKeyCheck;
import io.github.jopojp.uplink.core.security.InstanceKey;
import io.github.jopojp.uplink.core.security.KeyPurpose;
import io.github.jopojp.uplink.core.security.SecretHasher;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApiTokensTest {
    @TempDir
    Path dir;

    private final InstanceKey key = InstanceKey.generate();
    private Instant now = Instant.parse("2026-12-04T10:00:00Z");

    private Path file() {
        return dir.resolve("credentials.json");
    }

    private ApiTokens tokens(CredentialStore store) {
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        return new ApiTokens(store, new SecretHasher(key, KeyPurpose.API_TOKEN), clock);
    }

    private ApiTokens tokens() {
        return tokens(CredentialStore.load(file(), Runnable::run));
    }

    @Test
    void createdTokenAuthenticatesWithItsScopes() {
        ApiTokens tokens = tokens();

        ApiTokens.Created created = tokens.create("grafana", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.empty());

        assertTrue(created.token().matches("uplink_[a-z0-9]{8}_[A-Za-z0-9_-]{43}"), created.token());
        TokenGrant grant = tokens.authenticate(created.token()).orElseThrow();
        assertEquals(created.info().id(), grant.id());
        assertEquals(Set.of(Scopes.SERVER_READ), grant.scopes());
        assertFalse(created.toString().contains(created.token()), "toString never reveals the token");
    }

    @Test
    void onlyTheHashIsStoredAndTokensSurviveARestart() throws IOException {
        ApiTokens.Created created = tokens().create("script", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.empty());

        assertFalse(Files.readString(file()).contains(created.token().substring(16)));
        assertTrue(tokens().authenticate(created.token()).isPresent());
    }

    @Test
    void rejectsForgedRevokedAndExpiredTokens() {
        ApiTokens tokens = tokens();
        ApiTokens.Created created =
                tokens.create("short", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.of(Duration.ofDays(1)));
        String forged = created.token().substring(0, created.token().length() - 1)
                + (created.token().endsWith("A") ? "B" : "A");

        assertTrue(tokens.authenticate(forged).isEmpty());
        assertTrue(tokens.authenticate("Bearer " + created.token()).isEmpty());
        assertTrue(tokens.authenticate("uplink_aaaaaaaa_" + "x".repeat(43)).isEmpty());

        now = now.plus(Duration.ofDays(1));
        assertTrue(tokens.authenticate(created.token()).isEmpty(), "expired");

        ApiTokens.Created other = tokens.create("other", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.empty());
        assertTrue(tokens.revoke(other.info().id()));
        assertTrue(tokens.authenticate(other.token()).isEmpty(), "revoked");
    }

    @Test
    void recordsLastUseButPeekDoesNot() {
        ApiTokens tokens = tokens();
        ApiTokens.Created created = tokens.create("script", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.empty());

        tokens.peek(created.token());
        assertEquals(null, tokens.list().get(0).lastUsedAt());
        tokens.authenticate(created.token());
        assertEquals(now, tokens.list().get(0).lastUsedAt());
    }

    @Test
    void validatesNamesAndScopes() {
        ApiTokens tokens = tokens();

        assertThrows(
                IllegalArgumentException.class,
                () -> tokens.create("", Set.of(Scopes.SERVER_READ), "x", Optional.empty()));
        assertThrows(
                IllegalArgumentException.class,
                () -> tokens.create("a/b", Set.of(Scopes.SERVER_READ), "x", Optional.empty()));
        assertThrows(
                IllegalArgumentException.class, () -> tokens.create("ok", Set.of("admin:all"), "x", Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> tokens.create("ok", Set.of(), "x", Optional.empty()));
    }

    @Test
    void aChangedInstanceKeyDeletesTokensToo() {
        CredentialStore store = CredentialStore.load(file(), Runnable::run);
        CredentialKeyCheck.reconcile(store, key);
        tokens(store).create("script", Set.of(Scopes.SERVER_READ), "Jopo_JP", Optional.empty());

        CredentialStore copied = CredentialStore.load(file(), Runnable::run);
        assertEquals(CredentialKeyCheck.Outcome.CLEARED, CredentialKeyCheck.reconcile(copied, InstanceKey.generate()));

        assertTrue(copied.tokens().isEmpty());
    }
}
