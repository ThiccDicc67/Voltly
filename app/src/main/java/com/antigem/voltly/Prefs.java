package com.antigem.voltly;

import android.content.Context;
import android.content.SharedPreferences;

/** All persistent user settings live here. Nothing ever leaves the device. */
public final class Prefs {
    private static final String FILE = "voltly_prefs";
    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String theme() { return sp.getString("theme", "dark"); }
    public void setTheme(String value) { sp.edit().putString("theme", value).apply(); }

    public String accent() { return sp.getString("accent", "lime"); }
    public void setAccent(String value) { sp.edit().putString("accent", value).apply(); }

    public boolean fahrenheit() { return "f".equals(sp.getString("temp_unit", "c")); }
    public void setFahrenheit(boolean value) { sp.edit().putString("temp_unit", value ? "f" : "c").apply(); }

    public boolean monitor() { return sp.getBoolean("monitor", false); }
    public void setMonitor(boolean value) { sp.edit().putBoolean("monitor", value).apply(); }

    public boolean recordHistory() { return sp.getBoolean("record_history", true); }
    public void setRecordHistory(boolean value) { sp.edit().putBoolean("record_history", value).apply(); }

    public boolean demoHistory() { return sp.getBoolean("demo_history", false); }
    public void setDemoHistory(boolean value) { sp.edit().putBoolean("demo_history", value).apply(); }

    public boolean alertCharge() { return sp.getBoolean("alert_charge", true); }
    public void setAlertCharge(boolean value) { sp.edit().putBoolean("alert_charge", value).apply(); }

    public int chargeLimit() { return sp.getInt("charge_limit", 80); }
    public void setChargeLimit(int value) { sp.edit().putInt("charge_limit", value).apply(); }

    public boolean alertLow() { return sp.getBoolean("alert_low", true); }
    public void setAlertLow(boolean value) { sp.edit().putBoolean("alert_low", value).apply(); }

    public int lowLimit() { return sp.getInt("low_limit", 15); }
    public void setLowLimit(int value) { sp.edit().putInt("low_limit", value).apply(); }

    public boolean alertTemp() { return sp.getBoolean("alert_temp", true); }
    public void setAlertTemp(boolean value) { sp.edit().putBoolean("alert_temp", value).apply(); }

    public int tempLimit() { return sp.getInt("temp_limit", 45); }
    public void setTempLimit(int value) { sp.edit().putInt("temp_limit", value).apply(); }

    // Battery hardware overrides (0 = automatic).
    public int designCapacityMah() { return sp.getInt("design_capacity_mah", 0); }
    public void setDesignCapacityMah(int value) {
        int v = value <= 0 ? 0 : Math.max(500, Math.min(30000, value));
        sp.edit().putInt("design_capacity_mah", v).apply();
    }

    /** 0 = automatic, 1 = single cell, 2 = dual-cell series (2S). */
    public int cellsOverride() { return sp.getInt("cells_override", 0); }
    public void setCellsOverride(int value) {
        sp.edit().putInt("cells_override", value == 1 || value == 2 ? value : 0).apply();
    }

    // One-shot alert latches so an alert fires once per event.
    public boolean chargeFired() { return sp.getBoolean("charge_fired", false); }
    public void setChargeFired(boolean value) { sp.edit().putBoolean("charge_fired", value).apply(); }
    public boolean lowFired() { return sp.getBoolean("low_fired", false); }
    public void setLowFired(boolean value) { sp.edit().putBoolean("low_fired", value).apply(); }
    public boolean tempFired() { return sp.getBoolean("temp_fired", false); }
    public void setTempFired(boolean value) { sp.edit().putBoolean("temp_fired", value).apply(); }

    // Notification permission flow bookkeeping.
    public boolean notifAsked() { return sp.getBoolean("notif_asked", false); }
    public void setNotifAsked(boolean value) { sp.edit().putBoolean("notif_asked", value).apply(); }

    // History logging bookkeeping.
    public long lastLogAt() { return sp.getLong("last_log_at", 0L); }
    public int lastLogLevel() { return sp.getInt("last_log_level", -1); }
    public int lastLogStatus() { return sp.getInt("last_log_status", -1); }
    public void setLastLog(long at, int level, int status) {
        sp.edit().putLong("last_log_at", at).putInt("last_log_level", level)
                .putInt("last_log_status", status).apply();
    }
    public long lastWidgetAt() { return sp.getLong("last_widget_at", 0L); }
    public void setLastWidgetAt(long at) { sp.edit().putLong("last_widget_at", at).apply(); }
}