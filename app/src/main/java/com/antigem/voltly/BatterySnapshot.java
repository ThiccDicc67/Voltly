package com.antigem.voltly;

import android.os.BatteryManager;

/** Immutable reading of every battery sensor Android exposes to apps. */
public final class BatterySnapshot {
    public final long timestamp;
    public final int level, scale, status, health, plugged;
    /** Full battery (pack) voltage in millivolts; equals cell voltage on single-cell batteries. */
    public final int voltageMv;
    /** Number of cells in series (1 = single cell, 2 = dual-cell series pack). */
    public final int cellCount;
    public final float tempC; // NaN when unavailable
    public final String technology;
    public final boolean present;
    /** Pack-side current in microamps (absolute value used for display). */
    public final int currentUa, avgCurrentUa, chargeCounterUah, energyCounterNwh, capacityProp, cycleCount;
    /** Rated single-cell-equivalent capacity in mAh when known, otherwise 0. */
    public final int designCapacityMah;
    public final long remainingMs; // -1 when unknown

    public BatterySnapshot(long timestamp, int level, int scale, int status, int health, int plugged,
                           int voltageMv, int cellCount, float tempC, String technology, boolean present,
                           int currentUa, int avgCurrentUa, int chargeCounterUah, int energyCounterNwh,
                           int capacityProp, int cycleCount, int designCapacityMah, long remainingMs) {
        this.timestamp = timestamp;
        this.level = level; this.scale = scale; this.status = status; this.health = health;
        this.plugged = plugged; this.voltageMv = voltageMv;
        this.cellCount = Math.max(1, cellCount);
        this.tempC = tempC;
        this.technology = technology == null || technology.isEmpty() ? "—" : technology;
        this.present = present;
        this.currentUa = currentUa; this.avgCurrentUa = avgCurrentUa;
        this.chargeCounterUah = chargeCounterUah; this.energyCounterNwh = energyCounterNwh;
        this.capacityProp = capacityProp; this.cycleCount = cycleCount;
        this.designCapacityMah = designCapacityMah;
        this.remainingMs = remainingMs;
    }

    public int percent() {
        if (scale <= 0) return Math.max(0, Math.min(100, level));
        return Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
    }

    public boolean isCharging() { return status == BatteryManager.BATTERY_STATUS_CHARGING; }
    public boolean isFull() { return status == BatteryManager.BATTERY_STATUS_FULL; }
    public boolean isPlugged() { return plugged != 0; }
    public boolean isDischarging() {
        return status == BatteryManager.BATTERY_STATUS_DISCHARGING
                || (!isPlugged() && status != BatteryManager.BATTERY_STATUS_FULL);
    }

    public boolean hasTemp() { return !Float.isNaN(tempC) && tempC > -50f && tempC < 150f; }
    public float tempF() { return tempC * 9f / 5f + 32f; }

    /** Per-cell voltage in millivolts. */
    public int cellVoltageMv() {
        return cellCount > 1 ? Math.round(voltageMv / (float) cellCount) : voltageMv;
    }

    public boolean hasCurrent() { return currentUa != Integer.MIN_VALUE && currentUa != 0; }
    public float currentMa() { return hasCurrent() ? Math.abs(currentUa) / 1000f : Float.NaN; }
    public float avgCurrentMa() { return avgCurrentUa != Integer.MIN_VALUE && avgCurrentUa != 0 ? Math.abs(avgCurrentUa) / 1000f : Float.NaN; }
    /** Real power in watts: full pack voltage times pack-side current. */
    public float powerW() {
        if (!hasCurrent() || voltageMv <= 0) return Float.NaN;
        return (voltageMv / 1000f) * (Math.abs(currentUa) / 1000000f);
    }

    public boolean hasChargeCounter() { return chargeCounterUah != Integer.MIN_VALUE && chargeCounterUah > 0; }
    /** True when the capacity comes from a known device profile or the user's setting. */
    public boolean hasDesignCapacity() { return designCapacityMah > 0; }

    /**
     * Full capacity in mAh. A known/set design capacity wins; otherwise this is estimated from the
     * coulomb counter against the current level. On dual-cell series packs the figure is the
     * single-cell-equivalent (marketed) capacity, matching the charge counter's units.
     */
    public int estimatedFullCapacityMah() {
        if (designCapacityMah > 0) return designCapacityMah;
        if (!hasChargeCounter()) return -1;
        int p = percent();
        if (p < 5) return -1;
        long est = Math.round((chargeCounterUah / 1000.0) * 100.0 / p);
        if (est < 300 || est > 30000) return -1;
        return (int) est;
    }

    /** Actual pack capacity in mAh, for time estimates with pack-side current. */
    public int fullPackCapacityMah() {
        int full = estimatedFullCapacityMah();
        if (full <= 0) return -1;
        return Math.max(1, Math.round(full / (float) Math.max(1, cellCount)));
    }

    public String cellLabel() {
        return cellCount > 1 ? cellCount + " cells in series (" + cellCount + "S)" : "Single cell";
    }

    public boolean hasEnergyCounter() { return energyCounterNwh != Integer.MIN_VALUE && energyCounterNwh > 0; }

    public String statusLabel() {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "Charging";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "Discharging";
            case BatteryManager.BATTERY_STATUS_FULL: return "Full";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "Not charging";
            default: return "Unknown";
        }
    }

    public String healthLabel() {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Overheating";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Cold";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "Check battery";
            default: return "Not reported";
        }
    }

    public String plugLabel() {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC: return "AC charger";
            case BatteryManager.BATTERY_PLUGGED_USB: return "USB port";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS: return "Wireless";
            case BatteryManager.BATTERY_PLUGGED_DOCK: return "Dock";
            default: return "On battery";
        }
    }

    public String chargingSpeedLabel() {
        if (isFull()) return "Fully charged";
        if (!isCharging()) return plugged != 0 ? "Not charging" : "On battery";
        float w = powerW();
        if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) {
            return (!Float.isNaN(w) && w >= 10f) ? "Fast wireless" : "Wireless charging";
        }
        if (Float.isNaN(w)) return "Charging";
        if (w >= 15f) return "Fast charging";
        if (w >= 5f) return "Charging";
        return "Trickle charging";
    }

    public String tempStatus() {
        if (!hasTemp()) return "Unavailable";
        if (tempC < 10f) return "Cold";
        if (tempC < 38f) return "Normal";
        if (tempC < 43f) return "Warm";
        if (tempC < 48f) return "Hot";
        return "Critical";
    }
}