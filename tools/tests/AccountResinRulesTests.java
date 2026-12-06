package com.wishkeep.app;

/** Synthetic clock/account fixtures. Does not call Android, the game, or a real account. */
public final class AccountResinRulesTests {
    private static int checks;
    private static final long AT = 1_800_000_000_000L;
    private static final long TICK = 480_000L;

    private static void equal(long expected, long actual, String label) {
        checks++;
        if (expected != actual)
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }

    private static void truth(boolean expected, boolean actual, String label) {
        checks++;
        if (expected != actual) throw new AssertionError(label);
    }

    private static void rejects(Runnable action, String label) {
        checks++;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid fixture: " + label);
    }

    public static void main(String[] args) {
        partialIntervals();
        capacityAndClockEdges();
        pollAcknowledgments();
        malformedReadings();
        System.out.println("PASS: " + checks + " account-resin assertions. Synthetic clocks and readings only.");
    }

    private static void partialIntervals() {
        // 198 resin, with 6m30s left until the next point, then one full interval.
        long full = AT + 2 * TICK - 90_000L;
        long first = full - TICK;
        equal(198, AccountResinRules.estimated(198, 200, AT, full, AT), "observed reading");
        equal(198, AccountResinRules.estimated(198, 200, AT, full, first - 1), "partial interval not rounded up");
        equal(199, AccountResinRules.estimated(198, 200, AT, full, first), "first point at precise boundary");
        equal(199, AccountResinRules.estimated(198, 200, AT, full, full - 1), "full interval not rounded up");
        equal(200, AccountResinRules.estimated(198, 200, AT, full, full), "capacity at full time");
        equal(200, AccountResinRules.estimated(198, 200, AT, full, full + 10 * TICK), "capacity remains capped");
        equal(first, AccountResinRules.thresholdAt(198, 200, 199, AT, full), "threshold uses partial interval");
        equal(full, AccountResinRules.thresholdAt(198, 200, 200, AT, full), "full threshold uses server time");
        equal(AT, AccountResinRules.thresholdAt(198, 200, 198, AT, full), "reached threshold is immediate");
        equal(AT, AccountResinRules.thresholdAt(198, 200, 1, AT, full), "earlier threshold is immediate");

        // Polling the same server recovery time does not restart the partial interval.
        long poll = AT + 120_000L;
        equal(first, AccountResinRules.thresholdAt(198, 200, 199, poll, full), "poll retains first-point time");
        equal(199, AccountResinRules.estimated(198, 200, poll, full, first), "poll retains first-point estimate");
        equal(full, AccountResinRules.thresholdAt(199, 200, 200, first + 30_000L, full), "new count retains full time");

        long fromZeroFull = AT + 199 * TICK + 123_000L;
        equal(0, AccountResinRules.estimated(0, 200, AT, fromZeroFull, AT + 122_999L), "zero remains zero before first point");
        equal(1, AccountResinRules.estimated(0, 200, AT, fromZeroFull, AT + 123_000L), "zero reading first point");
        equal(AT + 19 * TICK + 123_000L,
                AccountResinRules.thresholdAt(0, 200, 20, AT, fromZeroFull), "distant threshold includes partial interval");
    }

    private static void capacityAndClockEdges() {
        equal(200, AccountResinRules.estimated(200, 200, AT, 0, AT + TICK), "capacity needs no future timer");
        equal(260, AccountResinRules.estimated(260, 200, AT, 0, AT + 100 * TICK), "over-cap reading is preserved");
        equal(AT, AccountResinRules.thresholdAt(260, 200, 200, AT, 0), "over-cap threshold is already reached");
        equal(2_000, AccountResinRules.estimated(2_000, 1_999, AT, 0, Long.MAX_VALUE), "maximum over-cap reading does not grow");
        equal(2_000, AccountResinRules.estimated(1_999, 2_000, AT, AT + 1, AT + 1), "capacity is supplied by account");
        equal(1, AccountResinRules.estimated(0, 1, AT, AT + 1, AT + 1), "minimum supported capacity");
        equal(AT + 130_000L, AccountResinRules.thresholdAt(1, 2, 2, AT, AT + 130_000L), "nonstandard small capacity");
        equal(150, AccountResinRules.estimated(150, 200, AT, AT + 50 * TICK, AT - 1), "clock rollback preserves observed count");
        equal(150, AccountResinRules.estimated(150, 200, AT, AT + 50 * TICK, Long.MIN_VALUE), "extreme clock rollback cannot overflow");
        equal(150, AccountResinRules.estimated(150, 200, AT, Long.MAX_VALUE, AT + 1), "far recovery clamps to observed count");
        equal(199, AccountResinRules.estimated(150, 200, AT, Long.MAX_VALUE, Long.MAX_VALUE - 1), "ceil division near long maximum");
        equal(200, AccountResinRules.estimated(150, 200, AT, Long.MAX_VALUE, Long.MAX_VALUE), "maximum full timestamp");
        equal(Long.MAX_VALUE - 10 * TICK,
                AccountResinRules.thresholdAt(150, 200, 190, AT, Long.MAX_VALUE), "threshold subtraction does not overflow");
        equal(AT, AccountResinRules.thresholdAt(0, 200, 1, AT, AT + 1), "inconsistent early recovery never schedules in past");
        equal(1_999, AccountResinRules.estimated(1_999, 2_000, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE),
                "observation remains authoritative at same instant");
    }

    private static void pollAcknowledgments() {
        boolean acknowledged = false;
        truth(false, AccountResinRules.keepAcknowledgment(acknowledged, 198, 199), "below-threshold first poll");
        truth(false, AccountResinRules.keepAcknowledgment(acknowledged, 199, 199), "reaching threshold does not invent acknowledgment");
        acknowledged = true; // The caller records that the notification was delivered/requested.
        truth(true, AccountResinRules.keepAcknowledgment(acknowledged, 199, 199), "same threshold poll preserves acknowledgment");
        truth(true, AccountResinRules.keepAcknowledgment(acknowledged, 200, 199), "later poll preserves acknowledgment");
        truth(true, AccountResinRules.keepAcknowledgment(acknowledged, 260, 199), "refill above cap does not repeat threshold");
        acknowledged = AccountResinRules.keepAcknowledgment(acknowledged, 198, 199);
        truth(false, acknowledged, "spending below threshold rearms the cycle");
        truth(false, AccountResinRules.keepAcknowledgment(acknowledged, 199, 199), "next recovery remains ready for a new notice");
        truth(false, AccountResinRules.keepAcknowledgment(true, 0, 1), "zero reading rearms smallest threshold");
        truth(true, AccountResinRules.keepAcknowledgment(true, 2_000, 2_000), "maximum reading and threshold");
    }

    private static void malformedReadings() {
        rejects(() -> AccountResinRules.estimated(-1, 200, AT, AT + TICK, AT), "negative current");
        rejects(() -> AccountResinRules.estimated(2_001, 200, AT, 0, AT), "current above supported bound");
        rejects(() -> AccountResinRules.estimated(0, 0, AT, AT + TICK, AT), "zero capacity");
        rejects(() -> AccountResinRules.estimated(0, 2_001, AT, AT + TICK, AT), "capacity above supported bound");
        rejects(() -> AccountResinRules.estimated(100, 200, 0, AT, AT), "unset observation");
        rejects(() -> AccountResinRules.estimated(100, 200, -1, AT, AT), "negative observation");
        rejects(() -> AccountResinRules.estimated(100, 200, AT, 0, AT), "missing recovery below cap");
        rejects(() -> AccountResinRules.estimated(100, 200, AT, 0, AT - 1), "rollback cannot hide missing recovery");
        rejects(() -> AccountResinRules.estimated(100, 200, AT, AT - 1, AT), "recovery before observation");
        rejects(() -> AccountResinRules.estimated(200, 200, AT, AT - 1, AT), "malformed provided recovery at cap");
        rejects(() -> AccountResinRules.estimated(100, 200, AT, -1, AT), "negative recovery");
        rejects(() -> AccountResinRules.thresholdAt(100, 200, 0, AT, AT + TICK), "zero threshold");
        rejects(() -> AccountResinRules.thresholdAt(100, 200, 201, AT, AT + TICK), "threshold above natural capacity");
        rejects(() -> AccountResinRules.thresholdAt(100, 200, 110, AT, 0), "missing threshold recovery");
        rejects(() -> AccountResinRules.thresholdAt(100, 200, 50, AT, 0), "reached threshold still requires valid below-cap reading");
        rejects(() -> AccountResinRules.thresholdAt(200, 200, 200, 0, 0), "cap does not hide missing observation");
        rejects(() -> AccountResinRules.keepAcknowledgment(true, -1, 100), "negative acknowledgment reading");
        rejects(() -> AccountResinRules.keepAcknowledgment(true, 2_001, 100), "excessive acknowledgment reading");
        rejects(() -> AccountResinRules.keepAcknowledgment(true, 100, 0), "zero acknowledgment threshold");
        rejects(() -> AccountResinRules.keepAcknowledgment(true, 100, 2_001), "excessive acknowledgment threshold");
    }
}
