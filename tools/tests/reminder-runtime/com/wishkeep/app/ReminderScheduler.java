package com.wishkeep.app;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

/** Captures the controller's requests. No AlarmManager or notifications are exercised. */
public final class ReminderScheduler {
    static final String FARM_ACTION = "com.wishkeep.app.REMIND_FARM";
    static final String RESIN_ACTION = "com.wishkeep.app.REMIND_RESIN";
    static final String FARM_CHANNEL = "farming_reminders";
    static final String RESIN_CHANNEL = "resin_reminders";
    static final List<long[]> schedules = new ArrayList<>();
    static int resinPosts, farmPosts;
    static List<String> farmNames = new ArrayList<>();
    static Runnable beforeResinPost, beforeFarmPost;

    static void reset() {
        schedules.clear(); resinPosts = 0; farmPosts = 0; farmNames.clear();
        beforeResinPost = null; beforeFarmPost = null;
        CompanionWidgetProvider.refreshes = 0;
    }
    static void createChannels(Context context) { }
    static boolean notificationPermission(Context context) { return true; }
    static boolean canNotify(Context context, String channel) { return true; }
    static void clearFarmNotice(Context context) { }
    static void clearResinNotice(Context context) { }
    static void schedule(Context context, long farmAt, long farmGeneration, long resinAt, long resinReading) {
        schedules.add(new long[]{farmAt, farmGeneration, resinAt, resinReading});
    }
    static boolean notifyResin(Context context, int estimated, int threshold, int capacity, boolean fromAccount) {
        if (beforeResinPost != null) beforeResinPost.run();
        resinPosts++;
        return true;
    }
    static boolean notifyFarm(Context context, String server, List<String> names) {
        if (beforeFarmPost != null) beforeFarmPost.run();
        farmPosts++; farmNames = new ArrayList<>(names);
        return true;
    }
}
