package com.wishkeep.app;

/** Pure timing rules for a resin reading supplied by the linked game account. */
public final class AccountResinRules {
    public static final long INTERVAL_MS = 480_000L;
    public static final int MAX_READING = 2_000;

    private AccountResinRules() { }

    /**
     * Estimate natural regeneration from the server's full-recovery time. All times
     * are epoch milliseconds. The observed count remains authoritative at the
     * observation instant and after a device-clock rollback. Over-cap resin never
     * grows naturally. A missing recovery time below capacity is unavailable.
     */
    public static int estimated(int current, int capacity, long observedAt, long fullAt, long now) {
        checkReading(current, capacity, observedAt, fullAt);
        if (current >= capacity || now <= observedAt) return current;
        if (now >= fullAt) return capacity;

        // At this point 0 < observedAt < now < fullAt, so subtraction is safe.
        long remaining = fullAt - now;
        // Avoid (remaining + INTERVAL_MS - 1), which could overflow a long.
        long missing = remaining / INTERVAL_MS + (remaining % INTERVAL_MS == 0 ? 0 : 1);
        long estimate = (long) capacity - missing;
        return (int) Math.max((long) current, Math.min((long) capacity, estimate));
    }

    /** Earliest threshold time implied by this reading, never before observation. */
    public static long thresholdAt(int current, int capacity, int threshold, long observedAt, long fullAt) {
        checkReading(current, capacity, observedAt, fullAt);
        if (threshold < 1 || threshold > capacity)
            throw new IllegalArgumentException("The resin reminder must be within the account's capacity.");
        if (current >= threshold) return observedAt;

        // Bounds above make this at most 1,999 intervals; no long overflow is possible.
        long afterThreshold = ((long) capacity - threshold) * INTERVAL_MS;
        long target = fullAt - afterThreshold;
        return Math.max(observedAt, target);
    }

    /**
     * Account polls must not re-arm a delivered threshold while the observed count
     * remains at or above it. Spending below the threshold starts a new cycle.
     */
    public static boolean keepAcknowledgment(boolean wasNotified, int current, int threshold) {
        checkCurrent(current);
        if (threshold < 1 || threshold > MAX_READING)
            throw new IllegalArgumentException("The resin reminder is outside the supported range.");
        return wasNotified && current >= threshold;
    }

    private static void checkReading(int current, int capacity, long observedAt, long fullAt) {
        checkCurrent(current);
        if (capacity < 1 || capacity > MAX_READING)
            throw new IllegalArgumentException("The account's resin capacity is outside the supported range.");
        if (observedAt <= 0)
            throw new IllegalArgumentException("A valid account observation time is required.");
        if (fullAt < 0 || (fullAt != 0 && fullAt < observedAt))
            throw new IllegalArgumentException("The account's resin recovery time is invalid.");
        if (current < capacity && fullAt == 0)
            throw new IllegalArgumentException("The account's resin recovery time is unavailable.");
    }

    private static void checkCurrent(int current) {
        if (current < 0 || current > MAX_READING)
            throw new IllegalArgumentException("The account's resin reading is outside the supported range.");
    }
}
