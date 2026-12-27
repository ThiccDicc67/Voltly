package com.antigem.voltly;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;

/** Reads live values from the sticky battery broadcast and BatteryManager properties. */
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
        BatteryManager bm = (BatteryManager) context.getApplicationContext()
                .getSystemService(Context.BATTERY_SERVICE);
        if (sticky == null) {
            // Extremely rare, but never let the UI crash if the sticky broadcast is missing.
            return new BatterySnapshot(System.currentTimeMillis(), 0, 100,
                    BatteryManager.BATTERY_STATUS_UNKNOWN, BatteryManager.BATTERY_HEALTH_UNKNOWN,
                    0, -1, 1, Float.NaN, "—", true,
                    UNSET, UNSET, UNSET, UNSET, UNSET, -1, 0, -1);
        }
        return fromIntent(sticky, bm, System.currentTimeMillis());
    }

    public static BatterySnapshot fromIntent(Context context, Intent intent, BatteryManager bm, long now) {
        return fromIntent(intent, bm, now);
    }

    public static BatterySnapshot fromIntent(Intent intent, BatteryManager bm, long now) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        float tempC = tempRaw == Integer.MIN_VALUE ? Float.NaN : tempRaw / 10f;
        String tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        boolean present = intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true);
        int cycles = intent.getIntExtra(EXTRA_CYCLE_COUNT, -1);

        int currentUa = UNSET, avgUa = UNSET, chargeCounter = UNSET, energyCounter = UNSET, capacity = UNSET;
        long remaining = -1L;
        if (bm != null) {
            currentUa = prop(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            avgUa = prop(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
            chargeCounter = prop(bm, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            energyCounter = prop(bm, BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER);
            capacity = prop(bm, BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (status == BatteryManager.BATTERY_STATUS_CHARGING && Build.VERSION.SDK_INT >= 28) {
                try { remaining = bm.computeChargeTimeRemaining(); } catch (Exception ignored) { }
            }
        }

        BatterySnapshot s = new BatterySnapshot(now, level, scale, status, health, plugged, voltage, DeviceProfile.seriesCells(), tempC,
                tech, present, currentUa, avgUa, chargeCounter, energyCounter, capacity, cycles,
                DeviceProfile.designCapacityMah(), remaining);

        // Fall back to a sensor-based estimate when the platform has no ETA for us.
        if (remaining <= 0 && s.hasCurrent() && s.hasChargeCounter()) {
            int p = s.percent();
            float fullMah = s.estimatedFullCapacityMah();
            if (fullMah > 0) {
                if (s.isCharging() && p < 100) {
                    remaining = Math.round((fullMah * (100 - p) / 100f) / s.currentMa() * 3600000f);
                } else if (s.isDischarging() && p > 0) {
                    remaining = Math.round((fullMah * p / 100f) / s.currentMa() * 3600000f);
                }
            }
        }
        if (s.isFull()) remaining = 0;
        if (remaining != s.remainingMs) {
            return new BatterySnapshot(now, level, scale, status, health, plugged, voltage, DeviceProfile.seriesCells(), tempC, tech,
                    present, currentUa, avgUa, chargeCounter, energyCounter, capacity, cycles,
                    DeviceProfile.designCapacityMah(), remaining);
        }
        return s;
    }

    private static int prop(BatteryManager bm, int property) {
        try {
            return bm.getIntProperty(property);
        } catch (Exception e) {
            return UNSET;
        }
    }
}