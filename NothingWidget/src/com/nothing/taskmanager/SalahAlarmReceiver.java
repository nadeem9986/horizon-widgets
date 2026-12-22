package com.nothing.taskmanager;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;

public class SalahAlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_PRAYER_ALARM = "com.nothing.taskmanager.ACTION_PRAYER_ALARM";
    public static final String ACTION_MARK_PRAYED_NOTIF = "com.nothing.taskmanager.ACTION_MARK_PRAYED_NOTIF";
    public static final String EXTRA_PRAYER_IDX = "prayer_idx";
    public static final String EXTRA_PRAYER_TIME = "prayer_time";
    private static final String CHANNEL_ID = "salah_prayer_alerts";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            scheduleNextAlarms(context);
            SalahWidgetProvider.refreshAll(context, false);
            return;
        }
        if (ACTION_MARK_PRAYED_NOTIF.equals(action)) {
            int idx = intent.getIntExtra(EXTRA_PRAYER_IDX, -1);
            if (idx >= 0 && idx < 5) {
                if (!PrayerStore.isPrayed(context, PrayerStore.todayKey(), idx)) {
                    PrayerStore.togglePrayer(context, PrayerStore.todayKey(), idx);
                }
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(500 + idx);
                SalahWidgetProvider.refreshAll(context, false);
            }
            return;
        }
        if (ACTION_PRAYER_ALARM.equals(action)) {
            int idx = intent.getIntExtra(EXTRA_PRAYER_IDX, 0);
            String timeStr = intent.getStringExtra(EXTRA_PRAYER_TIME);
            if (timeStr == null) timeStr = "";
            showPrayerNotification(context, idx, timeStr);
            SalahWidgetProvider.refreshAll(context, false);
            scheduleNextAlarms(context);
        }
    }

    public static void showPrayerNotification(Context context, int idx, String timeStr) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Prayer Time Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            ch.setDescription("Alerts when Fajr, Zohr, Asr, Maghrib, and Isha times begin");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }

        String[] names = new String[]{"Fajr", "Zohr", "Asr", "Maghrib", "Isha"};
        String pName = (idx >= 0 && idx < 5) ? names[idx] : "Prayer";

        Intent openIntent = new Intent(context, SalahDetailActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piOpen = PendingIntent.getActivity(
                context, 600 + idx, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent markIntent = new Intent(context, SalahAlarmReceiver.class);
        markIntent.setAction(ACTION_MARK_PRAYED_NOTIF);
        markIntent.setData(Uri.parse("salah://notif_mark/" + idx));
        markIntent.putExtra(EXTRA_PRAYER_IDX, idx);
        PendingIntent piMark = PendingIntent.getBroadcast(
                context, 700 + idx, markIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = (Build.VERSION.SDK_INT >= 26)
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);

        b.setSmallIcon(R.drawable.ic_check_modern)
                .setContentTitle(pName + " Time" + (timeStr.isEmpty() ? "" : " (" + timeStr + ")"))
                .setContentText("You can now tick " + pName + " as prayed on your widget.")
                .setAutoCancel(true)
                .setContentIntent(piOpen)
                .addAction(new Notification.Action.Builder(
                        null, "Mark Prayed", piMark).build());

        nm.notify(500 + idx, b.build());
    }

    public static void scheduleNextAlarms(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        double[] coords = SalahWidgetProvider.resolveCoords(context);
        AstroEngine.Result r = AstroEngine.compute(coords[0], coords[1], 18.0, 18.0, PrayerStore.getAsrFactor(context));
        double[] times = new double[]{r.fajrHr, r.zoharHr, r.asarHr, r.maghribHr, r.ishaHr};

        long nowMs = System.currentTimeMillis();
        Calendar base = Calendar.getInstance();
        base.set(Calendar.SECOND, 0);
        base.set(Calendar.MILLISECOND, 0);

        for (int i = 0; i < 5; i++) {
            double h = times[i];
            int hr = (int) h;
            int mn = (int) Math.round((h - hr) * 60.0);
            if (mn == 60) {
                hr = (hr + 1) % 24;
                mn = 0;
            }
            Calendar target = (Calendar) base.clone();
            target.set(Calendar.HOUR_OF_DAY, hr);
            target.set(Calendar.MINUTE, mn);
            if (target.getTimeInMillis() <= nowMs + 5000) {
                target.add(Calendar.DAY_OF_YEAR, 1);
            }

            String[] parts = AstroEngine.formatTimeParts(h);
            Intent alarmIntent = new Intent(context, SalahAlarmReceiver.class);
            alarmIntent.setAction(ACTION_PRAYER_ALARM);
            alarmIntent.setData(Uri.parse("salah://alarm/" + i));
            alarmIntent.putExtra(EXTRA_PRAYER_IDX, i);
            alarmIntent.putExtra(EXTRA_PRAYER_TIME, parts[0] + " " + parts[1]);

            PendingIntent pi = PendingIntent.getBroadcast(
                    context,
                    800 + i,
                    alarmIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            try {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.getTimeInMillis(), pi);
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.getTimeInMillis(), pi);
                }
            } catch (SecurityException se) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.getTimeInMillis(), pi);
            }
        }
    }
}
