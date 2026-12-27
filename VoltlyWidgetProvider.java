package com.antigem.voltly;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Home-screen widget: battery level, power and a one-line estimate. */
public class VoltlyWidgetProvider extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        BatterySnapshot s = BatteryReader.read(context);
        for (int id : ids) update(context, manager, id, s);
    }

    public static void updateAll(Context context, BatterySnapshot s) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, VoltlyWidgetProvider.class));
            for (int id : ids) update(context, manager, id, s);
        } catch (Exception ignored) { }
    }

    private static void update(Context c, AppWidgetManager manager, int id, BatterySnapshot s) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_voltly);
        rv.setTextViewText(R.id.widget_level, s.percent() + "%");
        rv.setProgressBar(R.id.widget_bar, 100, s.percent(), false);

        String status;
        if (s.isCharging()) status = "Charging";
        else if (s.isFull()) status = "Full";
        else if (s.isPlugged()) status = "Plugged in";
        else status = "On battery";
        rv.setTextViewText(R.id.widget_status, status);

        float w = s.powerW();
        rv.setTextViewText(R.id.widget_power, Float.isNaN(w) ? "—" : (s.isCharging() ? "↑ " : (s.isDischarging() ? "↓ " : "")) + Ui.fmtPowerShort(w));

        String eta;
        if (s.isFull()) eta = "Ready to go";
        else if (s.isCharging()) eta = s.remainingMs > 0 ? "Full in " + Ui.fmtDuration(s.remainingMs) : s.chargingSpeedLabel();
        else if (s.isDischarging()) eta = s.remainingMs > 0 ? Ui.fmtDuration(s.remainingMs) + " left" : s.tempStatus() + " temperature";
        else eta = s.chargingSpeedLabel();
        rv.setTextViewText(R.id.widget_eta, eta);

        Intent open = new Intent(c, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 20, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root, pi);
        manager.updateAppWidget(id, rv);
    }
}