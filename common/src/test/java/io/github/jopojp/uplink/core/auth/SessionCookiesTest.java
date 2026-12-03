package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SessionCookiesTest {
    @Test
    void sessionCookieIsHttpOnlyAndStrict() {
        String cookie = SessionCookies.session("abc", Duration.ofDays(30), false);

        assertEquals("uplink_session=abc; Path=/; Max-Age=2592000; HttpOnly; SameSite=Strict", cookie);
        assertTrue(SessionCookies.session("abc", Duration.ofDays(1), true).endsWith("; Secure"));
    }

    @Test
    void clearingCookieExpiresImmediately() {
        assertEquals("uplink_session=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict", SessionCookies.clear(false));
    }

    @Test
    void readsTheSessionFromTheCookieHeader() {
        assertEquals(Optional.of("abc"), SessionCookies.read("theme=dark; uplink_session=abc; x=1"));
        assertEquals(Optional.empty(), SessionCookies.read("theme=dark"));
        assertEquals(Optional.empty(), SessionCookies.read(null));
        assertEquals(Optional.empty(), SessionCookies.read("uplink_session="));
    }
}
