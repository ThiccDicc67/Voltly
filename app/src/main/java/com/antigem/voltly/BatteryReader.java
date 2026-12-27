package com.antigem.voltly;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;

/** Reads Android and OPlus/realme battery sensors, normalizing vendor units to pack units. */
public final class BatteryReader {
    private static final String EXTRA_CYCLE_COUNT = "android.os.extra.CYCLE_COUNT";
    private static final int UNSET = Integer.MIN_VALUE;
    private BatteryReader() {}

    public static BatterySnapshot read(Context context) {
        Intent sticky = null;
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) sticky = context.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED);
            else sticky = context.registerReceiver(null, filter);
        } catch (Exception ignored) {
            try { sticky = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); } catch (Exception ignored2) { }
        }
        BatteryManager bm = (BatteryManager) context.getApplicationContext().getSystemService(Context.BATTERY_SERVICE);
        if (sticky == null) {
            return new BatterySnapshot(System.currentTimeMillis(), 0, 100,
                    BatteryManager.BATTERY_STATUS_UNKNOWN, BatteryManager.BATTERY_HEALTH_UNKNOWN,
                    0, -1, DeviceProfile.seriesCells(context), Float.NaN, "—", true,
                    UNSET, UNSET, UNSET, UNSET, UNSET, -1,
                    DeviceProfile.designCapacityMah(context), -1);
        }
        return fromIntent(context, sticky, bm, System.currentTimeMillis());
    }

    public static BatterySnapshot fromIntent(Context context, Intent intent, BatteryManager bm, long now) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int cells = DeviceProfile.seriesCells(context);
        int voltage = resolveVoltageMv(intent, cells);
        int tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        float tempC = tempRaw == Integer.MIN_VALUE ? Float.NaN : tempRaw / 10f;
        String tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        boolean present = intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true);
        int cycles = intent.getIntExtra(EXTRA_CYCLE_COUNT, -1);

        int rawCurrent = UNSET, rawAverage = UNSET, chargeCounter = UNSET, energyCounter = UNSET, capacity = UNSET;
        long remaining = -1L;
        if (bm != null) {
            rawCurrent = prop(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            rawAverage = prop(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
            chargeCounter = prop(bm, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            energyCounter = prop(bm, BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER);
            capacity = prop(bm, BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (status == BatteryManager.BATTERY_STATUS_CHARGING && Build.VERSION.SDK_INT >= 28) {
                try { remaining = bm.computeChargeTimeRemaining(); } catch (Exception ignored) { }
            }
        }

        // OPlus/realme exposes CURRENT_NOW in mA (despite Android's µA contract).
        // Probe measurements on RMX5085 confirmed these are pack-side mA, not cell-equivalent.
        int currentUa = normalizeCurrentUa(rawCurrent);
        int avgUa = normalizeCurrentUa(rawAverage);
        int designMah = DeviceProfile.designCapacityMah(context);
        BatterySnapshot s = new BatterySnapshot(now, level, scale, status, health, plugged, voltage, cells, tempC,
                tech, present, currentUa, avgUa, chargeCounter, energyCounter, capacity, cycles, designMah, remaining);

        if (remaining <= 0 && s.hasCurrent() && s.hasChargeCounter()) {
            int p = s.percent();
            float fullMah = s.fullPackCapacityMah();
            if (fullMah > 0) {
                float ma = s.currentMa();
                if (ma > 0f) {
                    if (s.isCharging() && p < 100) remaining = Math.round((fullMah * (100 - p) / 100f) / ma * 3600000f);
                    else if (s.isDischarging() && p > 0) remaining = Math.round((fullMah * p / 100f) / ma * 3600000f);
                }
            }
        }
        if (s.isFull()) remaining = 0;
        if (remaining != s.remainingMs) {
            return new BatterySnapshot(now, level, scale, status, health, plugged, voltage, cells, tempC, tech,
                    present, currentUa, avgUa, chargeCounter, energyCounter, capacity, cycles, designMah, remaining);
        }
        return s;
    }

    /** Compatibility overload for callers/tests without a Context. */
    public static BatterySnapshot fromIntent(Intent intent, BatteryManager bm, long now) {
        return fromIntent(null, intent, bm, now);
    }

    private static int resolveVoltageMv(Intent intent, int cells) {
        int standard = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        if (plausibleVoltage(standard)) {
            // Android commonly reports per-cell voltage on this dual-cell pack.
            if (cells > 1 && standard < 6000) return standard * cells;
            return standard;
        }
        // OPlus vendor extras are per-cell millivolts on the Realme GT 7T.
        int now = vendorVoltage(intent, "battery_now_voltage_type");
        if (plausibleCellVoltage(now)) return now * cells;
        int min = vendorVoltage(intent, "battery_min_voltage_type");
        if (plausibleCellVoltage(min)) return min * cells;
        return -1;
    }

    private static int vendorVoltage(Intent intent, String key) {
        try {
            Bundle extras = intent.getExtras();
            if (extras == null || !extras.containsKey(key)) return -1;
            Object value = extras.get(key);
            double raw = value instanceof Number ? ((Number) value).doubleValue() : Double.parseDouble(String.valueOf(value));
            if (raw > 0 && raw < 50) raw *= 1000d; // volts -> millivolts
            if (raw > Integer.MAX_VALUE || raw < Integer.MIN_VALUE) return -1;
            return (int) Math.round(raw);
        } catch (Exception ignored) { return -1; }
    }

    private static boolean plausibleVoltage(int mv) { return mv >= 2000 && mv <= 12000; }
    private static boolean plausibleCellVoltage(int mv) { return mv >= 2000 && mv <= 6000; }

    private static int normalizeCurrentUa(int raw) {
        if (raw == UNSET || raw == 0) return raw;
        long value = raw;
        // RMX5085/OPlus returns pack current in mA; Android specifies µA.
        if (DeviceProfile.isOplusFamily() || Math.abs(value) < 100000L) value *= 1000L;
        if (Math.abs(value) > 30000000L) return UNSET; // reject implausible sensor output (>30 A)
        return (int) value;
    }

    private static int prop(BatteryManager bm, int property) {
        try { return bm.getIntProperty(property); }
        catch (Exception e) { return UNSET; }
    }
}