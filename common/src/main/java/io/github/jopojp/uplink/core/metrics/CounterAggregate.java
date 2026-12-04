package io.github.jopojp.uplink.core.metrics;

/**
 * Counter samples over a time bucket as the increase ({@code delta}). A value lower than the
 * previous one is a reset (e.g. a restart): counting continues from zero instead of going negative.
 *
 * @param last the last observed value, to continue in the next bucket
 */
public record CounterAggregate(long delta, long resets, long last) implements Aggregate {
    public static CounterAggregate start(long value) {
        return new CounterAggregate(0, 0, value);
    }

    public CounterAggregate observe(long value) {
        if (value < last) {
            return new CounterAggregate(delta + value, resets + 1, value);
        }
        return new CounterAggregate(delta + (value - last), resets, value);
    }

    /** Combines consecutive buckets; {@code other} is the later one. */
    public CounterAggregate merge(CounterAggregate other) {
        return new CounterAggregate(delta + other.delta, resets + other.resets, other.last);
    }

    @Override
    public Aggregate mergeWith(Aggregate other) {
        if (!(other instanceof CounterAggregate same)) {
            throw new IllegalArgumentException("cannot merge " + getClass().getSimpleName() + " with " + other);
        }
        return merge(same);
    }
}
