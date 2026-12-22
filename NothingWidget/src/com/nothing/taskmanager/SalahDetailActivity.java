package com.nothing.taskmanager;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AnticipateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class SalahDetailActivity extends Activity {

    private AstroEngine.Result astro;
    private double[] coords;
    private TextView tvSummary;
    private LinearLayout tableContainer;
    private SkyAnimView skyView;
    private Button btnAsr;
    private ScrollView scroll;
    private LinearLayout card;
    private boolean closing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        } else {
            overridePendingTransition(0, 0);
        }

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().setDimAmount(0f);

        coords = SalahWidgetProvider.resolveCoords(this);
        reloadData();

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#33000000"));
        scroll.setFillViewport(true);
        scroll.setAlpha(0f);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        int pad = dp(16);
        outer.setPadding(pad, dp(36), pad, dp(24));
        outer.setOnClickListener(v -> closeWithBounce());

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.BLACK); // Vanta Black AMOLED
        cardBg.setCornerRadius(dp(28));
        cardBg.setStroke(dp(1), Color.parseColor("#26FFFFFF"));
        card.setBackground(cardBg);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Sky & Prayer Tracker");
        title.setTextSize(18f);
        title.setTextColor(Color.parseColor("#FFF5F5F7"));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, tp);

        Button btnClose = makePillButton("Close", Color.parseColor("#141418"), Color.parseColor("#FFF5F5F7"));
        btnClose.setOnClickListener(v -> closeWithBounce());
        topBar.addView(btnClose);
        card.addView(topBar);

        // Smooth 144Hz Animated Sky View (Vanta Black)
        skyView = new SkyAnimView(this, astro);
        LinearLayout.LayoutParams skyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(190));
        skyLp.topMargin = dp(12);
        skyLp.bottomMargin = dp(10);
        card.addView(skyView, skyLp);
        skyView.setOnClickListener(v -> {
            reloadData();
            skyView.setResultAndAnimate(astro);
            refreshTable();
            SalahWidgetProvider.refreshAll(this, true);
        });

        // Summary Stats Row
        tvSummary = new TextView(this);
        tvSummary.setTextSize(12f);
        tvSummary.setTextColor(getColor(R.color.m3_on_primary_container));
        GradientDrawable sumBg = new GradientDrawable();
        sumBg.setColor(Color.parseColor("#0D1522"));
        sumBg.setCornerRadius(dp(14));
        sumBg.setStroke(dp(1), Color.parseColor("#33A8C7FA"));
        tvSummary.setBackground(sumBg);
        tvSummary.setPadding(dp(12), dp(10), dp(12), dp(10));
        tvSummary.setGravity(Gravity.CENTER);
        card.addView(tvSummary);

        // Section Header: 7-Day Table
        TextView tblTitle = new TextView(this);
        tblTitle.setText("7-Day Prayer Log (Today only)");
        tblTitle.setTextSize(13f);
        tblTitle.setTextColor(Color.parseColor("#FFF5F5F7"));
        tblTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams ttLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ttLp.topMargin = dp(14);
        ttLp.bottomMargin = dp(8);
        card.addView(tblTitle, ttLp);

        tableContainer = new LinearLayout(this);
        tableContainer.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable tblBg = new GradientDrawable();
        tblBg.setColor(Color.parseColor("#FF08080A"));
        tblBg.setCornerRadius(dp(16));
        tblBg.setStroke(dp(1), Color.parseColor("#1AFFFFFF"));
        tableContainer.setBackground(tblBg);
        tableContainer.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.addView(tableContainer);

        // Bottom Controls
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(14);

        btnAsr = makePillButton(asrLabel(), Color.parseColor("#121216"), getColor(R.color.m3_primary));
        btnAsr.setOnClickListener(v -> {
            int next = PrayerStore.getAsrFactor(this) == 1 ? 2 : 1;
            PrayerStore.setAsrFactor(this, next);
            btnAsr.setText(asrLabel());
            reloadData();
            skyView.setResultAndAnimate(astro);
            SalahWidgetProvider.refreshAll(this, true);
        });
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.rightMargin = dp(8);
        bottomRow.addView(btnAsr, b1Lp);

        Button btnSync = makePillButton("Sync Sky", getColor(R.color.m3_primary), getColor(R.color.m3_on_primary));
        btnSync.setOnClickListener(v -> {
            coords = SalahWidgetProvider.resolveCoords(this);
            reloadData();
            skyView.setResultAndAnimate(astro);
            refreshTable();
            SalahWidgetProvider.refreshAll(this, true);
        });
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bottomRow.addView(btnSync, b2Lp);

        card.addView(bottomRow, brLp);
        outer.addView(card, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        scroll.addView(outer);
        setContentView(scroll);

        refreshTable();
        skyView.startAnimation();

        // Wait for layout pass so pivotX/pivotY are centered before spring expand
        card.setAlpha(0f);
        card.post(() -> {
            card.setPivotX(card.getWidth() / 2f);
            card.setPivotY(card.getHeight() * 0.45f);
            card.setScaleX(0.55f);
            card.setScaleY(0.55f);
            card.setTranslationY(dp(-20));
            card.setAlpha(1f);
            scroll.animate().alpha(1f).setDuration(200).start();
            card.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(380)
                    .setInterpolator(new OvershootInterpolator(1.25f))
                    .start();
        });
    }

    @Override
    public void onBackPressed() {
        closeWithBounce();
    }

    private void closeWithBounce() {
        if (closing) return;
        closing = true;
        card.setPivotX(card.getWidth() / 2f);
        card.setPivotY(card.getHeight() * 0.45f);
        scroll.animate().alpha(0f).setDuration(200).start();
        card.animate()
                .scaleX(0.42f)
                .scaleY(0.42f)
                .translationY(dp(-24))
                .setDuration(280)
                .setInterpolator(new AnticipateInterpolator(1.4f))
                .withEndAction(() -> {
                    card.setVisibility(View.INVISIBLE);
                    super.finish();
                    if (Build.VERSION.SDK_INT < 34) {
                        overridePendingTransition(0, 0);
                    }
                })
                .start();
    }

    private void reloadData() {
        astro = AstroEngine.compute(coords[0], coords[1], 18.0, 18.0, PrayerStore.getAsrFactor(this));
    }

    private String asrLabel() {
        return PrayerStore.getAsrFactor(this) == 1 ? "Asr: Shafi (1x)" : "Asr: Hanafi (2x)";
    }

    private void refreshTable() {
        int todayCount = PrayerStore.getTodayCount(this);
        int streak = PrayerStore.getStreak(this);
        int pct7 = PrayerStore.getCompletionPct(this, 7);
        int pct30 = PrayerStore.getCompletionPct(this, 30);
        tvSummary.setText(String.format("Today: %d/5  \u2022  Streak: %dd  \u2022  7d: %d%%  \u2022  30d: %d%%",
                todayCount, streak, pct7, pct30));

        tableContainer.removeAllViews();

        String[] cols = new String[]{"Day", "Fajr", "Zohr", "Asr", "Magh", "Isha"};
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setPadding(dp(4), dp(2), dp(4), dp(8));
        for (int c = 0; c < cols.length; c++) {
            TextView tv = new TextView(this);
            tv.setText(cols[c]);
            tv.setTextSize(10f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setTextColor(Color.parseColor("#FF8E9199"));
            tv.setGravity(c == 0 ? Gravity.START : Gravity.CENTER);
            hdr.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, c == 0 ? 1.3f : 1f));
        }
        tableContainer.addView(hdr);

        for (int d = 0; d < 7; d++) {
            final String dateKey = PrayerStore.dateKeyOffset(d);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(5), dp(4), dp(5));

            TextView dayTv = new TextView(this);
            dayTv.setText(PrayerStore.shortLabelOffset(d));
            dayTv.setTextSize(11f);
            dayTv.setTextColor(d == 0 ? getColor(R.color.m3_primary) : Color.parseColor("#FFF5F5F7"));
            dayTv.setTypeface(null, d == 0 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            row.addView(dayTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));

            double[] times = new double[]{astro.fajrHr, astro.zoharHr, astro.asarHr, astro.maghribHr, astro.ishaHr};
            String[] pNames = new String[]{"Fajr", "Zohr", "Asr", "Maghrib", "Isha"};

            for (int p = 0; p < 5; p++) {
                final int pIdx = p;
                final boolean isPast = (d > 0);
                final boolean notYetTime = (d == 0 && astro.nowHr < times[p]);
                boolean prayed = !notYetTime && PrayerStore.isPrayed(this, dateKey, p);

                LinearLayout cellWrap = new LinearLayout(this);
                cellWrap.setGravity(Gravity.CENTER);
                cellWrap.setPadding(0, dp(4), 0, dp(4));

                GradientDrawable cellBg = new GradientDrawable();
                cellBg.setCornerRadius(dp(10));
                cellBg.setColor(prayed ? Color.parseColor("#FF071A10") : Color.TRANSPARENT);
                cellWrap.setBackground(cellBg);

                ImageView iv = new ImageView(this);
                iv.setImageResource(prayed ? R.drawable.ic_check_modern : (notYetTime ? R.drawable.ic_lock_modern : R.drawable.ic_uncheck_modern));
                if (isPast && !prayed) {
                    iv.setAlpha(0.45f);
                }
                int iconSz = dp(20);
                cellWrap.addView(iv, new LinearLayout.LayoutParams(iconSz, iconSz));

                cellWrap.setOnClickListener(v -> {
                    if (isPast) {
                        Toast.makeText(this, "Past days are locked", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (notYetTime) {
                        String[] parts = AstroEngine.formatTimeParts(times[pIdx]);
                        Toast.makeText(this, pNames[pIdx] + " starts at " + parts[0] + " " + parts[1], Toast.LENGTH_SHORT).show();
                        return;
                    }
                    PrayerStore.togglePrayer(this, dateKey, pIdx);
                    refreshTable();
                    SalahWidgetProvider.refreshAll(this, false);
                });

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                clp.setMargins(dp(2), 0, dp(2), 0);
                row.addView(cellWrap, clp);
            }
            tableContainer.addView(row);
        }
    }

    private Button makePillButton(String text, int bgColor, int txtColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12f);
        b.setTextColor(txtColor);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(20));
        b.setBackground(gd);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static class SkyAnimView extends View {
        private AstroEngine.Result res;
        private Bitmap sunTex;
        private Bitmap moonBmp;
        private float animT = 0f;
        private ValueAnimator animator;

        public SkyAnimView(Context ctx, AstroEngine.Result r) {
            super(ctx);
            this.res = r;
            this.sunTex = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.sun_surface);
            this.moonBmp = AstroEngine.drawMoonDiskBitmap(ctx, r);
        }

        public void setResultAndAnimate(AstroEngine.Result r) {
            this.res = r;
            this.moonBmp = AstroEngine.drawMoonDiskBitmap(getContext(), r);
            startAnimation();
        }

        public void startAnimation() {
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(950);
            animator.setInterpolator(new DecelerateInterpolator(2.0f));
            animator.addUpdateListener(a -> {
                animT = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float r = getResources().getDisplayMetrics().density * 18f;
            Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            pBg.setColor(Color.parseColor("#FF050507"));
            c.drawRoundRect(new RectF(0, 0, w, h), r, r, pBg);

            Paint pBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
            pBorder.setStyle(Paint.Style.STROKE);
            pBorder.setStrokeWidth(2f);
            pBorder.setColor(Color.parseColor("#1FFFFFFF"));
            c.drawRoundRect(new RectF(1, 1, w - 1, h - 1), r, r, pBorder);

            float padX = w * 0.10f;
            float horizonY = h * 0.74f;
            float arcW = w - 2f * padX;
            float peakH = h * 0.50f;

            Paint pHor = new Paint(Paint.ANTI_ALIAS_FLAG);
            pHor.setColor(Color.parseColor("#4DFFFFFF"));
            pHor.setStrokeWidth(3f);
            pHor.setPathEffect(new DashPathEffect(new float[]{10f, 10f}, 0));
            c.drawLine(padX * 0.5f, horizonY, w - padX * 0.5f, horizonY, pHor);

            Paint pArc = new Paint(Paint.ANTI_ALIAS_FLAG);
            pArc.setColor(Color.parseColor("#2EFFFFFF"));
            pArc.setStyle(Paint.Style.STROKE);
            pArc.setStrokeWidth(4f);
            Path bgPath = new Path();
            for (int i = 0; i <= 60; i++) {
                float t = i / 60f;
                float x = padX + t * arcW;
                float y = horizonY - (float) Math.sin(Math.PI * t) * peakH;
                if (i == 0) bgPath.moveTo(x, y);
                else bgPath.lineTo(x, y);
            }
            c.drawPath(bgPath, pArc);

            float targetDay = (float) Math.max(0.0, Math.min(1.0, res.dayProgress));
            float curP = targetDay * animT;
            if (res.dayProgress >= 0.0 && res.dayProgress <= 1.0) {
                Paint pFg = new Paint(Paint.ANTI_ALIAS_FLAG);
                pFg.setColor(Color.parseColor("#FFD54F"));
                pFg.setStyle(Paint.Style.STROKE);
                pFg.setStrokeWidth(5f);
                Path fgPath = new Path();
                for (int i = 0; i <= 60; i++) {
                    float t = (i / 60f) * curP;
                    float x = padX + t * arcW;
                    float y = horizonY - (float) Math.sin(Math.PI * t) * peakH;
                    if (i == 0) fgPath.moveTo(x, y);
                    else fgPath.lineTo(x, y);
                }
                c.drawPath(fgPath, pFg);

                float sx = padX + curP * arcW;
                float sy = horizonY - (float) Math.sin(Math.PI * curP) * peakH;
                if (sunTex != null) {
                    float sr = 32f * getResources().getDisplayMetrics().density / 2f;
                    c.drawBitmap(sunTex, null, new RectF(sx - sr, sy - sr, sx + sr, sy + sr), new Paint(Paint.FILTER_BITMAP_FLAG));
                }
            }

            float mx = w * 0.80f;
            float my = h * (0.30f + 0.06f * (1f - animT));
            if (moonBmp != null) {
                float mr = 24f * getResources().getDisplayMetrics().density;
                Paint pm = new Paint(Paint.FILTER_BITMAP_FLAG);
                pm.setAlpha((int) (255 * animT));
                c.drawBitmap(moonBmp, null, new RectF(mx - mr, my - mr, mx + mr, my + mr), pm);
            }

            Paint pLbl = new Paint(Paint.ANTI_ALIAS_FLAG);
            pLbl.setColor(Color.parseColor("#CCFFFFFF"));
            pLbl.setTextSize(11f * getResources().getDisplayMetrics().density);
            c.drawText("Sunrise " + AstroEngine.format24Short(res.sunriseHr), padX * 0.5f, horizonY + 18f * getResources().getDisplayMetrics().density, pLbl);
            String ss = "Sunset " + AstroEngine.format24Short(res.maghribHr);
            float ssW = pLbl.measureText(ss);
            c.drawText(ss, w - padX * 0.5f - ssW, horizonY + 18f * getResources().getDisplayMetrics().density, pLbl);

            c.drawText(String.format("Solar Alt: %+.1f\u00B0", res.solarAltDeg), padX * 0.5f, 22f * getResources().getDisplayMetrics().density, pLbl);
            c.drawText(String.format("%s (%.0f%%)", res.moonPhaseName, res.moonIllumPct), padX * 0.5f, 38f * getResources().getDisplayMetrics().density, pLbl);
        }
    }
}
