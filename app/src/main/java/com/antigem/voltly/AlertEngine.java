package com.antigem.voltly;

import android.content.Context;

/**
 * Evaluates the one-shot alert rules. Called by the foreground Activity and by the MonitorService,
 * so alerts work whenever Voltly is open and, with the background monitor on, while it is closed.
 */
public final class AlertEngine {
    private AlertEngine() {}

    public static void evaluate(Context c, Prefs prefs, BatterySnapshot s) {
        if (c == null || prefs == null || s == null) return;
        // Rules are still evaluated (so latches re-arm) while notifications are blocked, but an
        // alert is only latched as fired once it has actually been posted. That way enabling
        // notifications later still delivers an alert for an event that is still in progress.
        final boolean can = Notifier.canNotify(c);

        // 1) Charge limit reached (fires once while plugged in, re-arms after unplugging or lowering level).
        if (prefs.alertCharge()) {
            int limit = prefs.chargeLimit();
            if (s.isPlugged() && s.percent() >= limit) {
                if (!prefs.chargeFired() && can && Notifier.alertCharge(c, s.percent(), limit)) prefs.setChargeFired(true);
            } else if (!s.isPlugged() || s.percent() < limit - 3) {
                prefs.setChargeFired(false);
            }
        } else {
            prefs.setChargeFired(false);
        }

        // 2) Low battery while unplugged.
        if (prefs.alertLow()) {
            int limit = prefs.lowLimit();
            if (!s.isPlugged() && !s.isCharging() && s.percent() <= limit) {
                if (!prefs.lowFired() && can && Notifier.alertLow(c, s.percent(), limit)) prefs.setLowFired(true);
            } else if (s.isPlugged() || s.percent() > limit + 3) {
                prefs.setLowFired(false);
            }
        } else {
            prefs.setLowFired(false);
        }

        // 3) High temperature guard.
        if (prefs.alertTemp() && s.hasTemp()) {
            int limit = prefs.tempLimit();
            if (s.tempC >= limit) {
                if (!prefs.tempFired() && can && Notifier.alertTemp(c, s.tempC, prefs.fahrenheit(), limit)) prefs.setTempFired(true);
            } else if (s.tempC < limit - 2f) {
                prefs.setTempFired(false);
            }
        } else if (!s.hasTemp() || !prefs.alertTemp()) {
            prefs.setTempFired(false);
        }
    }
}