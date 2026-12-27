package com.antigem.voltly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure analysis of stored samples: drain rate, charge sessions and charging habits. */
public final class HistoryMath {
    private HistoryMath() {}

    public static final class Session {
        public long startTs, endTs;
        public int startLevel, endLevel;
        public float avgPower;
        public float avgTemp;
        public float maxPower = Float.NaN, maxTemp = Float.NaN;
        public int gain() { return endLevel - startLevel; }
        public long durationMs() { return Math.max(0, endTs - startTs); }
    }

    public static final class Analysis {
        public final List<HistoryStore.Sample> samples = new ArrayList<>();
        public final List<Session> sessions = new ArrayList<>();
        public float avgDrainPerHour = 0f;
        public float avgChargeTemp = Float.NaN;
        public float avgChargePower = Float.NaN;
        public float maxTemp = Float.NaN, minTemp = Float.NaN;
        public float highSoakPct = 0f, deepDischargePct = 0f;
        public long chargingMs = 0L;
        public int minLevel = 0, maxLevel = 0, startLevel = 0, endLevel = 0;
        public int totalSamples = 0, chargingSamples = 0, dischargingSamples = 0;
        public boolean isEmpty() { return samples.isEmpty(); }
    }

    public static Analysis analyze(List<HistoryStore.Sample> all, long start, long end) {
        Analysis a = new Analysis();
        if (all == null) return a;
        for (HistoryStore.Sample s : all) {
            if (s.ts >= start && s.ts <= end) a.samples.add(s);
        }
        if (a.samples.isEmpty()) return a;

        a.totalSamples = a.samples.size();
        a.minLevel = 100; a.maxLevel = 0;
        a.startLevel = a.samples.get(0).level;
        a.endLevel = a.samples.get(a.samples.size() - 1).level;

        float chargeTempSum = 0f; int chargeTempCount = 0;
        float chargePowerSum = 0f; int chargePowerCount = 0;
        int highSoak = 0, deep = 0;
        long prevTs = 0;
        boolean prevCharging = false;

        // Running session builder.
        Session cur = null;
        float curPowerSum = 0f, curTempSum = 0f;
        float curMaxPower = Float.NaN, curMaxTemp = Float.NaN;
        int curPowerCount = 0, curTempCount = 0;

        for (int i = 0; i < a.samples.size(); i++) {
            HistoryStore.Sample s = a.samples.get(i);
            boolean charging = s.charging();
            a.minLevel = Math.min(a.minLevel, s.level);
            a.maxLevel = Math.max(a.maxLevel, s.level);
            if (s.tempC > -50f && s.tempC < 150f) {
                if (Float.isNaN(a.maxTemp) || s.tempC > a.maxTemp) a.maxTemp = s.tempC;
                if (Float.isNaN(a.minTemp) || s.tempC < a.minTemp) a.minTemp = s.tempC;
            }
            if (charging) {
                a.chargingSamples++;
                if (s.level >= 90) highSoak++;
                if (s.tempC > -50f && s.tempC < 150f) { chargeTempSum += s.tempC; chargeTempCount++; }
                if (s.powerW > 0f && s.powerW < 300f) { chargePowerSum += s.powerW; chargePowerCount++; }
            } else {
                a.dischargingSamples++;
                if (s.plugged == 0 && s.level <= 15) deep++;
            }

            // Time spent charging (capped gap to ignore long holes in the log).
            if (i > 0 && charging && prevCharging) {
                long dt = s.ts - prevTs;
                if (dt > 0 && dt <= 45L * 60_000L) a.chargingMs += dt;
            }

            if (charging) {
                if (cur == null) {
                    cur = new Session();
                    cur.startTs = s.ts;
                    cur.startLevel = s.level;
                    cur.endLevel = s.level;
                    // Include the sample just before plugging in for a truer session gain.
                    if (i > 0 && !a.samples.get(i - 1).charging() && s.ts - a.samples.get(i - 1).ts <= 60L * 60_000L) {
                        cur.startTs = a.samples.get(i - 1).ts;
                        cur.startLevel = a.samples.get(i - 1).level;
                    }
                    curPowerSum = 0f; curTempSum = 0f; curMaxPower = Float.NaN; curMaxTemp = Float.NaN; curPowerCount = 0; curTempCount = 0;
                }
                cur.endTs = s.ts;
                cur.endLevel = Math.max(cur.endLevel, s.level);
                if (s.powerW > 0f && s.powerW < 300f) { curPowerSum += s.powerW; curPowerCount++; if (Float.isNaN(curMaxPower) || s.powerW > curMaxPower) curMaxPower = s.powerW; }
                if (s.tempC > -50f && s.tempC < 150f) { curTempSum += s.tempC; curTempCount++; if (Float.isNaN(curMaxTemp) || s.tempC > curMaxTemp) curMaxTemp = s.tempC; }
            } else if (cur != null) {
                finishSession(a, cur, curPowerSum, curPowerCount, curTempSum, curTempCount, curMaxPower, curMaxTemp);
                cur = null;
            }
            prevTs = s.ts;
            prevCharging = charging;
        }
        if (cur != null) finishSession(a, cur, curPowerSum, curPowerCount, curTempSum, curTempCount, curMaxPower, curMaxTemp);

        Collections.sort(a.sessions, (x, y) -> Long.compare(y.startTs, x.startTs));
        a.avgChargeTemp = chargeTempCount > 0 ? chargeTempSum / chargeTempCount : Float.NaN;
        a.avgChargePower = chargePowerCount > 0 ? chargePowerSum / chargePowerCount : Float.NaN;
        a.highSoakPct = a.chargingSamples > 0 ? highSoak * 100f / a.chargingSamples : 0f;
        a.deepDischargePct = a.dischargingSamples > 0 ? deep * 100f / a.dischargingSamples : 0f;
        a.avgDrainPerHour = drainRate(a.samples);
        return a;
    }

    private static void finishSession(Analysis a, Session s, float powerSum, int powerCount, float tempSum, int tempCount, float maxPower, float maxTemp) {
        if (s.endLevel <= s.startLevel && s.endTs - s.startTs < 10L * 60_000L) return;
        s.avgPower = powerCount > 0 ? powerSum / powerCount : Float.NaN;
        s.avgTemp = tempCount > 0 ? tempSum / tempCount : Float.NaN;
        s.maxPower = maxPower; s.maxTemp = maxTemp;
        a.sessions.add(s);
    }

    /**
     * Average level lost per hour while unplugged and not charging, in %/hour.
     * Each continuous discharge stretch is measured from its first to last sample and stretches
     * are weighted by duration, so charging top-ups between stretches don't cancel real drain.
     */
    private static float drainRate(List<HistoryStore.Sample> samples) {
        long totalMs = 0L;
        double totalDrop = 0.0;
        boolean inRun = false;
        long runStartTs = 0L, runLastTs = 0L;
        int runStartLevel = 0, runLastLevel = 0;

        for (HistoryStore.Sample s : samples) {
            boolean unplugged = !s.charging() && s.plugged == 0;
            if (!unplugged) {
                if (inRun) {
                    long dt = runLastTs - runStartTs;
                    int drop = runStartLevel - runLastLevel;
                    if (dt >= 5L * 60_000L && drop > 0) {
                        totalMs += dt;
                        totalDrop += drop;
                    }
                    inRun = false;
                }
                continue;
            }
            if (!inRun) {
                inRun = true;
                runStartTs = s.ts;
                runStartLevel = s.level;
            }
            runLastTs = s.ts;
            runLastLevel = s.level;
        }
        if (inRun) {
            long dt = runLastTs - runStartTs;
            int drop = runStartLevel - runLastLevel;
            if (dt >= 5L * 60_000L && drop > 0) {
                totalMs += dt;
                totalDrop += drop;
            }
        }
        if (totalMs < 5L * 60_000L || totalDrop <= 0.0) return 0f;
        double perHour = totalDrop / (totalMs / 3600000.0);
        return (float) Math.max(0.0, Math.min(100.0, perHour));
    }
}