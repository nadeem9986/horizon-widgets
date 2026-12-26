package com.nothing.taskmanager;

import android.app.ActivityManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.view.Display;
import android.widget.RemoteViews;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class NothingWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH = "com.nothing.taskmanager.ACTION_REFRESH";

    public static class CpuInfo {
        public int totalCores = 8;
        public int activeCores = 0;
        public int avgLoadPct = 0;
        public int[] corePct = new int[8];
    }

    public static CpuInfo readCpuInfo() {
        CpuInfo info = new CpuInfo();
        int total = Runtime.getRuntime().availableProcessors();
        if (total < 1) total = 8;
        info.totalCores = total;
        info.corePct = new int[total];

        int sumPct = 0;
        int active = 0;
        for (int i = 0; i < total; i++) {
            boolean online = true;
            File fOnline = new File("/sys/devices/system/cpu/cpu" + i + "/online");
            if (fOnline.exists()) {
                online = "1".equals(readLine(fOnline));
            }
            int pct = 0;
            if (online) {
                active++;
                long min = readLong(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_min_freq"), 0);
                long cur = readLong(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"), 0);
                long max = readLong(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq"), 0);
                if (max > min && cur >= min) {
                    pct = (int) Math.min(100, Math.max(5, Math.round(((cur - min) * 100.0) / (max - min))));
                } else {
                    pct = 25;
                }
            }
            info.corePct[i] = pct;
            sumPct += pct;
        }
        info.activeCores = active;
        info.avgLoadPct = total > 0 ? (sumPct / total) : 0;
        return info;
    }

    private static Bitmap drawCoreGridBitmap(CpuInfo cpu, float mult) {
        int n = Math.max(1, cpu.corePct.length);
        int sq = 24;
        int gap = 10;
        int w = n * sq + (n - 1) * gap;
        int h = sq;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(1.5f);
        pStroke.setColor(Color.parseColor("#4DFFFFFF"));

        for (int i = 0; i < n; i++) {
            int pct = Math.max(0, Math.min(100, Math.round(cpu.corePct[i] * mult)));
            int color;
            if (pct <= 0) {
                color = Color.parseColor("#FF16181D"); // offline / zero
            } else {
                // Smoothly interpolate from light mint (#D8F3DC) -> medium (#40916C) -> darkest (#0B2B1E)
                float f = pct / 100f;
                int r, g, b;
                if (f < 0.5f) {
                    float t = f * 2f;
                    r = Math.round(216 + (64 - 216) * t);
                    g = Math.round(243 + (145 - 243) * t);
                    b = Math.round(220 + (108 - 220) * t);
                } else {
                    float t = (f - 0.5f) * 2f;
                    r = Math.round(64 + (11 - 64) * t);
                    g = Math.round(145 + (43 - 145) * t);
                    b = Math.round(108 + (30 - 108) * t);
                }
                color = Color.rgb(r, g, b);
            }
            float left = i * (sq + gap);
            RectF rect = new RectF(left + 1f, 1f, left + sq - 1f, sq - 1f);
            pFill.setColor(color);
            c.drawRoundRect(rect, 5f, 5f, pFill);
            c.drawRoundRect(rect, 5f, 5f, pStroke);
        }
        return bmp;
    }

    private static String readLine(File f) {
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String s = br.readLine();
            return s != null ? s.trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static long readLong(File f, long def) {
        String s = readLine(f);
        try {
            return s.isEmpty() ? def : Long.parseLong(s);
        } catch (Exception e) {
            return def;
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, false);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (ACTION_REFRESH.equals(action)) {
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            ComponentName thisWidget = new ComponentName(context, NothingWidgetProvider.class);
            int[] appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget);
            for (int id : appWidgetIds) {
                updateAppWidget(context, appWidgetManager, id, true);
            }
        } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            // The app was updated in place: redraw every placed widget immediately.
            refreshAll(context);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, android.os.Bundle newOptions) {
        // A resize changes the available space: re-render instead of waiting for the next tick.
        updateAppWidget(context, appWidgetManager, appWidgetId, false);
    }

    public static void refreshAll(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(
                new ComponentName(context, NothingWidgetProvider.class));
        for (int id : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, id, false);
        }
    }

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId, boolean animateBars) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_layout);

        // Dynamic Device Model & SoC
        String model = Build.MODEL != null ? Build.MODEL.toUpperCase(Locale.US) : "ANDROID";
        if (model.length() > 14) model = model.substring(0, 14);
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != null && !"unknown".equalsIgnoreCase(Build.SOC_MODEL)) {
            soc = Build.SOC_MODEL.toUpperCase(Locale.US);
        } else if (Build.HARDWARE != null) {
            soc = Build.HARDWARE.toUpperCase(Locale.US);
        }
        String sysTitle = soc.isEmpty() ? model : (model + " // " + soc);
        if (sysTitle.length() > 24) sysTitle = sysTitle.substring(0, 24);
        views.setTextViewText(R.id.tv_sys_title, sysTitle);

        // Dynamic Refresh Rate
        int hz = 60;
        try {
            DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                Display disp = dm.getDisplay(Display.DEFAULT_DISPLAY);
                if (disp != null) hz = Math.round(disp.getRefreshRate());
            }
        } catch (Exception ignored) {}
        views.setTextViewText(R.id.tv_header_status, hz + "Hz \u2022 LIVE");

        int ramPct = 50;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) {
            am.getMemoryInfo(mi);
            double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
            double usedGb = (mi.totalMem - mi.availMem) / (1024.0 * 1024.0 * 1024.0);
            ramPct = (int) ((usedGb / totalGb) * 100);
            views.setTextViewText(R.id.tv_ram_val, String.format(Locale.US, "%.1f / %.1f GB", usedGb, totalGb));
        }

        int storageUsedPct = 50;
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            long freeBytes = stat.getAvailableBytes();
            long totalBytes = stat.getTotalBytes();
            double freeGb = freeBytes / (1024.0 * 1024.0 * 1024.0);
            storageUsedPct = (int) (((totalBytes - freeBytes) * 100) / totalBytes);
            views.setTextViewText(R.id.tv_storage_val, String.format(Locale.US, "%.1f GB FREE", freeGb));
        } catch (Exception ignored) {}

        int batPct = 50;
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, ifilter);
        if (batteryStatus != null) {
            batPct = Math.max(0, batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1));
            int temp = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            double tempC = temp / 10.0;
            views.setTextViewText(R.id.tv_battery_val, String.format(Locale.US, "%d%%  \u2022  %.1f\u00B0C", batPct, tempC));
        }

        CpuInfo cpu = readCpuInfo();
        views.setTextViewText(R.id.tv_cpu_val, String.format(Locale.US, "%d/%d ACTIVE \u2022 %d%%", cpu.activeCores, cpu.totalCores, cpu.avgLoadPct));

        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss", Locale.US);
        views.setTextViewText(R.id.tv_footer, "[TAP TO REFRESH  \u2022  " + sdf.format(new Date()) + "]");

        Intent refreshIntent = new Intent(context, NothingWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH);
        PendingIntent piRefresh = PendingIntent.getBroadcast(
                context, 0, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, piRefresh);
        views.setOnClickPendingIntent(R.id.tv_footer, piRefresh);

        if (!animateBars) {
            views.setProgressBar(R.id.pb_ram, 100, ramPct, false);
            views.setProgressBar(R.id.pb_storage, 100, storageUsedPct, false);
            views.setProgressBar(R.id.pb_battery, 100, batPct, false);
            views.setImageViewBitmap(R.id.iv_cpu_grid, drawCoreGridBitmap(cpu, 1f));
            appWidgetManager.updateAppWidget(appWidgetId, views);
        } else {
            final int fRam = ramPct, fSto = storageUsedPct, fBat = batPct;
            final int frames = 10;
            Handler h = new Handler(Looper.getMainLooper());
            // Re-sample CPU after touch-boost settles (550ms) so cores show real load
            final CpuInfo[] settledCpu = new CpuInfo[]{cpu};
            h.postDelayed(() -> {
                settledCpu[0] = readCpuInfo();
                RemoteViews txtUpdate = new RemoteViews(context.getPackageName(), R.layout.widget_layout);
                txtUpdate.setTextViewText(R.id.tv_cpu_val, String.format(Locale.US, "%d/%d ACTIVE \u2022 %d%%",
                        settledCpu[0].activeCores, settledCpu[0].totalCores, settledCpu[0].avgLoadPct));
                txtUpdate.setImageViewBitmap(R.id.iv_cpu_grid, drawCoreGridBitmap(settledCpu[0], 1f));
                appWidgetManager.partiallyUpdateAppWidget(appWidgetId, txtUpdate);
            }, 550L);
            for (int s = 0; s <= frames; s++) {
                final float t = (float) s / frames;
                final float mult = 1f - (1f - t) * (1f - t) * (1f - t);
                h.postDelayed(() -> {
                    RemoteViews stepViews = new RemoteViews(context.getPackageName(), R.layout.widget_layout);
                    stepViews.setProgressBar(R.id.pb_ram, 100, Math.round(fRam * mult), false);
                    stepViews.setProgressBar(R.id.pb_storage, 100, Math.round(fSto * mult), false);
                    stepViews.setProgressBar(R.id.pb_battery, 100, Math.round(fBat * mult), false);
                    stepViews.setImageViewBitmap(R.id.iv_cpu_grid, drawCoreGridBitmap(settledCpu[0], mult));
                    if (t == 0f) {
                        appWidgetManager.updateAppWidget(appWidgetId, views);
                    } else {
                        appWidgetManager.partiallyUpdateAppWidget(appWidgetId, stepViews);
                    }
                }, s * 35L);
            }
        }
    }
}
