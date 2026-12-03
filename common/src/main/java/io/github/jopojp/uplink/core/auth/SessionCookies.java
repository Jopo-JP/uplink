package io.github.jopojp.uplink.core.auth;

import java.time.Duration;
import java.util.Optional;

/** The {@code uplink_session} cookie: {@code HttpOnly}, {@code SameSite=Strict}, {@code Path=/}. */
public final class SessionCookies {
    public static final String NAME = "uplink_session";

    private SessionCookies() {}

    /** @param secure add {@code Secure}; set when the client uses HTTPS (via a trusted proxy) */
    public static String session(String secret, Duration maxAge, boolean secure) {
        return cookie(secret, maxAge.toSeconds(), secure);
    }

    /** Deletes the cookie in the browser. */
    public static String clear(boolean secure) {
        return cookie("", 0, secure);
    }

    /** The session ID from a {@code Cookie} request header. */
    public static Optional<String> read(String cookieHeader) {
        if (cookieHeader == null) {
            return Optional.empty();
        }
        for (String part : cookieHeader.split(";")) {
            String trimmed = part.strip();
            if (trimmed.startsWith(NAME + "=")) {
                String value = trimmed.substring(NAME.length() + 1);
                return value.isEmpty() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private static String cookie(String value, long maxAgeSeconds, boolean secure) {
        return NAME + "=" + value + "; Path=/; Max-Age=" + maxAgeSeconds + "; HttpOnly; SameSite=Strict"
                + (secure ? "; Secure" : "");
    }
}
