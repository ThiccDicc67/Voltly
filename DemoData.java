package com.antigem.voltly;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Deterministic sample history used only when the user explicitly turns on demo data. */
public final class DemoData {
    private DemoData() {}

    public static List<HistoryStore.Sample> generate(long now) {
        List<HistoryStore.Sample> out = new ArrayList<>();
        long step = 15L * 60_000L;
        long from = now - HistoryStore.RETENTION_MS;
        long first = (from / step) * step;
        for (long ts = first; ts < now - 3L * 60_000L; ts += step) out.add(sampleAt(ts));
        out.add(sampleAt(now));
        return out;
    }

    private static HistoryStore.Sample sampleAt(long ts) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(ts);
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        long dayStart = cal.getTimeInMillis();
        double m = (ts - dayStart) / 60000.0;

        double level; double power; double temp; int status; int plugged;
        double wake = 0.5 + 0.5 * Math.sin((m / 1440.0) * Math.PI * 2 - 1.2); // 0 at night, 1 midday
        if (m < 420) {
            level = 62 - 8 * (m / 420.0); status = 3; plugged = 0;
            power = 0.35 + 0.25 * (1 - m / 420.0); temp = 27.5;
        } else if (m < 480) {
            double p = (m - 420) / 60.0;
            level = 54 + 34 * ease(p); status = 2; plugged = 1;
            power = 22 - 10 * p + 1.1 * Math.sin(m); temp = 28 + 4 + 7 * Math.sin(Math.PI * p);
        } else if (m < 1080) {
            double p = (m - 480) / 600.0;
            double active = 0.55 + 0.45 * Math.sin(Math.PI * p);
            level = 88 - 46 * (0.7 * p + 0.3 * ease(p)); status = 3; plugged = 0;
            power = (1.3 + 2.1 * wake) * active + 0.6 * Math.sin(m / 9.0);
            temp = 29 + 2.2 * active + 1.0 * Math.sin(m / 17.0);
        } else if (m < 1140) {
            double p = (m - 1080) / 60.0;
            level = 42 + 58 * ease(p); status = 2; plugged = 1;
            power = 20 - 8 * p + 1.0 * Math.cos(m); temp = 28 + 4.5 + 7.5 * Math.sin(Math.PI * p);
        } else {
            double p = (m - 1140) / 300.0;
            level = 100 - 38 * p; status = 3; plugged = 0;
            power = 0.8 + 1.5 * (1 - p) + 0.5 * wake; temp = 28.5 + 1.5 * Math.sin(Math.PI * p);
        }

        // Gentle, continuous sensor-style jitter.
        level += 1.1 * Math.sin(ts / 5400000.0) + 0.45 * Math.sin(ts / 1300000.0);
        power = Math.max(0.2, power + 0.25 * Math.sin(ts / 700000.0));
        temp += 0.45 * Math.sin(ts / 2100000.0);

        HistoryStore.Sample s = new HistoryStore.Sample();
        s.ts = ts;
        s.level = Math.max(5, Math.min(100, (int) Math.round(level)));
        s.status = status; s.plugged = plugged;
        s.tempC = (float) Math.round(temp * 10) / 10f;
        s.powerW = (float) Math.round(power * 100) / 100f;
        s.voltageMv = Math.round(3520 + s.level * 6.3f + 12f * (float) Math.sin(ts / 500000.0));
        s.currentMa = Math.max(0, Math.round(s.powerW * 1000f / (s.voltageMv / 1000f)));
        return s;
    }

    private static double ease(double p) { return p * p * (3 - 2 * p); }

    // ------------------------------------------------------------------
    // Demo app usage (only used while "Demo history" is switched on)
    // ------------------------------------------------------------------

    public static final String DEMO_VIDEO = "demo.video";
    public static final String DEMO_CHAT = "demo.chat";
    public static final String DEMO_MUSIC = "demo.music";
    public static final String DEMO_BROWSER = "demo.browser";
    public static final String DEMO_MAPS = "demo.maps";
    public static final String DEMO_GAME = "demo.game";
    public static final String DEMO_CAMERA = "demo.camera";

    public static String demoAppLabel(String pkg) {
        switch (pkg) {
            case DEMO_VIDEO: return "Streamly";
            case DEMO_CHAT: return "Chatter";
            case DEMO_MUSIC: return "TuneBox";
            case DEMO_BROWSER: return "Webly";
            case DEMO_MAPS: return "Mapsy";
            case DEMO_GAME: return "Pixel Quest";
            case DEMO_CAMERA: return "Snapcam";
            default: return null;
        }
    }

    public static int demoAppIcon(String pkg) {
        switch (pkg) {
            case DEMO_VIDEO: return R.drawable.ic_activity;
            case DEMO_CHAT: return R.drawable.ic_bell;
            case DEMO_MUSIC: return R.drawable.ic_clock;
            case DEMO_BROWSER: return R.drawable.ic_home;
            case DEMO_MAPS: return R.drawable.ic_share;
            case DEMO_GAME: return R.drawable.ic_shield;
            case DEMO_CAMERA: return R.drawable.ic_bolt;
            default: return 0;
        }
    }

    /**
     * Synthetic usage events aligned with the daily demo battery profile: screen-on sessions
     * through the day and evening, background music off-screen, navigation with a foreground
     * service, and charging windows left without app activity.
     */
    public static List<UsageMath.Event> usageEvents(long now) {
        List<UsageMath.Event> out = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.DAY_OF_YEAR, -8);
        for (int d = 0; d <= 8; d++) {
            dayEvents(out, cal.getTimeInMillis(), now);
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    private static void dayEvents(List<UsageMath.Event> out, long day, long now) {
        final String act = "MainActivity";
        // Overnight music ends in the morning; the next start is queued at the end of the day.
        at(out, day, 390, UsageMath.EV_FGS_STOP, DEMO_MUSIC, "PlaybackService", now);

        session(out, day, now, 480, 495, DEMO_BROWSER, act);   // 08:00–08:15
        session(out, day, now, 500, 515, DEMO_BROWSER, act);   // 08:20–08:35

        at(out, day, 520, UsageMath.EV_SCREEN_OFF, null, null, now);
        at(out, day, 520, UsageMath.EV_FGS_START, DEMO_MUSIC, "PlaybackService", now);

        session(out, day, now, 555, 570, DEMO_CHAT, act);      // 09:15–09:25

        at(out, day, 600, UsageMath.EV_SCREEN_ON, null, null, now);
        at(out, day, 600, UsageMath.EV_FGS_STOP, DEMO_MUSIC, "PlaybackService", now);
        at(out, day, 600, UsageMath.EV_FOREGROUND, DEMO_VIDEO, act, now);
        at(out, day, 665, UsageMath.EV_BACKGROUND, DEMO_VIDEO, act, now);
        at(out, day, 665, UsageMath.EV_SCREEN_OFF, null, null, now);

        session(out, day, now, 720, 765, DEMO_BROWSER, act);   // 12:00–12:45

        at(out, day, 780, UsageMath.EV_SCREEN_ON, null, null, now);
        at(out, day, 780, UsageMath.EV_FGS_START, DEMO_MAPS, "NavService", now);
        at(out, day, 780, UsageMath.EV_FOREGROUND, DEMO_MAPS, act, now);
        at(out, day, 855, UsageMath.EV_BACKGROUND, DEMO_MAPS, act, now);
        at(out, day, 855, UsageMath.EV_FGS_STOP, DEMO_MAPS, "NavService", now);
        at(out, day, 855, UsageMath.EV_SCREEN_OFF, null, null, now);

        session(out, day, now, 870, 945, DEMO_GAME, act);      // 14:30–15:45
        session(out, day, now, 960, 966, DEMO_CAMERA, act);    // 16:00–16:06
        session(out, day, now, 972, 974, DEMO_CAMERA, act);    // 16:12–16:14
        session(out, day, now, 1000, 1015, DEMO_CHAT, act);    // 16:40–16:55
        session(out, day, now, 1030, 1050, DEMO_BROWSER, act); // 17:10–17:30

        // 18:00–19:00 is the evening charge, so nothing runs on screen.
        at(out, day, 1155, UsageMath.EV_SCREEN_ON, null, null, now);
        at(out, day, 1155, UsageMath.EV_FOREGROUND, DEMO_CHAT, act, now);
        at(out, day, 1180, UsageMath.EV_BACKGROUND, DEMO_CHAT, act, now);
        at(out, day, 1180, UsageMath.EV_FOREGROUND, DEMO_VIDEO, act, now);
        at(out, day, 1245, UsageMath.EV_BACKGROUND, DEMO_VIDEO, act, now);
        at(out, day, 1245, UsageMath.EV_SCREEN_OFF, null, null, now);

        session(out, day, now, 1260, 1300, DEMO_GAME, act);    // 21:00–21:40
        session(out, day, now, 1310, 1325, DEMO_BROWSER, act); // 21:50–22:05
        session(out, day, now, 1330, 1350, DEMO_CAMERA, act);  // 22:10–22:30

        at(out, day, 1350, UsageMath.EV_SCREEN_OFF, null, null, now);
        at(out, day, 1350, UsageMath.EV_FGS_START, DEMO_MUSIC, "PlaybackService", now);
    }

    private static void session(List<UsageMath.Event> out, long day, long now, int startMin, int endMin, String pkg, String act) {
        at(out, day, startMin, UsageMath.EV_SCREEN_ON, null, null, now);
        at(out, day, startMin, UsageMath.EV_FOREGROUND, pkg, act, now);
        at(out, day, endMin, UsageMath.EV_BACKGROUND, pkg, act, now);
        at(out, day, endMin, UsageMath.EV_SCREEN_OFF, null, null, now);
    }

    private static void at(List<UsageMath.Event> out, long day, int minute, int type, String pkg, String cls, long now) {
        long ts = day + minute * 60_000L;
        if (ts <= now) out.add(new UsageMath.Event(ts, type, pkg, cls));
    }
}