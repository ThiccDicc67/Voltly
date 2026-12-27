package com.antigem.voltly;

import android.app.Notification;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;

/** Foreground service that keeps live stats fresh, logs history and evaluates alert rules. */
public class MonitorService extends Service {
    public static final String ACTION_STOP = "com.antigem.voltly.action.STOP";
    public static final String ACTION_TEST = "com.antigem.voltly.action.TEST";
    public static final String ACTION_REFRESH = "com.antigem.voltly.action.REFRESH";

    private Prefs prefs;
    private boolean registered = false;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) return;
            BatteryManager bm = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
            handle(BatteryReader.fromIntent(MonitorService.this, intent, bm, System.currentTimeMillis()), false);
        }
    };

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, MonitorService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, MonitorService.class)); } catch (Exception ignored) { }
        Notifier.cancelMonitor(c);
    }

    public static void test(Context c) {
        try { c.startService(new Intent(c, MonitorService.class).setAction(ACTION_TEST)); } catch (Exception e) { Notifier.sendTestAlert(c); }
    }

    public static void refresh(Context c) {
        try { c.startService(new Intent(c, MonitorService.class).setAction(ACTION_REFRESH)); } catch (Exception ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        Notifier.ensureChannels(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        prefs = new Prefs(this);
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            prefs.setMonitor(false);
            Notifier.cancelMonitor(this);
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!prefs.monitor()) {
            // Defensive: never linger as a foreground service the user did not ask for.
            Notifier.cancelMonitor(this);
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        BatterySnapshot s = BatteryReader.read(this);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notifier.MONITOR_ID, Notifier.buildMonitor(this, s),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(Notifier.MONITOR_ID, Notifier.buildMonitor(this, s));
            }
        } catch (Exception e) {
            // If Android refuses the foreground service, don't leave the UI claiming it is on.
            prefs.setMonitor(false);
            Notifier.cancelMonitor(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!registered) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(batteryReceiver, filter);
            registered = true;
        }
        handle(s, true);
        if (ACTION_TEST.equals(action)) Notifier.sendTestAlert(this);
        return START_STICKY;
    }

    private void handle(BatterySnapshot s, boolean force) {
        if (s == null) return;
        if (prefs.monitor()) Notifier.updateMonitor(this, s);
        HistoryStore.get(this).maybeLog(this, s, true);

        long now = System.currentTimeMillis();
        if (force || now - prefs.lastWidgetAt() > 45_000L) {
            prefs.setLastWidgetAt(now);
            VoltlyWidgetProvider.updateAll(this, s);
        }

        AlertEngine.evaluate(this, prefs, s);
    }

    @SuppressWarnings("deprecation")
    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
    }

    @Override public void onDestroy() {
        if (registered) {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) { }
            registered = false;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}