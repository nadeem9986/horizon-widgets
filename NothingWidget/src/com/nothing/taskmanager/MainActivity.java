package com.nothing.taskmanager;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestNeededPermissions();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(24), dp(48), dp(24), dp(36));

        TextView title = new TextView(this);
        title.setText("Horizon");
        title.setTextSize(26f);
        title.setTextColor(Color.parseColor("#FFF5F5F7"));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Universal System Telemetry & Salah Sky Widgets");
        sub.setTextSize(13f);
        sub.setTextColor(Color.parseColor("#FF8E9199"));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(4);
        slp.bottomMargin = dp(28);
        root.addView(sub, slp);

        Button btnSys = makeBtn("Pin Horizon System Widget", Color.parseColor("#FF14161B"), Color.parseColor("#FFF5F5F7"));
        btnSys.setOnClickListener(v -> pinWidget(NothingWidgetProvider.class));
        root.addView(btnSys, btnParams());

        Button btnSalah = makeBtn("Pin Salah & Sky Widget", Color.parseColor("#FFA8C7FA"), Color.parseColor("#FF001B3D"));
        btnSalah.setOnClickListener(v -> pinWidget(SalahWidgetProvider.class));
        root.addView(btnSalah, btnParams());

        Button btnPerms = makeBtn("Grant Location & Alert Permissions", Color.parseColor("#FF0E1A14"), Color.parseColor("#FF4ADE80"));
        btnPerms.setOnClickListener(v -> requestNeededPermissions());
        root.addView(btnPerms, btnParams());

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshWidgets();
    }

    private void refreshWidgets() {
        // Opening the app must always bring any placed widget up to date. This runs off the
        // main thread because the prayer widget resolves a city name through Geocoder, which
        // can block on a slow network and must not stall the first frame of the app.
        final android.content.Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                NothingWidgetProvider.refreshAll(app);
                SalahWidgetProvider.refreshAll(app, false);
                SalahAlarmReceiver.scheduleNextAlarms(app);
            }
        }, "horizon-widget-refresh").start();
    }

    private void requestNeededPermissions() {
        List<String> req = new ArrayList<>();
        if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            req.add(android.Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            req.add(android.Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!req.isEmpty()) {
            requestPermissions(req.toArray(new String[0]), REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        SalahWidgetProvider.refreshAll(this, true);
        SalahAlarmReceiver.scheduleNextAlarms(this);
    }

    private void pinWidget(Class<?> cls) {
        AppWidgetManager mgr = getSystemService(AppWidgetManager.class);
        ComponentName cn = new ComponentName(this, cls);
        if (mgr != null && mgr.isRequestPinAppWidgetSupported()) {
            mgr.requestPinAppWidget(cn, null, null);
        } else {
            Toast.makeText(this, "Add widget from your home screen launcher", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout.LayoutParams btnParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    private Button makeBtn(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14f);
        b.setTextColor(fg);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(22));
        gd.setStroke(dp(1), Color.parseColor("#26FFFFFF"));
        b.setBackground(gd);
        b.setPadding(dp(18), dp(14), dp(18), dp(14));
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
