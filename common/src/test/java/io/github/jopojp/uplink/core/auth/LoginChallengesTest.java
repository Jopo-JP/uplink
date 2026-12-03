package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LoginChallengesTest {
    private static final Principal ALEX =
            new Principal(UUID.fromString("00000000-0000-0000-0000-00000000a1e4"), "Alex");
    private static final Principal STEVE =
            new Principal(UUID.fromString("00000000-0000-0000-0000-0000000057e7"), "Steve");

    private Instant now = Instant.parse("2026-12-03T20:00:00Z");
    private final LoginChallenges login = new LoginChallenges(new Clock() {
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
    });

    private LoginChallenges.Created create(String ip) {
        return assertInstanceOf(LoginChallenges.Created.class, login.create(ip));
    }

    @Test
    void codesAreSixUnambiguousCharacters() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 9; i++) {
            String code = create("10.0.0." + i).code();
            assertTrue(code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}"), code);
            codes.add(code);
        }
        assertEquals(9, codes.size());
    }

    @Test
    void linkingACodeLogsTheBrowserIn() {
        LoginChallenges.Created created = create("10.0.0.1");

        assertInstanceOf(LoginChallenges.Pending.class, login.poll(created.secret()));
        assertInstanceOf(LoginChallenges.LinkSucceeded.class, login.link(created.code(), ALEX));

        LoginChallenges.Linked linked = assertInstanceOf(LoginChallenges.Linked.class, login.poll(created.secret()));
        assertEquals(ALEX, linked.principal());
        assertInstanceOf(LoginChallenges.Gone.class, login.poll(created.secret()), "a challenge logs in once");
    }

    @Test
    void codeInputIsCaseAndSpaceInsensitive() {
        LoginChallenges.Created created = create("10.0.0.1");
        String typed = " " + created.code().substring(0, 3).toLowerCase() + "-"
                + created.code().substring(3) + " ";

        assertInstanceOf(LoginChallenges.LinkSucceeded.class, login.link(typed, ALEX));
    }

    @Test
    void aCodeCanOnlyBeUsedOnce() {
        LoginChallenges.Created created = create("10.0.0.1");
        login.link(created.code(), ALEX);

        assertInstanceOf(LoginChallenges.LinkFailed.class, login.link(created.code(), STEVE));
        assertEquals(ALEX, ((LoginChallenges.Linked) login.poll(created.secret())).principal());
    }

    @Test
    void codesExpireAfterSixtySeconds() {
        LoginChallenges.Created created = create("10.0.0.1");
        assertEquals(now.plusSeconds(60), created.expiresAt());

        now = now.plusSeconds(61);

        assertInstanceOf(LoginChallenges.LinkFailed.class, login.link(created.code(), ALEX));
        assertInstanceOf(LoginChallenges.Gone.class, login.poll(created.secret()));
    }

    @Test
    void linkedButUncollectedLoginsExpireToo() {
        LoginChallenges.Created created = create("10.0.0.1");
        login.link(created.code(), ALEX);

        now = now.plus(Duration.ofMinutes(2));

        assertInstanceOf(LoginChallenges.Gone.class, login.poll(created.secret()));
    }

    @Test
    void fiveWrongCodesLockThePlayerOutForFiveMinutes() {
        LoginChallenges.Created created = create("10.0.0.1");
        for (int i = 0; i < 5; i++) {
            assertInstanceOf(LoginChallenges.LinkFailed.class, login.link("ZZZZZZ", ALEX));
        }

        LoginChallenges.LockedOut locked =
                assertInstanceOf(LoginChallenges.LockedOut.class, login.link(created.code(), ALEX));
        assertEquals(Duration.ofMinutes(5), locked.retryAfter());
        assertInstanceOf(LoginChallenges.LinkSucceeded.class, login.link(created.code(), STEVE), "others are fine");

        now = now.plus(Duration.ofMinutes(5)).plusSeconds(1);
        LoginChallenges.Created next = create("10.0.0.1");
        assertInstanceOf(LoginChallenges.LinkSucceeded.class, login.link(next.code(), ALEX));
    }

    @Test
    void successResetsTheFailureCount() {
        for (int i = 0; i < 4; i++) {
            login.link("ZZZZZZ", ALEX);
        }
        login.link(create("10.0.0.1").code(), ALEX);
        for (int i = 0; i < 4; i++) {
            login.link("ZZZZZZ", ALEX);
        }

        assertInstanceOf(
                LoginChallenges.LinkSucceeded.class,
                login.link(create("10.0.0.1").code(), ALEX));
    }

    @Test
    void challengesPerIpAreRateLimited() {
        for (int i = 0; i < LoginChallenges.MAX_CHALLENGES_PER_IP; i++) {
            create("10.0.0.1");
        }

        LoginChallenges.RateLimited limited =
                assertInstanceOf(LoginChallenges.RateLimited.class, login.create("10.0.0.1"));
        assertTrue(limited.retryAfter().compareTo(Duration.ZERO) > 0);
        create("10.0.0.2");

        now = now.plus(LoginChallenges.CHALLENGE_WINDOW).plusSeconds(1);
        create("10.0.0.1");
    }

    @Test
    void globalLimitsCapPendingChallengesAndAttempts() {
        for (int i = 0; i < LoginChallenges.MAX_PENDING; i++) {
            login.create("10.1." + (i / 250) + "." + (i % 250));
        }
        assertInstanceOf(LoginChallenges.RateLimited.class, login.create("10.9.9.9"));

        for (int i = 0; i < LoginChallenges.MAX_ATTEMPTS_PER_MINUTE; i++) {
            login.link("ZZZZZZ", new Principal(UUID.randomUUID(), "p" + i));
        }
        assertInstanceOf(LoginChallenges.LockedOut.class, login.link("ZZZZZZ", STEVE));
    }

    @Test
    void secretsAreLongAndDifferFromCodes() {
        LoginChallenges.Created created = create("10.0.0.1");

        assertEquals(43, created.secret().length());
        assertNotEquals(created.code(), created.secret());
    }
}
