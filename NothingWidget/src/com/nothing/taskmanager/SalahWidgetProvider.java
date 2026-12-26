package com.nothing.taskmanager;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.widget.RemoteViews;
import android.widget.Toast;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class SalahWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_SALAH_REFRESH = "com.nothing.taskmanager.ACTION_SALAH_REFRESH";
    public static final String ACTION_TOGGLE_PRAYER = "com.nothing.taskmanager.ACTION_TOGGLE_PRAYER";
    public static final String ACTION_CLEAR_PAST = "com.nothing.taskmanager.ACTION_CLEAR_PAST";
    public static final String EXTRA_PRAYER_IDX = "prayer_idx";
    private static final String PREFS = "salah_sky_prefs";
    private static final double DEFAULT_LAT = 12.905553;
    private static final double DEFAULT_LON = 77.620353;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId, false);
        }
        SalahAlarmReceiver.scheduleNextAlarms(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (ACTION_TOGGLE_PRAYER.equals(action)) {
            int idx = intent.getIntExtra(EXTRA_PRAYER_IDX, -1);
            if (idx < 0 && intent.getData() != null) {
                try {
                    idx = Integer.parseInt(intent.getData().getLastPathSegment());
                } catch (Exception ignored) {
                }
            }
            if (idx >= 0 && idx < 5) {
                double[] coords = resolveCoords(context);
                AstroEngine.Result r = AstroEngine.compute(coords[0], coords[1], 18.0, 18.0, PrayerStore.getAsrFactor(context));
                double[] times = new double[]{r.fajrHr, r.zoharHr, r.asarHr, r.maghribHr, r.ishaHr};
                String[] names = new String[]{"Fajr", "Zohr", "Asr", "Maghrib", "Isha"};

                if (r.nowHr < times[idx]) {
                    String[] parts = AstroEngine.formatTimeParts(times[idx]);
                    Toast.makeText(context, names[idx] + " starts at " + parts[0] + " " + parts[1], Toast.LENGTH_SHORT).show();
                } else {
                    PrayerStore.togglePrayer(context, PrayerStore.todayKey(), idx);
                    refreshAll(context, false);
                }
            }
        } else if (ACTION_CLEAR_PAST.equals(action)) {
            SharedPreferences.Editor ed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            for (int d = 1; d <= 30; d++) {
                ed.remove("day_" + PrayerStore.dateKeyOffset(d));
            }
            ed.apply();
            refreshAll(context, false);
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            // The app was updated in place: redraw now and re-arm the prayer alarms.
            refreshAll(context, false);
            SalahAlarmReceiver.scheduleNextAlarms(context);
        } else if (ACTION_SALAH_REFRESH.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_DATE_CHANGED.equals(action)) {
            boolean userTap = ACTION_SALAH_REFRESH.equals(action);
            refreshAll(context, userTap);
            SalahAlarmReceiver.scheduleNextAlarms(context);
            if (userTap) {
                Toast.makeText(context, "Salah & Sky synced", Toast.LENGTH_SHORT).show();
            }
        }
    }

    public static void refreshAll(Context context, boolean userTap) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, SalahWidgetProvider.class));
        for (int id : ids) {
            updateWidget(context, mgr, id, userTap);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, android.os.Bundle newOptions) {
        // A resize changes the available space: re-render instead of waiting for the next tick.
        updateWidget(context, appWidgetManager, appWidgetId, false);
    }

    public static double[] resolveCoords(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        double lat = Double.longBitsToDouble(prefs.getLong("lat", Double.doubleToLongBits(DEFAULT_LAT)));
        double lon = Double.longBitsToDouble(prefs.getLong("lon", Double.doubleToLongBits(DEFAULT_LON)));

        boolean hasCoarse = context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasFine = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (hasCoarse || hasFine) {
            try {
                LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    Location best = null;
                    for (String p : lm.getProviders(true)) {
                        Location l = lm.getLastKnownLocation(p);
                        if (l != null && (best == null || l.getTime() > best.getTime())) {
                            best = l;
                        }
                    }
                    if (best != null) {
                        lat = best.getLatitude();
                        lon = best.getLongitude();
                        prefs.edit()
                                .putLong("lat", Double.doubleToLongBits(lat))
                                .putLong("lon", Double.doubleToLongBits(lon))
                                .apply();
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new double[]{lat, lon};
    }

    public static String resolveCityName(Context context, double lat, double lon) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cachedKey = String.format(Locale.US, "%.2f,%.2f", lat, lon);
        if (cachedKey.equals(prefs.getString("city_coords", ""))) {
            String cachedCity = prefs.getString("city_name", "");
            if (!cachedCity.isEmpty()) return cachedCity;
        }
        try {
            Geocoder gc = new Geocoder(context, Locale.getDefault());
            List<Address> list = gc.getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty()) {
                Address a = list.get(0);
                String city = a.getLocality();
                if (city == null || city.isEmpty()) city = a.getSubAdminArea();
                if (city == null || city.isEmpty()) city = a.getAdminArea();
                if (city != null && !city.isEmpty()) {
                    String upper = city.toUpperCase(Locale.US);
                    prefs.edit().putString("city_coords", cachedKey).putString("city_name", upper).apply();
                    return upper;
                }
            }
        } catch (Exception ignored) {
        }
        return String.format(Locale.US, "%.2f\u00B0N %.2f\u00B0E", lat, lon);
    }

    public static void updateWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId, boolean userTap) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.salah_widget_layout);

        double[] coords = resolveCoords(context);
        int asrFactor = PrayerStore.getAsrFactor(context);
        AstroEngine.Result r = AstroEngine.compute(coords[0], coords[1], 18.0, 18.0, asrFactor);

        views.setTextViewText(R.id.tv_region, resolveCityName(context, coords[0], coords[1]));

        int todayCount = PrayerStore.getTodayCount(context);
        int streak = PrayerStore.getStreak(context);
        String statsLabel = todayCount + "/5 PRAYED" + (streak > 0 ? " \u2022 " + streak + "d" : "");
        views.setTextViewText(R.id.tv_stats_pill, statsLabel);

        String[] names = new String[]{"FAJR", "ZOHR", "ASR", "MAGHRIB", "ISHA"};
        int hrs = r.minsToNext / 60;
        int mins = r.minsToNext % 60;
        String countdown = hrs > 0 ? String.format("%dh %dm", hrs, mins) : String.format("%dm", mins);
        views.setTextViewText(R.id.tv_next_status, "NEXT: " + names[r.nextPrayerIdx] + " \u2022 " + countdown);

        int[] boxIds = {R.id.box_fajr, R.id.box_zohar, R.id.box_asar, R.id.box_maghrib, R.id.box_isha};
        int[] lblIds = {R.id.lbl_fajr, R.id.lbl_zohar, R.id.lbl_asar, R.id.lbl_maghrib, R.id.lbl_isha};
        int[] valIds = {R.id.tv_fajr, R.id.tv_zohar, R.id.tv_asar, R.id.tv_maghrib, R.id.tv_isha};
        int[] ampmIds = {R.id.tv_fajr_ampm, R.id.tv_zohar_ampm, R.id.tv_asar_ampm, R.id.tv_maghrib_ampm, R.id.tv_isha_ampm};
        int[] chkIds = {R.id.iv_chk_fajr, R.id.iv_chk_zohar, R.id.iv_chk_asar, R.id.iv_chk_maghrib, R.id.iv_chk_isha};
        double[] times = {r.fajrHr, r.zoharHr, r.asarHr, r.maghribHr, r.ishaHr};
        String todayKey = PrayerStore.todayKey();

        for (int i = 0; i < 5; i++) {
            String[] parts = AstroEngine.formatTimeParts(times[i]);
            boolean unlocked = (r.nowHr >= times[i]);
            boolean prayed = unlocked && PrayerStore.isPrayed(context, todayKey, i);
            boolean active = (i == r.nextPrayerIdx);

            views.setTextViewText(valIds[i], parts[0]);
            views.setTextViewText(ampmIds[i], parts[1]);
            int bgRes = prayed ? R.drawable.bg_prayer_prayed : (active ? R.drawable.bg_prayer_active : R.drawable.bg_prayer_idle);
            views.setInt(boxIds[i], "setBackgroundResource", bgRes);
            int iconRes = prayed ? R.drawable.ic_check_modern : (unlocked ? R.drawable.ic_uncheck_modern : R.drawable.ic_lock_modern);
            views.setImageViewResource(chkIds[i], iconRes);
            views.setTextColor(lblIds[i], prayed ? Color.parseColor("#FF4ADE80")
                    : (active ? context.getColor(R.color.m3_primary) : Color.parseColor("#FF8E9199")));

            Intent toggleIntent = new Intent(context, SalahWidgetProvider.class);
            toggleIntent.setAction(ACTION_TOGGLE_PRAYER);
            toggleIntent.setData(Uri.parse("salah://toggle/" + i));
            toggleIntent.putExtra(EXTRA_PRAYER_IDX, i);
            PendingIntent piToggle = PendingIntent.getBroadcast(
                    context,
                    200 + i,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(boxIds[i], piToggle);
        }

        views.setImageViewBitmap(R.id.iv_sun_arc, AstroEngine.drawSunArcBitmap(context, r));
        String sr = AstroEngine.format24Short(r.sunriseHr);
        String ss = AstroEngine.format24Short(r.maghribHr);
        views.setTextViewText(R.id.tv_sun_info, "SUN " + sr + " - " + ss);

        views.setImageViewBitmap(R.id.iv_moon_disk, AstroEngine.drawMoonDiskBitmap(context, r));
        views.setTextViewText(R.id.tv_moon_phase, r.moonPhaseName);
        views.setTextViewText(R.id.tv_moon_illum,
                String.format("%.0f%% LIT \u2022 D%.1f", r.moonIllumPct, r.moonAgeDays));

        Calendar now = Calendar.getInstance();
        String syncTime = String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE));
        views.setTextViewText(R.id.tv_tap_hint, (userTap ? "SYNCED " : "SKY & TABLE \u203A ") + syncTime);

        Intent refreshIntent = new Intent(context, SalahWidgetProvider.class);
        refreshIntent.setAction(ACTION_SALAH_REFRESH);
        PendingIntent piRefresh = PendingIntent.getBroadcast(
                context,
                101,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.tv_next_status, piRefresh);
        views.setOnClickPendingIntent(R.id.tv_region, piRefresh);

        Intent detailIntent = new Intent(context, SalahDetailActivity.class);
        detailIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piDetail = PendingIntent.getActivity(
                context,
                301,
                detailIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.box_sky_card, piDetail);
        views.setOnClickPendingIntent(R.id.tv_stats_pill, piDetail);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
