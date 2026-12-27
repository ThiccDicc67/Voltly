package com.antigem.voltly;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.text.SimpleDateFormat;

/** Shared per-app row/sheet formatting and icon fallbacks for the Apps tab and session history. */
final class AppUsageUi {
    private AppUsageUi() {}

    /** App icon, demo glyph badge, or a colored initial when PackageManager hides the app. */
    static FrameLayout iconView(Context c, Palette p, String label, String pkg, UsageCollector.AppMeta m, int sizeDp) {
        FrameLayout box = new FrameLayout(c);
        if (m != null && m.icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(m.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            lp.gravity = Gravity.CENTER;
            box.addView(iv, lp);
        } else if (m != null && m.demoIconRes != 0) {
            box.setBackground(Ui.round(p.accentSoft, sizeDp * 0.3f, c));
            int inner = Math.round(sizeDp * 0.5f);
            ImageView iv = Ui.icon(c, m.demoIconRes, inner, p.accentText);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(c, inner), Ui.dp(c, inner));
            lp.gravity = Gravity.CENTER;
            box.addView(iv, lp);
        } else {
            int[] colors = {p.info, p.success, p.warning, p.accentText, p.danger, p.arcEnd};
            int color = colors[Math.floorMod(pkg == null ? 0 : pkg.hashCode(), colors.length)];
            box.setBackground(Ui.round(Ui.alpha(color, p.dark ? 0x2A : 0x1F), sizeDp * 0.3f, c));
            TextView letter = Ui.tv(c, UsageLabels.upperInitial(label), sizeDp * 0.42f, 800, color);
            letter.setGravity(Gravity.CENTER);
            box.addView(letter, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return box;
    }

    static String fmtRate(float rate) {
        if (Float.isNaN(rate)) return "—";
        return String.format(Locale.US, "%.1f%%/h", rate);
    }

    static String fmtPct(double pct) {
        return String.format(Locale.US, "%.1f%%", Math.max(0.0, pct));
    }

    static String usedLabel(double pct, int cap) {
        String p = fmtPct(pct);
        if (cap > 0) {
            int mah = (int) Math.round(Math.max(0.0, pct) * cap / 100.0);
            if (mah > 0) return p + " · " + Ui.fmtMah(mah);
        }
        return p;
    }

    static String fmtDur(long ms) {
        if (ms <= 0) return "None";
        if (ms < 60_000L) return "<1m";
        return Ui.fmtDurationLong(ms);
    }

    /** Short description like "1h 20m on screen · 3 launches" for app and history rows. */
    static String appSub(UsageMath.AppUse u) {
        String timePart;
        if (u.screenTimeMs >= 60_000L) {
            timePart = fmtDur(u.screenTimeMs) + " on screen";
        } else if (u.activeOffMs >= 60_000L) {
            timePart = fmtDur(u.activeOffMs) + " in background";
        } else {
            timePart = fmtDur(Math.max(u.screenTimeMs, u.activeOffMs)) + " active";
        }
        if (u.launches > 0) return timePart + " · " + u.launches + (u.launches == 1 ? " launch" : " launches");
        return timePart;
    }

    static String withMahPerHour(String base, float rate, int cap) {
        if (cap > 0 && !Float.isNaN(rate)) {
            double mahH = rate * cap / 100.0;
            if (mahH >= 0.5) return base + " · ≈ " + Ui.fmtMah((int) Math.round(mahH)) + "/h";
        }
        return base;
    }

    /** "Today, 08:12 → 19:42" for same-day sessions, "Mon, 19:02 → Tue, 07:01" across midnight. */
    static String sessionRange(long start, long end, long now) {
        Calendar xs = Calendar.getInstance(), xe = Calendar.getInstance(), n = Calendar.getInstance();
        xs.setTimeInMillis(start);
        xe.setTimeInMillis(end);
        n.setTimeInMillis(now);
        if (xs.get(Calendar.YEAR) == xe.get(Calendar.YEAR) && xs.get(Calendar.DAY_OF_YEAR) == xe.get(Calendar.DAY_OF_YEAR)) {
            String day;
            if (xs.get(Calendar.YEAR) == n.get(Calendar.YEAR) && xs.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)) {
                day = "Today";
            } else {
                Calendar y = (Calendar) n.clone();
                y.add(Calendar.DAY_OF_YEAR, -1);
                if (xs.get(Calendar.YEAR) == y.get(Calendar.YEAR) && xs.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)) {
                    day = "Yesterday";
                } else {
                    day = new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(new Date(start));
                }
            }
            return day + ", " + Ui.fmtTime(start) + " → " + Ui.fmtTime(end);
        }
        return Ui.fmtDayTime(start) + " → " + Ui.fmtDayTime(end);
    }

    static String fmtWhen(long ts, long now) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(ts);
        y.setTimeInMillis(now);
        if (x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)) {
            return "Today, " + Ui.fmtTime(ts);
        }
        Calendar z = (Calendar) y.clone();
        z.add(Calendar.DAY_OF_YEAR, -1);
        if (x.get(Calendar.YEAR) == z.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == z.get(Calendar.DAY_OF_YEAR)) {
            return "Yesterday, " + Ui.fmtTime(ts);
        }
        return Ui.fmtDayTime(ts);
    }
}