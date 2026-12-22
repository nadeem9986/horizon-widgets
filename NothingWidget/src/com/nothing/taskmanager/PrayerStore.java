package com.nothing.taskmanager;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class PrayerStore {

    private static final String PREFS = "salah_sky_prefs";
    private static final String KEY_PREFIX = "day_";
    private static final String KEY_ASR_FACTOR = "asr_factor";

    public static String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
    }

    public static String dateKeyOffset(int daysAgo) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    public static String shortLabelOffset(int daysAgo) {
        if (daysAgo == 0) return "Today";
        if (daysAgo == 1) return "Yest";
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("EEE d", Locale.US).format(c.getTime());
    }

    public static int getDayMask(Context ctx, String dateKey) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_PREFIX + dateKey, 0);
    }

    public static boolean isPrayed(Context ctx, String dateKey, int idx) {
        return (getDayMask(ctx, dateKey) & (1 << idx)) != 0;
    }

    public static boolean togglePrayer(Context ctx, String dateKey, int idx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int mask = sp.getInt(KEY_PREFIX + dateKey, 0);
        int bit = 1 << idx;
        mask = mask ^ bit;
        sp.edit().putInt(KEY_PREFIX + dateKey, mask).apply();
        return (mask & bit) != 0;
    }

    public static int countMask(int mask) {
        int c = 0;
        for (int i = 0; i < 5; i++) {
            if ((mask & (1 << i)) != 0) c++;
        }
        return c;
    }

    public static int getTodayCount(Context ctx) {
        return countMask(getDayMask(ctx, todayKey()));
    }

    public static int getStreak(Context ctx) {
        int streak = 0;
        // Include today if all 5 prayed, then count backwards from yesterday
        if (countMask(getDayMask(ctx, dateKeyOffset(0))) == 5) {
            streak++;
        }
        for (int d = 1; d < 365; d++) {
            if (countMask(getDayMask(ctx, dateKeyOffset(d))) == 5) {
                streak++;
            } else {
                break;
            }
        }
        return streak;
    }

    public static int getCompletionPct(Context ctx, int days) {
        int total = 0;
        for (int d = 0; d < days; d++) {
            total += countMask(getDayMask(ctx, dateKeyOffset(d)));
        }
        return Math.round((total * 100f) / (days * 5f));
    }

    public static int getAsrFactor(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ASR_FACTOR, 1);
    }

    public static void setAsrFactor(Context ctx, int factor) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_ASR_FACTOR, factor).apply();
    }
}
