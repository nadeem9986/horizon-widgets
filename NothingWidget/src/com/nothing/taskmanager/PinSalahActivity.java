package com.nothing.taskmanager;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;

public class PinSalahActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppWidgetManager appWidgetManager = getSystemService(AppWidgetManager.class);
        ComponentName myProvider = new ComponentName(this, SalahWidgetProvider.class);
        if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported()) {
            appWidgetManager.requestPinAppWidget(myProvider, null, null);
        }
        finish();
    }
}
