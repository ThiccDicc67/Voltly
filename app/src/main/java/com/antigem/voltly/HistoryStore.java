package com.antigem.voltly;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local-only SQLite history: thirty days of readings plus every previous battery
 * battery session with its per-app drain estimates. Never uploaded anywhere.
 */
public final class HistoryStore {
    public static final long RETENTION_MS = 30L * 24 * 60 * 60 * 1000;
    private static final int DB_VERSION = 2;
    private static volatile HistoryStore instance;
    private final Context app;
    private final Db helper;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public static final class Sample {
        public long ts;
        public int level;
        public float tempC, powerW;
        public int currentMa, status, plugged, voltageMv;
        public boolean charging() { return status == 2; }
    }

    private static final class Db extends SQLiteOpenHelper {
        Db(Context c) { super(c, "voltly_history.db", null, DB_VERSION); }

        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE samples (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, " +
                    "level INTEGER, temp REAL, power REAL, current INTEGER, status INTEGER, plugged INTEGER, voltage INTEGER)");
            db.execSQL("CREATE INDEX idx_samples_ts ON samples(ts)");
            createSessionTables(db);
        }

        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            // v1 → v2: keep the readings the user already recorded, add session history tables.
            if (oldVersion < 2) createSessionTables(db);
        }
    }

    private static void createSessionTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sessions (start_ts INTEGER PRIMARY KEY, end_ts INTEGER NOT NULL, " +
                "start_level INTEGER NOT NULL, end_level INTEGER NOT NULL, ongoing INTEGER NOT NULL DEFAULT 0, " +
                "avg_power REAL NOT NULL DEFAULT -1, on_rate REAL NOT NULL DEFAULT -1, off_rate REAL NOT NULL DEFAULT -1, " +
                "avg_rate REAL NOT NULL DEFAULT -1, tracked_ms INTEGER NOT NULL DEFAULT 0, screen_on_ms INTEGER NOT NULL DEFAULT 0, " +
                "screen_off_ms INTEGER NOT NULL DEFAULT 0, apps_synced INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS session_apps (start_ts INTEGER NOT NULL, pkg TEXT NOT NULL, label TEXT, " +
                "used_pct REAL NOT NULL DEFAULT 0, used_on_pct REAL NOT NULL DEFAULT 0, used_off_pct REAL NOT NULL DEFAULT 0, " +
                "screen_ms INTEGER NOT NULL DEFAULT 0, active_on_ms INTEGER NOT NULL DEFAULT 0, active_off_ms INTEGER NOT NULL DEFAULT 0, " +
                "fgs_ms INTEGER NOT NULL DEFAULT 0, launches INTEGER NOT NULL DEFAULT 0, last_fg_ts INTEGER NOT NULL DEFAULT 0, " +
                "sampled_on_ms INTEGER NOT NULL DEFAULT 0, sampled_off_ms INTEGER NOT NULL DEFAULT 0, " +
                "rate_on REAL NOT NULL DEFAULT -1, rate_off REAL NOT NULL DEFAULT -1, rate_avg REAL NOT NULL DEFAULT -1, " +
                "PRIMARY KEY (start_ts, pkg))");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_session_apps_start ON session_apps(start_ts)");
    }

    private HistoryStore(Context c) {
        app = c.getApplicationContext();
        helper = new Db(app);
    }

    public static HistoryStore get(Context c) {
        if (instance == null) {
            synchronized (HistoryStore.class) {
                if (instance == null) instance = new HistoryStore(c);
            }
        }
        return instance;
    }

    /** Logs when something changed or enough time has passed. Throttled and asynchronous. */
    public void maybeLog(Context ctx, BatterySnapshot s, boolean fromService) {
        Prefs prefs = new Prefs(ctx);
        if (!prefs.recordHistory() || prefs.demoHistory()) return;
        long last = prefs.lastLogAt();
        int level = s.percent(), status = s.status;
        long now = s.timestamp;
        if (last > 0) {
            long dt = now - last;
            if (dt < 10_000L) return;
            boolean changed = level != prefs.lastLogLevel() || status != prefs.lastLogStatus();
            long minGap = fromService ? 5L * 60_000L : 2L * 60_000L;
            if (!changed && dt < minGap) return;
        }
        prefs.setLastLog(now, level, status);
        final Sample sample = fromSnapshot(s);
        io.execute(() -> {
            try {
                SQLiteDatabase db = helper.getWritableDatabase();
                ContentValues v = new ContentValues();
                v.put("ts", sample.ts); v.put("level", sample.level); v.put("temp", sample.tempC);
                v.put("power", sample.powerW); v.put("current", sample.currentMa);
                v.put("status", sample.status); v.put("plugged", sample.plugged); v.put("voltage", sample.voltageMv);
                db.insert("samples", null, v);
                db.delete("samples", "ts < ?", new String[]{String.valueOf(sample.ts - RETENTION_MS)});
            } catch (Exception ignored) { }
            try { refreshSessionsLocked(); } catch (Exception ignored) { }
        });
    }

    private static Sample fromSnapshot(BatterySnapshot s) {
        Sample x = new Sample();
        x.ts = s.timestamp; x.level = s.percent();
        x.tempC = s.hasTemp() ? s.tempC : -999f;
        x.powerW = Float.isNaN(s.powerW()) ? -1f : s.powerW();
        x.currentMa = s.hasCurrent() ? Math.round(s.currentMa()) : -1;
        x.status = s.status; x.plugged = s.plugged; x.voltageMv = s.voltageMv;
        return x;
    }

    public void insertAsync(Sample x) {
        io.execute(() -> {
            try {
                SQLiteDatabase db = helper.getWritableDatabase();
                ContentValues v = new ContentValues();
                v.put("ts", x.ts); v.put("level", x.level); v.put("temp", x.tempC);
                v.put("power", x.powerW); v.put("current", x.currentMa);
                v.put("status", x.status); v.put("plugged", x.plugged); v.put("voltage", x.voltageMv);
                db.insert("samples", null, v);
            } catch (Exception ignored) { }
            try { refreshSessionsLocked(); } catch (Exception ignored) { }
        });
    }

    /** Current Apps tracking period; a qualifying charge is a rise greater than 10 percentage points. */
    public long currentSessionStart(long now) {
        List<Sample> samples = querySince(now - RETENTION_MS);
        return SessionMath.currentSessionStart(samples, now);
    }

    /** Blocking query — call from a background thread. */
    public List<Sample> querySince(long since) {
        List<Sample> out = new ArrayList<>();
        Cursor c = null;
        try {
            SQLiteDatabase db = helper.getReadableDatabase();
            c = db.query("samples", new String[]{"ts", "level", "temp", "power", "current", "status", "plugged", "voltage"},
                    "ts >= ?", new String[]{String.valueOf(since)}, null, null, "ts ASC", "50000");
            while (c.moveToNext()) {
                Sample x = new Sample();
                x.ts = c.getLong(0); x.level = c.getInt(1); x.tempC = c.getFloat(2); x.powerW = c.getFloat(3);
                x.currentMa = c.getInt(4); x.status = c.getInt(5); x.plugged = c.getInt(6); x.voltageMv = c.getInt(7);
                out.add(x);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) { }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Previous sessions + per-app drain history
    // ------------------------------------------------------------------

    /**
     * Rebuilds saved sessions from the recorded readings and, when Usage access is granted,
     * computes each session's per-app drain with the same UsageMath engine as the Apps tab.
     * Synchronous; call from a background thread (maybeLog also runs it automatically).
     */
    public void refreshSessionsSync() {
        try { refreshSessionsLocked(); } catch (Exception ignored) { }
    }

    private synchronized void refreshSessionsLocked() {
        SQLiteDatabase db = helper.getWritableDatabase();
        long now = System.currentTimeMillis();
        long cutoff = now - RETENTION_MS;
        db.delete("samples", "ts < ?", new String[]{String.valueOf(cutoff)});
        db.delete("sessions", "start_ts < ?", new String[]{String.valueOf(cutoff)});
        db.delete("session_apps", "start_ts < ?", new String[]{String.valueOf(cutoff)});
        List<Sample> samples = queryAllLocked(db);
        List<SessionMath.Record> derived = SessionMath.sessions(samples, now);
        boolean hasAccess = UsageCollector.hasUsageAccess(app);

        // start_ts -> [end_ts, apps_synced, ongoing, start_level, end_level]
        Map<Long, long[]> state = new HashMap<>();
        try (Cursor c = db.query("sessions", new String[]{"start_ts", "end_ts", "apps_synced", "ongoing", "start_level", "end_level"},
                null, null, null, null, null)) {
            while (c.moveToNext()) {
                state.put(c.getLong(0), new long[]{c.getLong(1), c.getLong(2), c.getLong(3), c.getLong(4), c.getLong(5)});
            }
        } catch (Exception ignored) { }

        Set<Long> valid = new HashSet<>();
        Map<String, UsageCollector.AppMeta> metaCache = new HashMap<>();
        for (SessionMath.Record r : derived) {
            valid.add(r.startTs);
            long[] ex = state.get(r.startTs);
            boolean need = ex == null
                    || ex[0] != r.endTs
                    || ex[2] != (r.ongoing ? 1 : 0)
                    || ex[3] != r.startLevel
                    || ex[4] != r.endLevel
                    || (ex[1] == 0 && hasAccess);
            if (!need) continue;

            if (hasAccess) {
                List<UsageMath.Event> events = UsageCollector.readEvents(app, r.startTs, r.endTs);
                UsageMath.Result res = UsageMath.analyze(r.startTs, r.endTs, events, samples);
                Map<String, String> labels = new HashMap<>();
                for (UsageMath.AppUse u : res.apps) {
                    UsageCollector.AppMeta m = metaCache.get(u.pkg);
                    if (m == null) {
                        m = UsageCollector.resolveMeta(app.getPackageManager(), u.pkg);
                        metaCache.put(u.pkg, m);
                    }
                    labels.put(u.pkg, m != null && m.label != null ? m.label : UsageLabels.labelFor(u.pkg));
                }
                SessionMath.applyResult(r, res, labels);
            } else {
                r.onRate = Float.NaN;
                r.offRate = Float.NaN;
                r.avgRate = Float.NaN;
                r.trackedMs = 0L;
                r.screenOnMs = 0L;
                r.screenOffMs = 0L;
                r.apps.clear();
                r.labels.clear();
            }
            writeSession(db, r, hasAccess ? 1 : 0, now);
        }

        // Drop saved sessions that no longer come from the retained readings (pruned or cleared).
        for (Long old : state.keySet()) {
            if (!valid.contains(old)) {
                db.delete("sessions", "start_ts=?", new String[]{String.valueOf(old)});
                db.delete("session_apps", "start_ts=?", new String[]{String.valueOf(old)});
            }
        }
    }

    private static List<Sample> queryAllLocked(SQLiteDatabase db) {
        List<Sample> out = new ArrayList<>();
        try (Cursor c = db.query("samples", new String[]{"ts", "level", "temp", "power", "current", "status", "plugged", "voltage"},
                null, null, null, null, "ts ASC", "50000")) {
            while (c.moveToNext()) {
                Sample x = new Sample();
                x.ts = c.getLong(0); x.level = c.getInt(1); x.tempC = c.getFloat(2); x.powerW = c.getFloat(3);
                x.currentMa = c.getInt(4); x.status = c.getInt(5); x.plugged = c.getInt(6); x.voltageMv = c.getInt(7);
                out.add(x);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static double dbFloat(float v) {
        return Float.isNaN(v) || Float.isInfinite(v) || v < 0f ? -1.0 : v;
    }

    private static float fromDbFloat(double v) {
        return v < 0.0 ? Float.NaN : (float) v;
    }

    private static void writeSession(SQLiteDatabase db, SessionMath.Record r, int appsSynced, long now) {
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("start_ts", r.startTs);
            v.put("end_ts", r.endTs);
            v.put("start_level", r.startLevel);
            v.put("end_level", r.endLevel);
            v.put("ongoing", r.ongoing ? 1 : 0);
            v.put("avg_power", dbFloat(r.avgPower));
            v.put("on_rate", dbFloat(r.onRate));
            v.put("off_rate", dbFloat(r.offRate));
            v.put("avg_rate", dbFloat(r.avgRate));
            v.put("tracked_ms", r.trackedMs);
            v.put("screen_on_ms", r.screenOnMs);
            v.put("screen_off_ms", r.screenOffMs);
            v.put("apps_synced", appsSynced);
            v.put("updated_at", now);
            db.insertWithOnConflict("sessions", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            db.delete("session_apps", "start_ts=?", new String[]{String.valueOf(r.startTs)});
            for (UsageMath.AppUse u : r.apps) {
                ContentValues av = new ContentValues();
                av.put("start_ts", r.startTs);
                av.put("pkg", u.pkg);
                av.put("label", r.labels.get(u.pkg));
                av.put("used_pct", u.usedPct);
                av.put("used_on_pct", u.usedOnPct);
                av.put("used_off_pct", u.usedOffPct);
                av.put("screen_ms", u.screenTimeMs);
                av.put("active_on_ms", u.activeOnMs);
                av.put("active_off_ms", u.activeOffMs);
                av.put("fgs_ms", u.foregroundServiceMs);
                av.put("launches", u.launches);
                av.put("last_fg_ts", u.lastForegroundTs);
                av.put("sampled_on_ms", u.sampledOnMs);
                av.put("sampled_off_ms", u.sampledOffMs);
                av.put("rate_on", dbFloat(u.rateOnPerHour));
                av.put("rate_off", dbFloat(u.rateOffPerHour));
                av.put("rate_avg", dbFloat(u.rateAvgPerHour));
                db.insert("session_apps", null, av);
            }
            db.setTransactionSuccessful();
        } catch (Exception ignored) {
        } finally {
            try { db.endTransaction(); } catch (Exception ignored) { }
        }
    }

    private static int ci(Cursor c, String name) {
        return c.getColumnIndexOrThrow(name);
    }

    /** Blocking load of saved sessions (newest first) with their per-app rows. Background thread only. */
    public synchronized List<SessionMath.Record> loadSessions() {
        List<SessionMath.Record> out = new ArrayList<>();
        try {
            SQLiteDatabase db = helper.getReadableDatabase();
            try (Cursor c = db.query("sessions", null, null, null, null, null, "start_ts DESC")) {
                while (c.moveToNext()) {
                    SessionMath.Record r = new SessionMath.Record();
                    r.startTs = c.getLong(ci(c, "start_ts"));
                    r.endTs = c.getLong(ci(c, "end_ts"));
                    r.startLevel = c.getInt(ci(c, "start_level"));
                    r.endLevel = c.getInt(ci(c, "end_level"));
                    r.ongoing = c.getInt(ci(c, "ongoing")) != 0;
                    r.avgPower = fromDbFloat(c.getDouble(ci(c, "avg_power")));
                    r.onRate = fromDbFloat(c.getDouble(ci(c, "on_rate")));
                    r.offRate = fromDbFloat(c.getDouble(ci(c, "off_rate")));
                    r.avgRate = fromDbFloat(c.getDouble(ci(c, "avg_rate")));
                    r.trackedMs = c.getLong(ci(c, "tracked_ms"));
                    r.screenOnMs = c.getLong(ci(c, "screen_on_ms"));
                    r.screenOffMs = c.getLong(ci(c, "screen_off_ms"));
                    loadSessionApps(db, r);
                    out.add(r);
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void loadSessionApps(SQLiteDatabase db, SessionMath.Record r) {
        try (Cursor c = db.query("session_apps", null, "start_ts=?", new String[]{String.valueOf(r.startTs)},
                null, null, "used_pct DESC")) {
            while (c.moveToNext()) {
                UsageMath.AppUse u = new UsageMath.AppUse();
                u.pkg = c.getString(ci(c, "pkg"));
                if (u.pkg == null) continue;
                u.usedPct = c.getDouble(ci(c, "used_pct"));
                u.usedOnPct = c.getDouble(ci(c, "used_on_pct"));
                u.usedOffPct = c.getDouble(ci(c, "used_off_pct"));
                u.screenTimeMs = c.getLong(ci(c, "screen_ms"));
                u.activeOnMs = c.getLong(ci(c, "active_on_ms"));
                u.activeOffMs = c.getLong(ci(c, "active_off_ms"));
                u.foregroundServiceMs = c.getLong(ci(c, "fgs_ms"));
                u.launches = c.getLong(ci(c, "launches"));
                u.lastForegroundTs = c.getLong(ci(c, "last_fg_ts"));
                u.sampledOnMs = c.getLong(ci(c, "sampled_on_ms"));
                u.sampledOffMs = c.getLong(ci(c, "sampled_off_ms"));
                u.rateOnPerHour = fromDbFloat(c.getDouble(ci(c, "rate_on")));
                u.rateOffPerHour = fromDbFloat(c.getDouble(ci(c, "rate_off")));
                u.rateAvgPerHour = fromDbFloat(c.getDouble(ci(c, "rate_avg")));
                r.apps.add(u);
                String lab = c.getString(ci(c, "label"));
                r.labels.put(u.pkg, lab != null && !lab.isEmpty() ? lab : UsageLabels.labelFor(u.pkg));
            }
        } catch (Exception ignored) { }
    }

    public void clearAsync(Runnable onMain) {
        io.execute(() -> {
            try {
                SQLiteDatabase db = helper.getWritableDatabase();
                db.beginTransaction();
                try {
                    db.delete("samples", null, null);
                    db.delete("session_apps", null, null);
                    db.delete("sessions", null, null);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            } catch (Exception ignored) { }
            if (onMain != null) main.post(onMain);
        });
    }

    // ------------------------------------------------------------------
    // CSV export
    // ------------------------------------------------------------------

    public interface ExportCallback { void onDone(boolean ok, int readings, int sessionRows); }

    /**
     * Writes the recorded readings to {@code readingsOut} and saved sessions with per-app
     * drain to {@code sessionsOut}. Both are plain CSV files in the app cache dir.
     */
    public void exportCsvAsync(File readingsOut, File sessionsOut, ExportCallback cb) {
        io.execute(() -> {
            int rows = 0, sessionRows = 0;
            boolean ok = false;
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(readingsOut), StandardCharsets.UTF_8))) {
                w.write("timestamp_iso,unix_ms,level_percent,temperature_c,power_w,current_ma,status,plugged,voltage_mv\n");
                SQLiteDatabase db = helper.getReadableDatabase();
                try (Cursor c = db.query("samples", new String[]{"ts", "level", "temp", "power", "current", "status", "plugged", "voltage"},
                        null, null, null, null, "ts ASC")) {
                    SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US);
                    while (c.moveToNext()) {
                        long ts = c.getLong(0);
                        w.write(String.format(Locale.US, "%s,%d,%d,%.2f,%.3f,%d,%d,%d,%d%n",
                                iso.format(new Date(ts)), ts, c.getInt(1), c.getFloat(2), c.getFloat(3),
                                c.getInt(4), c.getInt(5), c.getInt(6), c.getInt(7)));
                        rows++;
                    }
                }
                ok = true;
            } catch (Exception ignored) { }
            if (ok) {
                try {
                    sessionRows = writeSessionsCsv(sessionsOut);
                } catch (Exception ignored) { ok = false; }
            }
            final boolean success = ok;
            final int count = rows, sCount = sessionRows;
            main.post(() -> cb.onDone(success, count, sCount));
        });
    }

    private synchronized int writeSessionsCsv(File out) throws Exception {
        int rows = 0;
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US);
        SQLiteDatabase db = helper.getReadableDatabase();
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8))) {
            w.write("session_start_iso,session_start_ts,session_end_iso,session_end_ts,duration_min,ongoing,start_level,end_level,drop_percent," +
                    "avg_power_w,screen_on_rate_pct_h,screen_off_rate_pct_h,avg_rate_pct_h," +
                    "app_package,app_label,app_used_percent,app_used_on_percent,app_used_off_percent," +
                    "app_screen_time_ms,app_active_on_ms,app_active_off_ms,app_fgs_ms,app_launches," +
                    "app_rate_on_pct_h,app_rate_off_pct_h,app_rate_avg_pct_h\n");
            try (Cursor c = db.query("sessions", null, null, null, null, null, "start_ts DESC")) {
                while (c.moveToNext()) {
                    long startTs = c.getLong(ci(c, "start_ts"));
                    long endTs = c.getLong(ci(c, "end_ts"));
                    int startLevel = c.getInt(ci(c, "start_level"));
                    int endLevel = c.getInt(ci(c, "end_level"));
                    boolean ongoing = c.getInt(ci(c, "ongoing")) != 0;
                    double durationMin = Math.max(0L, endTs - startTs) / 60000.0;
                    String prefix = String.format(Locale.US, "%s,%d,%s,%d,%.1f,%d,%d,%d,%d,%s,%s,%s,%s",
                            iso.format(new Date(startTs)), startTs, iso.format(new Date(endTs)), endTs, durationMin,
                            ongoing ? 1 : 0, startLevel, endLevel, Math.max(0, startLevel - endLevel),
                            csvNum(c.getDouble(ci(c, "avg_power"))), csvRate(c.getDouble(ci(c, "on_rate"))),
                            csvRate(c.getDouble(ci(c, "off_rate"))), csvRate(c.getDouble(ci(c, "avg_rate"))));
                    boolean any = false;
                    try (Cursor a = db.query("session_apps", null, "start_ts=?", new String[]{String.valueOf(startTs)},
                            null, null, "used_pct DESC")) {
                        while (a.moveToNext()) {
                            any = true;
                            w.write(prefix + "," + csv(a.getString(ci(a, "pkg"))) + "," + csv(a.getString(ci(a, "label"))) + ","
                                    + String.format(Locale.US, "%.3f,%.3f,%.3f", a.getDouble(ci(a, "used_pct")),
                                    a.getDouble(ci(a, "used_on_pct")), a.getDouble(ci(a, "used_off_pct"))) + ","
                                    + a.getLong(ci(a, "screen_ms")) + "," + a.getLong(ci(a, "active_on_ms")) + ","
                                    + a.getLong(ci(a, "active_off_ms")) + "," + a.getLong(ci(a, "fgs_ms")) + ","
                                    + a.getLong(ci(a, "launches")) + ","
                                    + csvRate(a.getDouble(ci(a, "rate_on"))) + "," + csvRate(a.getDouble(ci(a, "rate_off"))) + ","
                                    + csvRate(a.getDouble(ci(a, "rate_avg"))) + "\n");
                            rows++;
                        }
                    }
                    if (!any) {
                        w.write(prefix + ",,,,,,,,,,,,,\n");
                        rows++;
                    }
                }
            }
        }
        return rows;
    }

    private static String csvNum(double v) {
        if (Double.isNaN(v) || v < 0) return "";
        return String.format(Locale.US, "%.2f", v);
    }

    private static String csvRate(double v) {
        if (Double.isNaN(v) || v < 0) return "";
        return String.format(Locale.US, "%.2f", v);
    }

    private static String csv(String s) {
        if (s == null) return "";
        boolean quote = s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0;
        if (!quote) return s;
        return '"' + s.replace("\"", "\"\"") + '"';
    }
}