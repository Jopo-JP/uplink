package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.security.SecretHasher;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Login by code. A browser asks for a challenge and shows its code; the player types {@code
 * /uplink link <code>} in game; the browser then collects a session.
 *
 * <ul>
 *   <li>Codes: 6 characters without look-alikes (I, O, 0, 1), about 30 bits, valid for {@link
 *       #CODE_LIFETIME}. A code links at most once.
 *   <li>Players: {@link #MAX_FAILURES} wrong codes lock the player out for {@link #LOCKOUT}.
 *   <li>Browsers: at most {@link #MAX_CHALLENGES_PER_IP} challenges per IP in {@link
 *       #CHALLENGE_WINDOW}.
 *   <li>Global: at most {@link #MAX_PENDING} open challenges and {@link #MAX_ATTEMPTS_PER_MINUTE}
 *       link attempts per minute.
 * </ul>
 *
 * State is in memory only; a restart cancels open logins.
 */
public final class LoginChallenges {
    public static final Duration CODE_LIFETIME = Duration.ofSeconds(60);
    /** How long a linked browser has to collect its session. */
    public static final Duration COLLECT_LIFETIME = Duration.ofSeconds(60);

    public static final int MAX_FAILURES = 5;
    public static final Duration LOCKOUT = Duration.ofMinutes(5);
    public static final int MAX_CHALLENGES_PER_IP = 10;
    public static final Duration CHALLENGE_WINDOW = Duration.ofMinutes(5);
    public static final int MAX_PENDING = 200;
    public static final int MAX_ATTEMPTS_PER_MINUTE = 60;

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final Duration MINUTE = Duration.ofMinutes(1);

    public sealed interface CreateResult permits Created, RateLimited {}

    /** @param secret goes into the browser's login cookie; never shown */
    public record Created(String code, String secret, Instant expiresAt) implements CreateResult {}

    public record RateLimited(Duration retryAfter) implements CreateResult {}

    public sealed interface PollResult permits Pending, Linked, Gone {}

    public record Pending(Instant expiresAt) implements PollResult {}

    public record Linked(Principal principal) implements PollResult {}

    /** Unknown, expired or already used; the browser starts over. */
    public record Gone() implements PollResult {}

    public sealed interface LinkResult permits LinkSucceeded, LinkFailed, LockedOut {}

    public record LinkSucceeded() implements LinkResult {}

    /** Unknown, expired or already used code. Counts as a failure for the player. */
    public record LinkFailed() implements LinkResult {}

    public record LockedOut(Duration retryAfter) implements LinkResult {}

    private static final class Challenge {
        final String code;
        final String secret;
        final Instant expiresAt;
        Principal linkedBy;
        Instant linkedAt;

        Challenge(String code, String secret, Instant expiresAt) {
            this.code = code;
            this.secret = secret;
            this.expiresAt = expiresAt;
        }
    }

    private static final class Failures {
        int count;
        Instant lockedUntil = Instant.MIN;
    }

    private final Clock clock;
    private final int maxChallengesPerIp;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Challenge> bySecret = new HashMap<>();
    private final Map<String, Challenge> byCode = new HashMap<>();
    private final Map<String, Deque<Instant>> createdByIp = new HashMap<>();
    private final Map<UUID, Failures> failures = new HashMap<>();
    private final Deque<Instant> attempts = new ArrayDeque<>();

    public LoginChallenges(Clock clock) {
        this(clock, MAX_CHALLENGES_PER_IP);
    }

    /** @param maxChallengesPerIp per-IP limit; only test and development servers change it */
    public LoginChallenges(Clock clock, int maxChallengesPerIp) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.maxChallengesPerIp = maxChallengesPerIp;
    }

    public synchronized CreateResult create(String ip) {
        Instant now = clock.instant();
        cleanUp(now);
        Deque<Instant> recent = createdByIp.computeIfAbsent(ip, key -> new ArrayDeque<>());
        if (recent.size() >= maxChallengesPerIp) {
            return new RateLimited(Duration.between(now, recent.peekFirst().plus(CHALLENGE_WINDOW)));
        }
        if (bySecret.size() >= MAX_PENDING) {
            return new RateLimited(CODE_LIFETIME);
        }
        String code;
        do {
            code = newCode();
        } while (byCode.containsKey(code));
        Challenge challenge = new Challenge(code, SecretHasher.newSecret(), now.plus(CODE_LIFETIME));
        bySecret.put(challenge.secret, challenge);
        byCode.put(code, challenge);
        recent.addLast(now);
        return new Created(code, challenge.secret, challenge.expiresAt);
    }

    /** Called by the browser with the secret from its login cookie. */
    public synchronized PollResult poll(String secret) {
        Instant now = clock.instant();
        cleanUp(now);
        Challenge challenge = bySecret.get(secret);
        if (challenge == null) {
            return new Gone();
        }
        if (challenge.linkedBy == null) {
            return new Pending(challenge.expiresAt);
        }
        bySecret.remove(secret);
        return new Linked(challenge.linkedBy);
    }

    /** Called by {@code /uplink link <code>} for the player who typed it. */
    public synchronized LinkResult link(String typedCode, Principal player) {
        Instant now = clock.instant();
        cleanUp(now);
        Failures own = failures.computeIfAbsent(player.id(), id -> new Failures());
        if (now.isBefore(own.lockedUntil)) {
            return new LockedOut(Duration.between(now, own.lockedUntil));
        }
        if (attempts.size() >= MAX_ATTEMPTS_PER_MINUTE) {
            return new LockedOut(Duration.between(now, attempts.peekFirst().plus(MINUTE)));
        }
        attempts.addLast(now);

        Challenge challenge = byCode.remove(normalize(typedCode));
        if (challenge == null) {
            own.count++;
            if (own.count >= MAX_FAILURES) {
                own.count = 0;
                own.lockedUntil = now.plus(LOCKOUT);
            }
            return new LinkFailed();
        }
        challenge.linkedBy = player;
        challenge.linkedAt = now;
        failures.remove(player.id());
        return new LinkSucceeded();
    }

    static String normalize(String typed) {
        StringBuilder code = new StringBuilder();
        for (char c : typed.toUpperCase(Locale.ROOT).toCharArray()) {
            if (ALPHABET.indexOf(c) >= 0) {
                code.append(c);
            }
        }
        return code.toString();
    }

    private String newCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    private void cleanUp(Instant now) {
        Iterator<Challenge> it = bySecret.values().iterator();
        while (it.hasNext()) {
            Challenge challenge = it.next();
            boolean expired = challenge.linkedBy == null
                    ? now.isAfter(challenge.expiresAt)
                    : now.isAfter(challenge.linkedAt.plus(COLLECT_LIFETIME));
            if (expired) {
                it.remove();
                byCode.remove(challenge.code, challenge);
            }
        }
        createdByIp.values().forEach(times -> {
            while (!times.isEmpty() && !now.isBefore(times.peekFirst().plus(CHALLENGE_WINDOW))) {
                times.removeFirst();
            }
        });
        createdByIp.values().removeIf(Deque::isEmpty);
        while (!attempts.isEmpty() && !now.isBefore(attempts.peekFirst().plus(MINUTE))) {
            attempts.removeFirst();
        }
        failures.values().removeIf(entry -> entry.count == 0 && !now.isBefore(entry.lockedUntil));
    }
}
