package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionsTest {
    private static final Principal ALEX =
            new Principal(UUID.fromString("00000000-0000-0000-0000-00000000a1e4"), "Alex");
    private static final Principal STEVE =
            new Principal(UUID.fromString("00000000-0000-0000-0000-0000000057e7"), "Steve");

    @TempDir
    Path dir;

    private final InstanceKey key = InstanceKey.generate();
    private Instant now = Instant.parse("2026-12-03T20:00:00Z");

    private Path file() {
        return dir.resolve("uplink").resolve("credentials.json");
    }

    private CredentialStore store() {
        return CredentialStore.load(file(), Runnable::run);
    }

    private Sessions sessions(CredentialStore store) {
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        return new Sessions(store, new SecretHasher(key, KeyPurpose.SESSION), clock);
    }

    private static Optional<Sessions.Resolved> resolve(Sessions sessions, String secret) {
        return sessions.resolve(secret, principal -> false);
    }

    @Test
    void issuedSessionResolvesToItsPlayer() {
        Sessions sessions = sessions(store());

        String secret = sessions.issue(ALEX, false);

        Sessions.Resolved resolved = resolve(sessions, secret).orElseThrow();
        assertEquals(ALEX, resolved.principal());
        assertTrue(resolved.rotatedSecret().isEmpty());
        assertTrue(resolve(sessions, "unknown").isEmpty());
    }

    @Test
    void onlyHashesAreStored() throws IOException {
        Sessions sessions = sessions(store());

        String secret = sessions.issue(ALEX, false);

        assertFalse(Files.readString(file()).contains(secret));
    }

    @Test
    void sessionsSurviveARestart() {
        String secret = sessions(store()).issue(ALEX, false);

        assertEquals(ALEX, resolve(sessions(store()), secret).orElseThrow().principal());
    }

    @Test
    void idleSessionsExpireAfterSevenDays() {
        Sessions sessions = sessions(store());
        String secret = sessions.issue(ALEX, false);

        now = now.plus(Duration.ofDays(6));
        assertTrue(resolve(sessions, secret).isPresent(), "use within 7 days keeps it alive");
        now = now.plus(Duration.ofDays(7)).plusSeconds(1);
        assertTrue(resolve(sessions, secret).isEmpty());
    }

    @Test
    void sessionsExpireThirtyDaysAfterLoginEvenWhenUsed() {
        Sessions sessions = sessions(store());
        String secret = sessions.issue(ALEX, false);

        for (int day = 1; day <= 29; day++) {
            now = now.plus(Duration.ofDays(1));
            assertTrue(resolve(sessions, secret).isPresent(), "day " + day);
        }
        now = now.plus(Duration.ofDays(1)).plusSeconds(1);
        assertTrue(resolve(sessions, secret).isEmpty());
    }

    @Test
    void roleChangeRotatesTheSessionId() {
        Sessions sessions = sessions(store());
        String secret = sessions.issue(ALEX, false);

        Sessions.Resolved resolved = sessions.resolve(secret, principal -> true).orElseThrow();

        String rotated = resolved.rotatedSecret().orElseThrow();
        assertNotEquals(secret, rotated);
        assertTrue(resolve(sessions, secret).isEmpty(), "the old id stops working");
        Sessions.Resolved again = sessions.resolve(rotated, principal -> true).orElseThrow();
        assertTrue(again.rotatedSecret().isEmpty());
        assertEquals(resolved.expiresAt(), again.expiresAt(), "rotation keeps the absolute expiry");
    }

    @Test
    void revokeEndsOneOrAllSessionsOfAPlayer() {
        Sessions sessions = sessions(store());
        String phone = sessions.issue(ALEX, false);
        String laptop = sessions.issue(ALEX, false);
        String other = sessions.issue(STEVE, false);

        assertTrue(sessions.revoke(phone));
        assertTrue(resolve(sessions, phone).isEmpty());
        assertEquals(1, sessions.list(ALEX.id()).size());

        assertEquals(1, sessions.revokeAll(ALEX.id()));
        assertTrue(resolve(sessions, laptop).isEmpty());
        assertTrue(resolve(sessions, other).isPresent());
    }

    @Test
    void changedInstanceKeyDeletesAllSessions() {
        CredentialStore store = store();
        Sessions sessions = sessions(store);
        CredentialKeyCheck.reconcile(store, key);
        String secret = sessions.issue(ALEX, false);

        CredentialStore reloaded = store();
        assertEquals(CredentialKeyCheck.Outcome.MATCHED, CredentialKeyCheck.reconcile(reloaded, key));
        assertTrue(resolve(sessions(reloaded), secret).isPresent());

        CredentialStore copied = store();
        assertEquals(CredentialKeyCheck.Outcome.CLEARED, CredentialKeyCheck.reconcile(copied, InstanceKey.generate()));
        assertTrue(copied.isEmpty());
        assertTrue(store().isEmpty(), "the deletion is persisted");
    }

    @Test
    void unreadableFileIsReportedAndStartsEmpty() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{ broken");

        CredentialStore store = store();

        assertTrue(store.isEmpty());
        assertEquals(1, store.problems().size());
        assertTrue(store.keyFingerprint().isEmpty(), "unknown fingerprint forces a clean start");
    }
}
