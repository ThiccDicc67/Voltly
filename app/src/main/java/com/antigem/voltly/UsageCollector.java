package com.antigem.voltly;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Android-side glue for the Apps tab: checks the Usage access app-op, reads UsageEvents
 * and resolves app labels/icons. Everything stays on the device.
 */
final class UsageCollector {
    static final int RANGE_TODAY = 0, RANGE_24H = 1, RANGE_7D = 2;
    static final String[] RANGE_NAMES = {"Today", "24H", "7D"};
    static final String[] RANGE_TITLES = {"Today", "Last 24 hours", "Last 7 days"};

    private UsageCollector() {}

    static final class AppMeta {
        final String label;
        /** Real app icon, or null to draw a fallback badge (letter or demo glyph). */
        final Drawable icon;
        /** Non-zero only for demo apps. */
        final int demoIconRes;

        AppMeta(String label, Drawable icon, int demoIconRes) {
            this.label = label;
            this.icon = icon;
            this.demoIconRes = demoIconRes;
        }
    }

    static final class Loaded {
        UsageMath.Result result;
        final Map<String, AppMeta> meta = new HashMap<>();
    }

    static long windowStart(int range, long now) {
        if (range == RANGE_7D) return now - 7L * 24 * 60 * 60 * 1000;
        if (range == RANGE_TODAY) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        }
        return now - 24L * 60 * 60 * 1000;
    }

    /** True when the user granted "Usage access" (PACKAGE_USAGE_STATS app-op) to Voltly. */
    static boolean hasUsageAccess(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int uid = Process.myUid();
            String pkg = c.getPackageName();
            int mode = AppOpsManager.MODE_DEFAULT;
            if (ops != null) {
                if (Build.VERSION.SDK_INT >= 29) {
                    mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, pkg);
                } else {
                    mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, pkg);
                }
            }
            if (mode == AppOpsManager.MODE_ALLOWED) return true;
            return c.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Blocking load; call from a background thread. Reuses previously resolved app metadata
     * from {@code cache}.
     */
    static Loaded load(Context ctx, int range, long end, boolean demo, Map<String, AppMeta> cache) {
        return loadWindow(ctx, windowStart(range, end), end, demo, cache);
    }

    /** Loads only the current battery tracking session, not a calendar-day range. */
    static Loaded loadWindow(Context ctx, long start, long end, boolean demo, Map<String, AppMeta> cache) {
        Loaded out = new Loaded();
        if (demo) {
            List<UsageMath.Event> events = DemoData.usageEvents(end);
            List<HistoryStore.Sample> samples = DemoData.generate(end);
            out.result = UsageMath.analyze(start, end, events, samples);
            for (UsageMath.AppUse u : out.result.apps) {
                String label = DemoData.demoAppLabel(u.pkg);
                out.meta.put(u.pkg, new AppMeta(label != null ? label : u.pkg, null, DemoData.demoAppIcon(u.pkg)));
            }
            return out;
        }
        if (!hasUsageAccess(ctx)) {
            out.result = UsageMath.empty(start, end);
            return out;
        }
        List<UsageMath.Event> events = readEvents(ctx, start, end);
        List<HistoryStore.Sample> samples = HistoryStore.get(ctx)
                .querySince(start - UsageMath.MAX_SAMPLE_GAP_MS - 60_000L);
        out.result = UsageMath.analyze(start, end, events, samples);
        PackageManager pm = ctx.getPackageManager();
        for (UsageMath.AppUse u : out.result.apps) {
            AppMeta m = cache != null ? cache.get(u.pkg) : null;
            if (m == null) {
                m = resolveMeta(pm, u.pkg);
                if (cache != null) cache.put(u.pkg, m);
            }
            out.meta.put(u.pkg, m);
        }
        return out;
    }

    /** Reads Android usage events for [start, end] plus screen/foreground lookback. */
    static List<UsageMath.Event> readEvents(Context ctx, long start, long end) {
        List<UsageMath.Event> out = new ArrayList<>();
        try {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return out;
            long begin = Math.max(0L, start - UsageMath.SCREEN_LOOKBACK_MS);
            UsageEvents ue = usm.queryEvents(begin, end);
            if (ue == null) return out;
            UsageEvents.Event e = new UsageEvents.Event();
            while (ue.hasNextEvent()) {
                ue.getNextEvent(e);
                int type = mapType(e.getEventType());
                if (type == 0) continue;
                out.add(new UsageMath.Event(e.getTimeStamp(), type, e.getPackageName(), e.getClassName()));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private static int mapType(int raw) {
        switch (raw) {
            case UsageEvents.Event.MOVE_TO_FOREGROUND: return UsageMath.EV_FOREGROUND;
            case UsageEvents.Event.MOVE_TO_BACKGROUND: return UsageMath.EV_BACKGROUND;
            case UsageEvents.Event.SCREEN_INTERACTIVE: return UsageMath.EV_SCREEN_ON;
            case UsageEvents.Event.SCREEN_NON_INTERACTIVE: return UsageMath.EV_SCREEN_OFF;
            case UsageEvents.Event.FOREGROUND_SERVICE_START: return UsageMath.EV_FGS_START;
            case UsageEvents.Event.FOREGROUND_SERVICE_STOP: return UsageMath.EV_FGS_STOP;
            case UsageEvents.Event.ACTIVITY_STOPPED: return UsageMath.EV_ACTIVITY_STOPPED;
            case UsageEvents.Event.DEVICE_SHUTDOWN: return UsageMath.EV_DEVICE_SHUTDOWN;
            default: return 0;
        }
    }

    /** Resolves an app's label and icon from PackageManager, with friendly fallbacks. */
    static AppMeta resolveMeta(PackageManager pm, String pkg) {
        String label = null;
        Drawable icon = null;
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            if (cs != null && cs.length() > 0) label = cs.toString().trim();
            try { icon = pm.getApplicationIcon(ai); } catch (Throwable ignored) { }
        } catch (Throwable ignored) { }
        if (label == null || label.isEmpty()) label = UsageLabels.labelFor(pkg);
        return new AppMeta(label, icon, 0);
    }

    /** Metadata for a stored session app: demo glyph, real icon, or the saved label fallback. */
    static AppMeta metaFor(Context ctx, String pkg, String storedLabel, boolean demo) {
        if (demo || (pkg != null && pkg.startsWith("demo."))) {
            String label = storedLabel != null && !storedLabel.isEmpty() ? storedLabel : DemoData.demoAppLabel(pkg);
            if (label == null) label = UsageLabels.labelFor(pkg);
            return new AppMeta(label, null, DemoData.demoAppIcon(pkg));
        }
        AppMeta m = resolveMeta(ctx.getPackageManager(), pkg);
        if (storedLabel != null && !storedLabel.isEmpty() && (m == null || m.label == null || m.label.equals(UsageLabels.labelFor(pkg)))) {
            return new AppMeta(storedLabel, m != null ? m.icon : null, 0);
        }
        return m != null ? m : new AppMeta(storedLabel != null ? storedLabel : UsageLabels.labelFor(pkg), null, 0);
    }
}