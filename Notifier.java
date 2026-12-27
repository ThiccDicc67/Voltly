package com.antigem.voltly;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;

/** Notification channels, the quiet live-monitor notification and one-shot battery alerts. */
public final class Notifier {
    public static final String CHANNEL_MONITOR = "voltly_monitor";
    public static final String CHANNEL_ALERTS = "voltly_alerts";
    public static final int MONITOR_ID = 1001;
    public static final int ALERT_CHARGE = 2001;
    public static final int ALERT_LOW = 2002;
    public static final int ALERT_TEMP = 2003;
    public static final int ALERT_TEST = 2004;

    private Notifier() {}

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel monitor = new NotificationChannel(CHANNEL_MONITOR, "Live battery monitor",
                NotificationManager.IMPORTANCE_LOW);
        monitor.setDescription("A quiet, ongoing notification with live battery level and charging power.");
        monitor.setShowBadge(false);
        monitor.setSound(null, null);
        monitor.enableVibration(false);
        nm.createNotificationChannel(monitor);

        NotificationChannel alerts = new NotificationChannel(CHANNEL_ALERTS, "Battery alerts",
                NotificationManager.IMPORTANCE_HIGH);
        alerts.setDescription("Charge limit reached, low battery and high temperature alerts.");
        alerts.enableVibration(true);
        alerts.setVibrationPattern(new long[]{0, 260, 140, 260});
        alerts.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alerts);
    }

    public static boolean canNotify(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        }
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return true;
            if (!nm.areNotificationsEnabled()) return false;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel alerts = nm.getNotificationChannel(CHANNEL_ALERTS);
                if (alerts != null && alerts.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
            }
            return true;
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean hasPermission(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 10, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int accent(Context c) {
        return Palette.accent(new Prefs(c).accent()).c1;
    }

    public static Notification buildMonitor(Context c, BatterySnapshot s) {
        ensureChannels(c);
        String title = "Voltly • " + s.percent() + "%";
        String text;
        String sub;
        float w = s.powerW();
        if (s.isFull()) {
            text = "Fully charged — unplug when you're ready";
            sub = "Tap to open";
        } else if (s.isCharging()) {
            text = "Charging" + (Float.isNaN(w) ? "" : " at " + Ui.fmtPowerShort(w));
            sub = s.remainingMs > 0 ? "Full in " + Ui.fmtDuration(s.remainingMs) : "Tap to open Voltly";
        } else if (s.isPlugged()) {
            text = s.statusLabel();
            sub = "Tap to open Voltly";
        } else {
            text = "On battery" + (Float.isNaN(w) ? "" : " • " + Ui.fmtPowerShort(w) + " draw");
            sub = (s.remainingMs > 0 ? Ui.fmtDuration(s.remainingMs) + " left • " : "") + "Tap to open";
        }

        Intent stop = new Intent(c, MonitorService.class).setAction(MonitorService.ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(c, 11, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action stopAction = new Notification.Action.Builder(
                Icon.createWithResource(c, R.drawable.ic_close), "Stop", stopPi).build();

        Notification.Builder b = new Notification.Builder(c, CHANNEL_MONITOR)
                .setSmallIcon(R.drawable.ic_bolt)
                .setColor(accent(c))
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(sub)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c))
                .setProgress(100, s.percent(), false)
                .addAction(stopAction);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    public static void updateMonitor(Context c, BatterySnapshot s) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(MONITOR_ID, buildMonitor(c, s));
        } catch (Exception ignored) { }
    }

    public static void cancelMonitor(Context c) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) nm.cancel(MONITOR_ID);
        } catch (Exception ignored) { }
    }

    private static boolean alert(Context c, int id, String title, String text) {
        if (!canNotify(c)) return false;
        ensureChannels(c);
        Notification.Builder b = new Notification.Builder(c, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_bolt)
                .setColor(accent(c))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c))
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true);
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return false;
            nm.notify(id, b.build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean alertCharge(Context c, int level, int target) {
        return alert(c, ALERT_CHARGE, "Charge limit reached — " + level + "%",
                "You set a " + target + "% target. Unplug when you're ready to protect long-term battery health.");
    }

    public static boolean alertLow(Context c, int level, int threshold) {
        return alert(c, ALERT_LOW, "Battery low — " + level + "%",
                "Your battery dropped to " + level + "% (alert set at " + threshold + "%). Plug in soon or turn on Battery Saver.");
    }

    public static boolean alertTemp(Context c, float tempC, boolean fahrenheit, int threshold) {
        return alert(c, ALERT_TEMP, "Battery is running hot",
                (fahrenheit ? "The battery reached " + Ui.fmtTemp(tempC, true) : "The battery reached " + Ui.fmtTemp(tempC, false))
                        + ", above your " + (fahrenheit ? Math.round(threshold * 9f / 5f + 32f) + "°F" : threshold + "°C") + " limit. Unplug and let it cool down.");
    }

    public static void sendTestAlert(Context c) {
        alert(c, ALERT_TEST, "Test alert — alerts are working",
                "You'll get a nudge at your charge limit, when the battery runs low, and if it gets too hot. This is only a test.");
    }
}