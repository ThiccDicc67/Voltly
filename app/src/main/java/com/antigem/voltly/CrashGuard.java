package com.antigem.voltly;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Local-only crash capture. If anything in Voltly throws, the stack trace is saved on the device
 * (never uploaded or shared automatically) and offered on the next launch of the same version,
 * where the user can copy or share it. Installing an update discards reports from older versions.
 */
public final class CrashGuard {
    private static final String PREFS = "voltly_crash";
    private static final String KEY_REPORT = "last_report";
    private static final String KEY_VERSION = "last_version";

    private static volatile boolean installed = false;
    private static volatile boolean handling = false;

    private CrashGuard() {}

    public static void install(Context context) {
        if (installed) return;
        installed = true;
        // Called from Application.attachBaseContext, where getApplicationContext() is still null,
        // so keep whatever real context we were given.
        Context resolved = context.getApplicationContext();
        final Context app = resolved != null ? resolved : context;
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            if (!handling) {
                handling = true;
                try { record(app, thread, error); } catch (Throwable ignored) { }
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    /** Saves a report and returns the full text. Safe to call from the crash handler. */
    public static String record(Context context, Thread thread, Throwable error) {
        String report = format(thread, error);
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        try {
            SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit()
                    .putString(KEY_REPORT, report)
                    .putInt(KEY_VERSION, BuildInfo.VERSION_CODE)
                    .commit();
        } catch (Throwable ignored) { }
        // DEBUG: mirror the report to a cache file so the probe provider can serve it.
        try (java.io.FileOutputStream fo = new java.io.FileOutputStream(
                new java.io.File(app.getCacheDir(), "crash.txt"))) {
            fo.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Throwable ignored) { }
        return report;
    }

    private static String format(Thread thread, Throwable error) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("Voltly crash report");
        pw.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL
                + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("App: " + BuildInfo.VERSION_NAME + " (" + BuildInfo.VERSION_CODE + ")");
        pw.println("Thread: " + thread.getName());
        pw.println();
        error.printStackTrace(pw);
        pw.flush();
        return sw.toString();
    }

    /** Copies a report to the clipboard in response to an explicit user action. */
    public static boolean copyToClipboard(Context context, String report) {
        try {
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("Voltly crash report", report));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Returns the saved crash report for this app version, or null when the last run was clean or
     * the report belongs to an older version (an update may already have fixed the problem).
     */
    public static String pending(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (sp.getInt(KEY_VERSION, -1) != BuildInfo.VERSION_CODE) {
                if (sp.contains(KEY_REPORT)) {
                    sp.edit().remove(KEY_REPORT).remove(KEY_VERSION).apply();
                }
                return null;
            }
            String report = sp.getString(KEY_REPORT, null);
            return report == null || report.trim().isEmpty() ? null : report;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clear(Context context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_REPORT).remove(KEY_VERSION).commit();
        } catch (Throwable ignored) { }
    }
}