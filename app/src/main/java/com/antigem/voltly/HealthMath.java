package com.antigem.voltly;

import android.os.BatteryManager;

/** Transparent, heuristic battery-health score built from sensors and tracked habits. */
public final class HealthMath {
    private HealthMath() {}

    public static final class Result {
        public int score;
        public String label;
        public int tempScore, habitScore, ageScore, confidence;
        public String habitNote;
    }

    public static Result compute(BatterySnapshot s, HistoryMath.Analysis a) {
        Result r = new Result();

        // Temperature factor: 65% live sensor, 35% warmest reading in history.
        boolean hasLive = s.hasTemp();
        boolean hasMax = a != null && !Float.isNaN(a.maxTemp);
        if (!hasLive && !hasMax) {
            r.tempScore = 80;
        } else if (!hasMax) {
            r.tempScore = scoreTemp(s.tempC);
        } else if (!hasLive) {
            r.tempScore = scoreTemp(a.maxTemp);
        } else {
            r.tempScore = Math.round(0.65f * scoreTemp(s.tempC) + 0.35f * scoreTemp(a.maxTemp));
        }

        // Habits factor.
        if (a == null || a.totalSamples < 2) {
            r.habitScore = 80;
            r.habitNote = "Not enough tracked history yet";
            r.confidence = 0;
        } else {
            float h = 100f;
            h -= a.highSoakPct * 0.45f;
            h -= a.deepDischargePct * 0.35f;
            if (!Float.isNaN(a.avgChargeTemp) && a.avgChargeTemp > 39f) {
                h -= Math.min(15f, (a.avgChargeTemp - 39f) * 2.5f);
            }
            r.habitScore = clamp(Math.round(h), 35, 100);
            if (a.highSoakPct > 35f) r.habitNote = "Lots of charging time spent above 90%";
            else if (a.deepDischargePct > 25f) r.habitNote = "Frequent deep discharges";
            else if (!Float.isNaN(a.avgChargeTemp) && a.avgChargeTemp > 40f) r.habitNote = "Warm charging sessions";
            else r.habitNote = "Gentle charging habits";
            r.confidence = a.totalSamples >= 150 ? 2 : (a.totalSamples >= 15 ? 1 : 0);
        }

        // Age / wear factor.
        if (s.cycleCount >= 0) {
            r.ageScore = clamp(Math.round(100 - Math.min(45f, s.cycleCount / 800f * 45f)), 40, 100);
        } else {
            switch (s.health) {
                case BatteryManager.BATTERY_HEALTH_GOOD: r.ageScore = 92; break;
                case BatteryManager.BATTERY_HEALTH_COLD: r.ageScore = 70; break;
                case BatteryManager.BATTERY_HEALTH_OVERHEAT: r.ageScore = 45; break;
                case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: r.ageScore = 40; break;
                case BatteryManager.BATTERY_HEALTH_DEAD: r.ageScore = 20; break;
                case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: r.ageScore = 30; break;
                default: r.ageScore = 80; break;
            }
        }
        if (s.health == BatteryManager.BATTERY_HEALTH_OVERHEAT) r.ageScore = Math.min(r.ageScore, 45);
        if (s.health == BatteryManager.BATTERY_HEALTH_DEAD) r.ageScore = Math.min(r.ageScore, 20);
        if (s.health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE) r.ageScore = Math.min(r.ageScore, 40);

        int raw = Math.round(r.tempScore * 0.35f + r.habitScore * 0.35f + r.ageScore * 0.30f);
        if (r.confidence == 0) raw = Math.min(raw, 86);
        else if (r.confidence == 1) raw = Math.min(raw, 94);
        if (s.health == BatteryManager.BATTERY_HEALTH_OVERHEAT) raw = Math.min(raw, 55);
        if (s.health == BatteryManager.BATTERY_HEALTH_DEAD) raw = Math.min(raw, 35);
        r.score = clamp(raw, 20, 100);

        if (r.score >= 90) r.label = "Excellent";
        else if (r.score >= 78) r.label = "Good";
        else if (r.score >= 62) r.label = "Fair";
        else r.label = "Needs care";
        return r;
    }

    private static int scoreTemp(float t) {
        if (t <= 35f) return 100;
        if (t <= 40f) return Math.round(100 - (t - 35f) * 4f);
        if (t <= 45f) return Math.round(80 - (t - 40f) * 7f);
        if (t <= 50f) return Math.round(45 - (t - 45f) * 7f);
        return 10;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}