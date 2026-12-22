package com.nothing.taskmanager;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import java.util.Calendar;
import java.util.TimeZone;

public class AstroEngine {

    public static class Result {
        public double fajrHr, sunriseHr, zoharHr, asarHr, maghribHr, ishaHr;
        public double nowHr;
        public double solarAltDeg;
        public double dayProgress;
        public double moonIllumPct;
        public double moonAgeDays;
        public double moonPhaseAngle;
        public String moonPhaseName;
        public int nextPrayerIdx;
        public int minsToNext;
    }

    private static double fixAngle(double a) {
        a = a - 360.0 * Math.floor(a / 360.0);
        return a < 0 ? a + 360.0 : a;
    }

    private static double fixHour(double h) {
        h = h - 24.0 * Math.floor(h / 24.0);
        return h < 0 ? h + 24.0 : h;
    }

    private static double julianDay(int y, int m, int d, double hourUtc) {
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        int A = y / 100;
        int B = 2 - A + (A / 4);
        return Math.floor(365.25 * (y + 4716))
                + Math.floor(30.6001 * (m + 1))
                + d + (hourUtc / 24.0) + B - 1524.5;
    }

    private static double[] sunDeclAndEqt(double jd) {
        double D = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * D);
        double q = fixAngle(280.459 + 0.98564736 * D);
        double L = fixAngle(q + 1.915 * Math.sin(Math.toRadians(g)) + 0.020 * Math.sin(Math.toRadians(2.0 * g)));
        double e = 23.439 - 0.00000036 * D;
        double ra = Math.toDegrees(mathAtan2(Math.cos(Math.toRadians(e)) * Math.sin(Math.toRadians(L)), Math.cos(Math.toRadians(L)))) / 15.0;
        ra = fixHour(ra);
        double eqt = q / 15.0 - ra;
        if (eqt > 12.0) eqt -= 24.0;
        if (eqt < -12.0) eqt += 24.0;
        double decl = Math.toDegrees(Math.asin(Math.sin(Math.toRadians(e)) * Math.sin(Math.toRadians(L))));
        return new double[]{decl, eqt};
    }

    private static double mathAtan2(double y, double x) {
        return Math.atan2(y, x);
    }

    private static double midDay(double jdBase, double t) {
        double eqt = sunDeclAndEqt(jdBase + t)[1];
        return fixHour(12.0 - eqt);
    }

    private static double sunAngleTime(double jdBase, double lat, double angle, double t, boolean ccw) {
        double decl = sunDeclAndEqt(jdBase + t)[0];
        double noon = midDay(jdBase, t);
        double cosVal = (-Math.sin(Math.toRadians(angle))
                - Math.sin(Math.toRadians(decl)) * Math.sin(Math.toRadians(lat)))
                / (Math.cos(Math.toRadians(decl)) * Math.cos(Math.toRadians(lat)));
        if (cosVal > 1.0) cosVal = 1.0;
        if (cosVal < -1.0) cosVal = -1.0;
        double V = Math.toDegrees(Math.acos(cosVal)) / 15.0;
        return noon + (ccw ? -V : V);
    }

    private static double asrTime(double jdBase, double lat, int factor, double t) {
        double decl = sunDeclAndEqt(jdBase + t)[0];
        double angle = -Math.toDegrees(Math.atan(1.0 / (factor + Math.tan(Math.toRadians(Math.abs(lat - decl))))));
        return sunAngleTime(jdBase, lat, angle, t, false);
    }

    public static Result compute(double lat, double lon, double fajrAngle, double ishaAngle, int asrFactor) {
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hr = cal.get(Calendar.HOUR_OF_DAY);
        int mn = cal.get(Calendar.MINUTE);
        int sc = cal.get(Calendar.SECOND);

        TimeZone tzObj = cal.getTimeZone();
        double tzHours = tzObj.getOffset(cal.getTimeInMillis()) / 3600000.0;

        double jdBase = julianDay(year, month, day, 0.0) - lon / (15.0 * 24.0);
        double offset = tzHours - lon / 15.0;

        Result r = new Result();
        r.fajrHr = fixHour(sunAngleTime(jdBase, lat, fajrAngle, 5.0 / 24.0, true) + offset);
        r.sunriseHr = fixHour(sunAngleTime(jdBase, lat, 0.833, 6.0 / 24.0, true) + offset);
        r.zoharHr = fixHour(midDay(jdBase, 12.0 / 24.0) + offset + (1.0 / 60.0));
        r.asarHr = fixHour(asrTime(jdBase, lat, asrFactor, 15.0 / 24.0) + offset);
        r.maghribHr = fixHour(sunAngleTime(jdBase, lat, 0.833, 18.0 / 24.0, false) + offset);
        r.ishaHr = fixHour(sunAngleTime(jdBase, lat, ishaAngle, 19.0 / 24.0, false) + offset);

        r.nowHr = hr + mn / 60.0 + sc / 3600.0;

        Calendar utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        double utcHr = utcCal.get(Calendar.HOUR_OF_DAY) + utcCal.get(Calendar.MINUTE) / 60.0 + utcCal.get(Calendar.SECOND) / 3600.0;
        double jdNow = julianDay(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH) + 1,
                utcCal.get(Calendar.DAY_OF_MONTH),
                utcHr
        );
        double[] sunNow = sunDeclAndEqt(jdNow);
        double declNow = sunNow[0];
        double eqtNow = sunNow[1];
        double trueSolarTime = fixHour(utcHr + lon / 15.0 + eqtNow);
        double hourAngleDeg = (trueSolarTime - 12.0) * 15.0;
        double sinAlt = Math.sin(Math.toRadians(lat)) * Math.sin(Math.toRadians(declNow))
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(declNow)) * Math.cos(Math.toRadians(hourAngleDeg));
        if (sinAlt > 1.0) sinAlt = 1.0;
        if (sinAlt < -1.0) sinAlt = -1.0;
        r.solarAltDeg = Math.toDegrees(Math.asin(sinAlt));

        if (r.nowHr >= r.sunriseHr && r.nowHr <= r.maghribHr) {
            r.dayProgress = (r.nowHr - r.sunriseHr) / Math.max(0.1, r.maghribHr - r.sunriseHr);
        } else {
            r.dayProgress = (r.nowHr < r.sunriseHr) ? -0.1 : 1.1;
        }

        double[] times = new double[]{r.fajrHr, r.zoharHr, r.asarHr, r.maghribHr, r.ishaHr};
        r.nextPrayerIdx = -1;
        for (int idx = 0; idx < times.length; idx++) {
            if (r.nowHr < times[idx]) {
                r.nextPrayerIdx = idx;
                r.minsToNext = (int) Math.ceil((times[idx] - r.nowHr) * 60.0);
                break;
            }
        }
        if (r.nextPrayerIdx == -1) {
            r.nextPrayerIdx = 0;
            r.minsToNext = (int) Math.ceil((24.0 - r.nowHr + r.fajrHr) * 60.0);
        }

        double T = (jdNow - 2451545.0) / 36525.0;
        double D = 297.8501921 + 445267.1114034 * T - 0.0018819 * T * T;
        double M = 357.5291092 + 35999.0502909 * T - 0.0001536 * T * T;
        double Mp = 134.9633964 + 477198.8675055 * T + 0.0087414 * T * T;

        double dRad = Math.toRadians(D);
        double mRad = Math.toRadians(M);
        double mpRad = Math.toRadians(Mp);

        double phaseAngle = 180.0 - D
                - 6.289 * Math.sin(mpRad)
                + 2.100 * Math.sin(mRad)
                - 1.274 * Math.sin(2.0 * dRad - mpRad)
                - 0.658 * Math.sin(2.0 * dRad)
                - 0.214 * Math.sin(2.0 * mpRad)
                - 0.110 * Math.sin(dRad);
        phaseAngle = fixAngle(phaseAngle);

        r.moonPhaseAngle = phaseAngle;
        r.moonIllumPct = ((1.0 + Math.cos(Math.toRadians(phaseAngle))) / 2.0) * 100.0;
        double synodic = 29.530588853;
        r.moonAgeDays = (fixAngle(180.0 - phaseAngle) / 360.0) * synodic;

        if (r.moonAgeDays < 1.8 || r.moonAgeDays > 27.7) {
            r.moonPhaseName = "NEW MOON";
        } else if (r.moonAgeDays < 6.4) {
            r.moonPhaseName = "WAXING CRES";
        } else if (r.moonAgeDays < 8.4) {
            r.moonPhaseName = "FIRST QTR";
        } else if (r.moonAgeDays < 13.8) {
            r.moonPhaseName = "WAXING GIBB";
        } else if (r.moonAgeDays < 15.8) {
            r.moonPhaseName = "FULL MOON";
        } else if (r.moonAgeDays < 21.1) {
            r.moonPhaseName = "WANING GIBB";
        } else if (r.moonAgeDays < 23.1) {
            r.moonPhaseName = "LAST QTR";
        } else {
            r.moonPhaseName = "WANING CRES";
        }

        return r;
    }

    public static String[] formatTimeParts(double h) {
        h = fixHour(h);
        int hr = (int) h;
        int mn = (int) Math.round((h - hr) * 60.0);
        if (mn == 60) {
            hr = (hr + 1) % 24;
            mn = 0;
        }
        String ampm = (hr < 12) ? "AM" : "PM";
        int hr12 = hr % 12;
        if (hr12 == 0) hr12 = 12;
        return new String[]{String.format("%02d:%02d", hr12, mn), ampm};
    }

    public static String format24Short(double h) {
        h = fixHour(h);
        int hr = (int) h;
        int mn = (int) Math.round((h - hr) * 60.0);
        if (mn == 60) {
            hr = (hr + 1) % 24;
            mn = 0;
        }
        return String.format("%02d:%02d", hr, mn);
    }

    public static Bitmap drawSunArcBitmap(Context ctx, Result r) {
        int w = 360;
        int h = 114;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float padX = 28f;
        float horizonY = 86f;
        float arcW = w - 2f * padX;
        float peakH = 62f;

        Paint pHorizon = new Paint(Paint.ANTI_ALIAS_FLAG);
        pHorizon.setColor(Color.parseColor("#4DFFFFFF"));
        pHorizon.setStrokeWidth(2f);
        pHorizon.setPathEffect(new DashPathEffect(new float[]{6f, 6f}, 0));
        c.drawLine(padX - 10f, horizonY, w - padX + 10f, horizonY, pHorizon);

        Paint pArcBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        pArcBg.setColor(Color.parseColor("#33FFFFFF"));
        pArcBg.setStyle(Paint.Style.STROKE);
        pArcBg.setStrokeWidth(3f);

        Path pathBg = new Path();
        for (int i = 0; i <= 60; i++) {
            float t = i / 60f;
            float x = padX + t * arcW;
            float y = horizonY - (float) Math.sin(Math.PI * t) * peakH;
            if (i == 0) pathBg.moveTo(x, y);
            else pathBg.lineTo(x, y);
        }
        c.drawPath(pathBg, pArcBg);

        Bitmap sunTex = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.sun_surface);
        float pClamped = (float) Math.max(0.0, Math.min(1.0, r.dayProgress));
        if (r.dayProgress >= 0.0 && r.dayProgress <= 1.0) {
            Paint pArcFg = new Paint(Paint.ANTI_ALIAS_FLAG);
            pArcFg.setColor(Color.parseColor("#FFD54F"));
            pArcFg.setStyle(Paint.Style.STROKE);
            pArcFg.setStrokeWidth(3.5f);
            Path pathFg = new Path();
            for (int i = 0; i <= 60; i++) {
                float t = (i / 60f) * pClamped;
                float x = padX + t * arcW;
                float y = horizonY - (float) Math.sin(Math.PI * t) * peakH;
                if (i == 0) pathFg.moveTo(x, y);
                else pathFg.lineTo(x, y);
            }
            c.drawPath(pathFg, pArcFg);

            float sx = padX + pClamped * arcW;
            float sy = horizonY - (float) Math.sin(Math.PI * pClamped) * peakH;
            if (sunTex != null) {
                float rSun = 20f;
                c.drawBitmap(sunTex, null, new RectF(sx - rSun, sy - rSun, sx + rSun, sy + rSun), new Paint(Paint.FILTER_BITMAP_FLAG));
            }
        } else {
            float sx = (r.dayProgress < 0) ? padX : (w - padX);
            float sy = horizonY + 12f;
            if (sunTex != null) {
                float rSun = 12f;
                Paint pDim = new Paint(Paint.FILTER_BITMAP_FLAG);
                pDim.setAlpha(150);
                c.drawBitmap(sunTex, null, new RectF(sx - rSun, sy - rSun, sx + rSun, sy + rSun), pDim);
            }
        }

        Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
        pText.setColor(Color.parseColor("#B3FFFFFF"));
        pText.setTextSize(19f);
        pText.setTypeface(android.graphics.Typeface.SANS_SERIF);
        String altStr = String.format("ALT %+.0f\u00B0", r.solarAltDeg);
        c.drawText(altStr, 10f, 22f, pText);

        return bmp;
    }

    public static Bitmap drawMoonDiskBitmap(Context ctx, Result r) {
        int size = 128;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f;
        float cy = size / 2f;
        float rad = 54f;

        // Draw realistic lunar texture
        Bitmap moonTex = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.moon_surface);
        if (moonTex != null) {
            c.drawBitmap(moonTex, null, new RectF(cx - rad, cy - rad, cx + rad, cy + rad), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            Paint pFallback = new Paint(Paint.ANTI_ALIAS_FLAG);
            pFallback.setColor(Color.parseColor("#EAEAEA"));
            c.drawCircle(cx, cy, rad, pFallback);
        }

        // Apply realistic terminator shadow overlay matching lunar phase
        double k = r.moonIllumPct / 100.0;
        boolean waxing = r.moonAgeDays <= 14.765;
        Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        pShadow.setColor(Color.parseColor("#D80A0C12"));
        pShadow.setStrokeWidth(1.5f);

        for (int py = (int) (cy - rad); py <= (int) (cy + rad); py++) {
            float dy = py - cy;
            float halfW = (float) Math.sqrt(Math.max(0f, rad * rad - dy * dy));
            float xLeft = cx - halfW;
            float xRight = cx + halfW;
            float term = (float) ((2.0 * k - 1.0) * halfW);
            if (waxing) {
                // Dark on left up to (cx - term)
                float endX = Math.max(xLeft, Math.min(xRight, cx - term));
                if (endX > xLeft) c.drawLine(xLeft, py, endX, py, pShadow);
            } else {
                // Dark on right from (cx + term) to xRight
                float startX = Math.max(xLeft, Math.min(xRight, cx + term));
                if (xRight > startX) c.drawLine(startX, py, xRight, py, pShadow);
            }
        }

        return bmp;
    }
}
