package com.wishkeep.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** Pure rules for fixed server clocks and explicitly entered Original Resin readings. */
public final class ReminderRules {
    public static final int RESIN_CAPACITY = 200;
    public static final int MINUTES_PER_RESIN = 8;
    public static final long RESIN_INTERVAL_MS = 480_000L;
    public static final long DAY_MS = 86_400_000L;
    private ReminderRules() { }

    public static boolean validServer(String server) {
        return "asia".equals(server) || "europe".equals(server)
                || "america".equals(server) || "tw".equals(server);
    }

    public static ZoneOffset serverOffset(String server) {
        if ("america".equals(server)) return ZoneOffset.ofHours(-5);
        if ("europe".equals(server)) return ZoneOffset.ofHours(1);
        if ("asia".equals(server) || "tw".equals(server)) return ZoneOffset.ofHours(8);
        throw new IllegalArgumentException("Choose a supported Genshin server.");
    }

    public static String serverName(String server) {
        serverOffset(server);
        if ("america".equals(server)) return "America";
        if ("europe".equals(server)) return "Europe";
        if ("tw".equals(server)) return "TW, HK, MO";
        return "Asia";
    }

    /** The game day starts at 04:00 on the server's fixed offset, without DST. */
    public static LocalDate gameDate(long now, String server) {
        return Instant.ofEpochMilli(now).atOffset(serverOffset(server)).minusHours(4).toLocalDate();
    }

    public static int serverDay(long now, String server) {
        return gameDate(now, server).getDayOfWeek().getValue();
    }

    public static long gameEpochDay(long now, String server) {
        return gameDate(now, server).toEpochDay();
    }

    public static long resetForDay(long epochDay, String server) {
        return LocalDate.ofEpochDay(epochDay).atTime(4, 0).atOffset(serverOffset(server))
                .toInstant().toEpochMilli();
    }

    public static long currentResetAt(long now, String server) {
        return resetForDay(gameEpochDay(now, server), server);
    }

    public static long nextResetAt(long now, String server) {
        return resetForDay(gameEpochDay(now, server) + 1, server);
    }

    /** ISO weekdays, Monday=1 through Sunday=7. Nothing implicitly adds Sunday. */
    public static int dayMask(int... days) {
        int result = 0;
        if (days == null) throw new IllegalArgumentException("Select material farming days.");
        for (int day : days) {
            if (day < 1 || day > 7) throw new IllegalArgumentException("Farming days must be between Monday and Sunday.");
            result |= 1 << (day - 1);
        }
        return result;
    }

    public static boolean availableToday(int mask, long now, String server) {
        checkMask(mask);
        return (mask & (1 << (serverDay(now, server) - 1))) != 0;
    }

    /** First eligible reset strictly after now; zero means no selected days. */
    public static long nextFarmAt(long now, String server, int mask) {
        checkMask(mask);
        LocalDate first = gameDate(now, server);
        if (mask == 0) return 0;
        for (int offset = 0; offset <= 7; offset++) {
            LocalDate day = first.plusDays(offset);
            if ((mask & (1 << (day.getDayOfWeek().getValue() - 1))) == 0) continue;
            long candidate = resetForDay(day.toEpochDay(), server);
            if (candidate > now) return candidate;
        }
        throw new IllegalStateException("No eligible farming day was found.");
    }

    /** A delayed alarm must still belong to today's game day, never yesterday's. */
    public static boolean farmDue(long scheduledAt, long now, String server, int mask, long lastNotifiedDay) {
        return scheduledAt > 0 && scheduledAt <= now && scheduledAt == currentResetAt(now, server)
                && gameEpochDay(now, server) > lastNotifiedDay && availableToday(mask, now, server);
    }

    public static int estimatedResin(int current, long recordedAt, long now) {
        checkCurrent(current);
        if (recordedAt <= 0) return 0;
        // A clock correction must never subtract resin or underflow the estimate.
        if (now <= recordedAt) return current;
        long regenerated = (now - recordedAt) / RESIN_INTERVAL_MS;
        return current + (int) Math.min((long) RESIN_CAPACITY - current, regenerated);
    }

    public static long thresholdAt(int current, int threshold, long recordedAt) {
        checkCurrent(current);
        if (threshold < 1 || threshold > RESIN_CAPACITY)
            throw new IllegalArgumentException("Choose a resin reminder between 1 and 200.");
        if (recordedAt <= 0) return 0;
        long wait = Math.max(0, threshold - current) * RESIN_INTERVAL_MS;
        return recordedAt > Long.MAX_VALUE - wait ? Long.MAX_VALUE : recordedAt + wait;
    }

    public static long fullAt(int current, long recordedAt) {
        return thresholdAt(current, RESIN_CAPACITY, recordedAt);
    }

    /** The persisted reading ID prevents every subsequent refresh from re-alerting. */
    public static boolean resinDue(boolean enabled, int current, int threshold, long recordedAt,
                                   long readingId, long notifiedReadingId, long now) {
        return enabled && recordedAt > 0 && readingId > 0 && readingId != notifiedReadingId
                && now >= thresholdAt(current, threshold, recordedAt);
    }

    private static void checkCurrent(int current) {
        if (current < 0 || current > RESIN_CAPACITY)
            throw new IllegalArgumentException("Enter an Original Resin reading from 0 to 200.");
    }

    private static void checkMask(int mask) {
        if (mask < 0 || mask > 127) throw new IllegalArgumentException("Invalid farming days.");
    }
}
