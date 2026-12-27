package com.antigem.voltly;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Shared UI factory helpers. Everything is built in code so the app has zero dependencies. */
public final class Ui {
    private static final HashMap<Integer, Typeface> FONTS = new HashMap<>();
    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    public static Typeface font(Context context, int weight) {
        synchronized (FONTS) {
            Typeface cached = FONTS.get(weight);
            if (cached != null) return cached;
            int res;
            switch (weight) {
                case 500: res = R.font.manrope_medium; break;
                case 600: res = R.font.manrope_semibold; break;
                case 700: res = R.font.manrope_bold; break;
                case 800: res = R.font.manrope_extrabold; break;
                default: res = R.font.manrope_regular; break;
            }
            Typeface tf;
            try {
                tf = context.getApplicationContext().getResources().getFont(res);
            } catch (Exception e) {
                tf = Typeface.create("sans-serif", weight >= 700 ? Typeface.BOLD : Typeface.NORMAL);
            }
            FONTS.put(weight, tf);
            return tf;
        }
    }

    public static TextView tv(Context c, CharSequence text, float sizeSp, int weight, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTypeface(font(c, weight));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView body(Context c, CharSequence text, float sizeSp, int color) {
        TextView t = tv(c, text, sizeSp, 500, color);
        t.setLineSpacing(dp(c, 3f), 1f);
        return t;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static GradientDrawable round(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable roundStroke(int fill, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable g = round(fill, radiusDp, c);
        g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static GradientDrawable gradient(int start, int end, float radiusDp, Context c, GradientDrawable.Orientation orientation) {
        GradientDrawable g = new GradientDrawable(orientation, new int[]{start, end});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable cardBg(Palette p, Context c) {
        GradientDrawable g = gradient(p.dark ? p.surface2 : p.surface, p.surface, 26, c, GradientDrawable.Orientation.TL_BR);
        g.setStroke(dp(c, 1), p.strokeSoft);
        return g;
    }

    public static GradientDrawable cardBg(Palette p, Context c, float radiusDp) {
        GradientDrawable g = gradient(p.dark ? p.surface2 : p.surface, p.surface, radiusDp, c, GradientDrawable.Orientation.TL_BR);
        g.setStroke(dp(c, 1), p.strokeSoft);
        return g;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static ImageView icon(Context c, int res, int sizeDp, int tint) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(tint);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    public static FrameLayout badge(Context c, int res, int color, int sizeDp, int iconDp) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(round(alpha(color, 30), sizeDp * 0.33f, c));
        ImageView iv = icon(c, res, iconDp, color);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(c, iconDp), dp(c, iconDp));
        ilp.gravity = Gravity.CENTER;
        f.addView(iv, ilp);
        return f;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, int weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams lpm(int w, int h, float l, float t, float r, float b, Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static LinearLayout.LayoutParams lpm(int w, int h, int weight, float l, float t, float r, float b, Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static FrameLayout.LayoutParams flp(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    public static TextView sectionLabel(Context c, String text, Palette p) {
        TextView t = tv(c, text.toUpperCase(Locale.US), 11f, 700, p.muted);
        t.setLetterSpacing(0.13f);
        return t;
    }

    public static TextView pill(Context c, String text, int textColor, int bgColor) {
        TextView t = tv(c, text, 10.5f, 700, textColor);
        t.setLetterSpacing(0.07f);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bgColor, 100, c));
        int px = dp(c, 10), py = dp(c, 5);
        t.setPadding(px, py, px, py);
        return t;
    }

    // ---------- Formatting ----------

    public static String fmtPower(float w) {
        if (Float.isNaN(w) || w < 0) return "—";
        if (w >= 100f) return String.format(Locale.US, "%.0f W", w);
        if (w >= 10f) return String.format(Locale.US, "%.1f W", w);
        return String.format(Locale.US, "%.2f W", w);
    }

    public static String fmtPowerShort(float w) {
        if (Float.isNaN(w) || w < 0) return "—";
        return String.format(Locale.US, "%.1f W", w);
    }

    public static String fmtCurrent(float ma) {
        if (Float.isNaN(ma)) return "—";
        if (ma >= 1000f) return String.format(Locale.US, "%.2f A", ma / 1000f);
        return String.format(Locale.US, "%.0f mA", ma);
    }

    public static String fmtVoltage(int mv) {
        if (mv <= 0) return "—";
        return String.format(Locale.US, "%.2f V", mv / 1000f);
    }

    public static String fmtTemp(float c, boolean fahrenheit) {
        if (Float.isNaN(c)) return "—";
        return String.format(Locale.US, "%.1f°%s", fahrenheit ? c * 9f / 5f + 32f : c, fahrenheit ? "F" : "C");
    }

    public static String fmtTempInt(int c, boolean fahrenheit) {
        return Math.round(fahrenheit ? c * 9f / 5f + 32f : c) + "°" + (fahrenheit ? "F" : "C");
    }

    public static String fmtMah(int mah) {
        if (mah <= 0) return "—";
        return String.format(Locale.US, "%,d mAh", mah);
    }

    public static String fmtDuration(long ms) {
        if (ms <= 0) return "—";
        long mins = Math.round(ms / 60000.0);
        if (mins < 1) return "<1m";
        long days = mins / 1440, hours = (mins % 1440) / 60, rem = mins % 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + rem + "m";
        return rem + "m";
    }

    public static String fmtDurationLong(long ms) {
        if (ms <= 0) return "0m";
        long mins = Math.round(ms / 60000.0);
        long days = mins / 1440, hours = (mins % 1440) / 60, rem = mins % 60;
        if (days > 0) return days + "d " + hours + "h " + rem + "m";
        if (hours > 0) return hours + "h " + rem + "m";
        return rem + "m";
    }

    public static String fmtTime(long ts) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ts));
    }

    public static String fmtDayTime(long ts) {
        return new SimpleDateFormat("EEE, HH:mm", Locale.getDefault()).format(new Date(ts));
    }

    public static String fmtDateLong(long ts) {
        return new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new Date(ts));
    }

    public static String fmtDateShort(long ts) {
        return new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(ts));
    }

    public static String fmtUpdated(long ts, long now) {
        long s = Math.max(0, (now - ts) / 1000);
        if (s < 5) return "Updated just now";
        if (s < 60) return "Updated " + s + "s ago";
        long m = s / 60;
        if (m < 60) return "Updated " + m + "m ago";
        return "Updated " + fmtTime(ts);
    }

    public static int tempColor(Palette p, float tempC) {
        if (Float.isNaN(tempC)) return p.faint;
        if (tempC >= 45f) return p.danger;
        if (tempC >= 39f) return p.warning;
        if (tempC < 10f) return p.info;
        return p.success;
    }

    public static int healthColor(Palette p, int health) {
        if (health == android.os.BatteryManager.BATTERY_HEALTH_GOOD) return p.success;
        if (health == android.os.BatteryManager.BATTERY_HEALTH_UNKNOWN) return p.muted;
        return p.warning;
    }

    public static String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h < 5) return "Good night";
        if (h < 12) return "Good morning";
        if (h < 17) return "Good afternoon";
        if (h < 22) return "Good evening";
        return "Good night";
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    // ---------- System shortcuts ----------

    public static boolean open(Activity a, Intent intent) {
        try { a.startActivity(intent); return true; } catch (Exception e) { return false; }
    }

    public static boolean openBatterySaver(Activity a) {
        if (open(a, new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))) return true;
        if (open(a, new Intent(Settings.ACTION_SETTINGS))) return true;
        toast(a, "Battery settings are not available on this device");
        return false;
    }

    public static boolean openBatteryUsage(Activity a) {
        Intent i = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (open(a, i)) return true;
        if (open(a, new Intent(Settings.ACTION_SETTINGS))) return true;
        toast(a, "Battery usage is not available on this device");
        return false;
    }

    public static boolean openAppNotificationSettings(Activity a) {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
        if (open(a, i)) return true;
        Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", a.getPackageName(), null));
        if (open(a, fallback)) return true;
        toast(a, "Notification settings are not available on this device");
        return false;
    }

    public static boolean openUsageAccessSettings(Activity a) {
        // Some OEM Settings builds open the exact Voltly toggle when a package URI is attached;
        // AOSP ignores it and opens the Usage access list, which is the fallback below.
        Intent direct = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        direct.setData(Uri.fromParts("package", a.getPackageName(), null));
        if (open(a, direct)) return true;
        if (open(a, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))) return true;
        if (open(a, new Intent(Settings.ACTION_SETTINGS))) return true;
        toast(a, "Usage access settings are not available on this device");
        return false;
    }

    public static boolean openSystemBatterySettings(Activity a) {
        return open(a, new Intent(Settings.ACTION_SETTINGS));
    }
}