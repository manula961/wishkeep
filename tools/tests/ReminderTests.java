package com.wishkeep.app;

import java.time.Instant;
import java.time.LocalDate;
import java.util.TimeZone;

/** Deterministic clock fixtures; no Android device, network, or game account is used. */
public final class ReminderTests {
    private static int assertions;
    private static long at(String value) { return Instant.parse(value).toEpochMilli(); }
    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
    private static void equal(long actual, long expected, String label) {
        check(actual == expected, label + " (actual " + actual + ", expected " + expected + ")");
    }
    private static void rejects(Runnable call, String label) {
        assertions++;
        try { call.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejection: " + label);
    }

    public static void main(String[] args) {
        long sundayAsia = at("2026-12-05T20:00:00Z");
        long sundayEurope = at("2026-12-06T03:00:00Z");
        long sundayAmerica = at("2026-12-06T09:00:00Z");
        for (String server : new String[]{"asia", "tw", "europe", "america"}) {
            long reset = "europe".equals(server) ? sundayEurope : "america".equals(server) ? sundayAmerica : sundayAsia;
            equal(ReminderRules.serverDay(reset - 1, server), 6, server + " remains Saturday just before reset");
            equal(ReminderRules.serverDay(reset, server), 7, server + " Sunday starts at reset");
            equal(ReminderRules.currentResetAt(reset + 12345, server), reset, server + " current reset");
            equal(ReminderRules.nextResetAt(reset - 1, server), reset, server + " upcoming reset");
            equal(ReminderRules.nextResetAt(reset, server), reset + 86400000, server + " next reset after boundary");
            equal(ReminderRules.gameEpochDay(reset, server), LocalDate.of(2026, 12, 6).toEpochDay(), server + " game date is server date");
        }
        equal(ReminderRules.serverOffset("asia").getTotalSeconds(), 28800, "Asia UTC+8");
        equal(ReminderRules.serverOffset("tw").getTotalSeconds(), 28800, "TW/HK/MO UTC+8");
        equal(ReminderRules.serverOffset("europe").getTotalSeconds(), 3600, "Europe UTC+1");
        equal(ReminderRules.serverOffset("america").getTotalSeconds(), -18000, "America UTC-5");
        equal(ReminderRules.currentResetAt(at("2026-07-05T09:30:00Z"), "america"), at("2026-07-05T09:00:00Z"), "America does not follow summer DST");
        equal(ReminderRules.currentResetAt(at("2026-07-05T03:30:00Z"), "europe"), at("2026-07-05T03:00:00Z"), "Europe does not follow summer DST");
        equal(ReminderRules.gameEpochDay(at("2026-01-01T19:59:00Z"), "asia"), LocalDate.of(2026, 1, 1).toEpochDay(), "after midnight before reset remains previous game date");
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Auckland"));
            equal(ReminderRules.nextResetAt(sundayAsia, "asia"), sundayAsia + 86400000, "device timezone cannot shift server reset");
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            equal(ReminderRules.serverDay(sundayAsia, "asia"), 7, "device date cannot change server game day");
        } finally { TimeZone.setDefault(original); }

        int freedom = ReminderRules.dayMask(1, 4, 7);
        int sundayOnly = ReminderRules.dayMask(7);
        equal(ReminderRules.dayMask(7, 1, 1, 4), freedom, "unordered duplicate days normalize");
        check(!ReminderRules.availableToday(ReminderRules.dayMask(1, 4), sundayAsia, "asia"), "Sunday is not silently added to arbitrary schedules");
        check(ReminderRules.availableToday(freedom, sundayAsia, "asia"), "verified Sunday calendar is respected");
        check(!ReminderRules.availableToday(freedom, sundayAsia - 1, "asia"), "Saturday before Sunday reset not available");
        equal(ReminderRules.nextFarmAt(sundayAsia - 1, "asia", freedom), sundayAsia, "Sunday reset is the next eligible day");
        equal(ReminderRules.nextFarmAt(sundayAsia, "asia", freedom), at("2026-12-06T20:00:00Z"), "exact Sunday reset advances to Monday");
        equal(ReminderRules.nextFarmAt(sundayAsia, "asia", sundayOnly), at("2026-12-12T20:00:00Z"), "single weekly day advances a whole week");
        equal(ReminderRules.nextFarmAt(at("2026-12-07T00:00:00Z"), "asia", freedom), at("2026-12-09T20:00:00Z"), "Monday after reset advances to Thursday");
        equal(ReminderRules.nextFarmAt(sundayEurope - 1, "europe", freedom), sundayEurope, "Europe farming date uses Europe clock");
        equal(ReminderRules.nextFarmAt(sundayAmerica - 1, "america", freedom), sundayAmerica, "America farming date uses America clock");
        equal(ReminderRules.nextFarmAt(sundayAsia, "asia", 0), 0, "empty day selection has no alarm");
        long sundayEpoch = LocalDate.of(2026, 12, 6).toEpochDay();
        check(ReminderRules.farmDue(sundayAsia, sundayAsia + 3600000, "asia", freedom, Long.MIN_VALUE), "inexact delivery later on the same game day is valid");
        check(!ReminderRules.farmDue(sundayAsia, sundayAsia - 1, "asia", freedom, Long.MIN_VALUE), "clock rollback cannot fire a future reset");
        check(!ReminderRules.farmDue(sundayAsia, sundayAsia + 86400000, "asia", freedom, Long.MIN_VALUE), "yesterday's delayed alarm is discarded");
        check(!ReminderRules.farmDue(sundayAsia, sundayAsia, "asia", freedom, sundayEpoch), "duplicate farming delivery suppressed");
        check(!ReminderRules.farmDue(sundayAsia, sundayAsia, "asia", freedom, sundayEpoch + 1), "clock rollback does not repeat a previously notified day");
        check(!ReminderRules.farmDue(sundayAsia, sundayAsia, "asia", ReminderRules.dayMask(2, 5), Long.MIN_VALUE), "removed or disabled day cannot notify");
        check(!ReminderRules.farmDue(0, sundayAsia, "asia", freedom, Long.MIN_VALUE), "unscheduled material does not notify");
        check(!ReminderRules.farmDue(sundayAsia + 1, sundayAsia + 2, "asia", freedom, Long.MIN_VALUE), "stored alarm must be a real reset timestamp");

        long reading = at("2026-12-05T12:00:00Z");
        equal(ReminderRules.estimatedResin(20, 0, reading), 0, "no reading means not set");
        equal(ReminderRules.estimatedResin(20, reading, reading), 20, "new manual reading is exact at entry");
        equal(ReminderRules.estimatedResin(20, reading, reading + 479999), 20, "fractional regen minute does not round up");
        equal(ReminderRules.estimatedResin(20, reading, reading + 480000), 21, "one resin every eight minutes");
        equal(ReminderRules.estimatedResin(20, reading, reading + 959999), 21, "two points require the complete second interval");
        equal(ReminderRules.estimatedResin(199, reading, reading + 960000), 200, "natural regeneration clamps at 200");
        equal(ReminderRules.estimatedResin(200, reading, reading + 999999999999L), 200, "long elapsed interval cannot overflow the cap");
        equal(ReminderRules.estimatedResin(20, reading, reading - 86400000), 20, "backward wall clock does not subtract resin");
        equal(ReminderRules.estimatedResin(0, 1, Long.MAX_VALUE), 200, "extreme elapsed interval is bounded before integer conversion");
        equal(ReminderRules.thresholdAt(0, 180, reading), reading + 86400000, "zero to 180 takes 24 hours");
        equal(ReminderRules.fullAt(0, reading), reading + 96000000, "zero to 200 takes 26 hours 40 minutes");
        equal(ReminderRules.fullAt(199, reading), reading + 480000, "one point until full");
        equal(ReminderRules.thresholdAt(190, 180, reading), reading, "already above threshold is immediately due");
        equal(ReminderRules.fullAt(200, reading), reading, "already full deadline equals reading time");
        equal(ReminderRules.fullAt(0, 0), 0, "missing reading has no full deadline");
        equal(ReminderRules.thresholdAt(0, 200, Long.MAX_VALUE - 1), Long.MAX_VALUE, "deadline arithmetic saturates instead of wrapping negative");
        check(ReminderRules.resinDue(true, 180, 180, reading, 1, 0, reading), "at-threshold new reading notifies once immediately");
        check(!ReminderRules.resinDue(true, 180, 180, reading, 1, 1, reading + 86400000), "refresh and reboot do not re-alert the same reading");
        check(!ReminderRules.resinDue(false, 180, 180, reading, 1, 0, reading), "disabled resin reminders never fire");
        check(!ReminderRules.resinDue(true, 180, 180, 0, 1, 0, reading), "uninitialized reading never fires");
        check(!ReminderRules.resinDue(true, 180, 180, reading, 0, 0, reading), "invalid reading identifier cannot notify");
        check(!ReminderRules.resinDue(true, 179, 180, reading, 1, 0, reading + 479999), "alarm cannot notify early");
        check(ReminderRules.resinDue(true, 179, 180, reading, 1, 0, reading + 480000), "threshold reached on interval boundary");
        check(!ReminderRules.resinDue(true, 180, 180, reading, 1, 0, reading - 1), "future reading after clock skew is not due yet");
        long spentAt = reading + 480000;
        check(!ReminderRules.resinDue(true, 20, 180, spentAt, 2, 1, spentAt), "new spending reading replaces the stale deadline");
        check(ReminderRules.resinDue(true, 20, 180, spentAt, 2, 1, spentAt + 76800000), "new reading may notify at its own deadline");
        check(ReminderRules.resinDue(true, 200, 180, spentAt, 3, 2, spentAt), "manual refill creates a fresh immediate reminder");
        check(!ReminderRules.resinDue(true, 200, 180, spentAt, 3, 3, spentAt + 86400000), "refill alert still fires only once");

        rejects(() -> ReminderRules.serverOffset("colombo"), "device timezone is not a Genshin server");
        rejects(() -> ReminderRules.dayMask(0), "weekday zero");
        rejects(() -> ReminderRules.dayMask(8), "weekday eight");
        rejects(() -> ReminderRules.nextFarmAt(reading, "asia", 128), "out-of-range mask");
        rejects(() -> ReminderRules.estimatedResin(-1, reading, reading), "negative resin");
        rejects(() -> ReminderRules.estimatedResin(201, reading, reading), "above natural resin cap");
        rejects(() -> ReminderRules.thresholdAt(20, 0, reading), "threshold zero");
        rejects(() -> ReminderRules.thresholdAt(20, 201, reading), "threshold above cap");
        System.out.println("PASS: " + assertions + " reminder assertions. Fixed clocks and synthetic readings; no game account contacted.");
    }
}
