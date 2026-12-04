package io.github.jopojp.uplink.core.history;

import java.util.List;

/**
 * One resolution of the history: buckets of {@code seconds} of active runtime, kept for {@code
 * retentionSeconds} of active runtime (0 keeps them forever). Ages count active runtime, so a
 * server that is off for a week loses nothing.
 */
public record Tier(int id, long seconds, long retentionSeconds) {
    /** Defaults (plan §6): 1 s for 1 h, 1 min for 7 d, 1 h for 1 year, 1 d forever. */
    public static final List<Tier> DEFAULTS = List.of(
            new Tier(0, 1, 3_600),
            new Tier(1, 60, 7 * 86_400),
            new Tier(2, 3_600, 365 * 86_400),
            new Tier(3, 86_400, 0));

    public Tier {
        if (seconds < 1 || retentionSeconds < 0) {
            throw new IllegalArgumentException("invalid tier " + id);
        }
    }
}
