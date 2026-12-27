package com.antigem.voltly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure session history: groups recorded readings into unplugged battery sessions
 * (from leaving the charger until the next charge begins) and attaches the same
 * per-app drain estimates used by the Apps tab to each session.
 *
 * No Android imports here on purpose: everything can be exercised by the JVM smoke test.
 */
public final class SessionMath {
    private SessionMath() {}

    /** Unplugged stretches shorter than this (e.g. a brief unplug mid-charge) are ignored. */
    public static final long MIN_SESSION_MS = 10L * 60_000L;
    /** A still-unplugged session counts as in progress only when its last reading is this fresh. */
    public static final long ONGOING_FRESH_MS = 45L * 60_000L;

    public static final class Record {
        public long startTs, endTs;
        public int startLevel, endLevel;
        public boolean ongoing;
        public float avgPower = Float.NaN;
        /** Whole-device rates from the screen on/off timeline; NaN until a timeline exists. */
        public float onRate = Float.NaN, offRate = Float.NaN, avgRate = Float.NaN;
        public long trackedMs, screenOnMs, screenOffMs;
        public final List<UsageMath.AppUse> apps = new ArrayList<>();
        public final Map<String, String> labels = new LinkedHashMap<>();

        public int drop() { return Math.max(0, startLevel - endLevel); }
        public long durationMs() { return Math.max(0, endTs - startTs); }
        public int appCount() { return apps.size(); }

        public UsageMath.AppUse find(String pkg) {
            if (pkg == null) return null;
            for (UsageMath.AppUse u : apps) if (pkg.equals(u.pkg)) return u;
            return null;
        }

        /** Fallback average drain for sessions without a screen timeline, in %/hour. */
        public float basicRatePerHour() {
            if (durationMs() < MIN_SESSION_MS) return Float.NaN;
            return UsageMath.rate(drop(), durationMs());
        }
    }

    private static boolean unplugged(HistoryStore.Sample s) {
        return s != null && !s.charging() && s.plugged == 0;
    }

    /**
     * Derives previous unplugged sessions from battery samples, newest first.
     * Apps and rates are filled in separately with {@link #applyResult}.
     */
    public static List<Record> sessions(List<HistoryStore.Sample> raw, long now) {
        List<Record> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        List<HistoryStore.Sample> samples = new ArrayList<>(raw);
        Collections.sort(samples, (x, y) -> Long.compare(x.ts, y.ts));

        Record cur = null;
        float powerSum = 0f;
        int powerCount = 0;
        long lastUnpluggedTs = 0L;
        int lastUnpluggedLevel = -1;
        int chargeStartLevel = -1;
        int chargeMaxLevel = -1;
        boolean resetPending = false;

        boolean lastSampleUnplugged = true;
        for (HistoryStore.Sample s : samples) {
            lastSampleUnplugged = unplugged(s);
            if (!unplugged(s)) {
                // A top-up does not create a new session. Only a gain of at least
                // ten percentage points from the start of this charging period does.
                if (chargeStartLevel < 0) {
                    chargeStartLevel = s.level;
                    chargeMaxLevel = s.level;
                } else if (s.level >= 0) {
                    chargeMaxLevel = Math.max(chargeMaxLevel, s.level);
                }
                if (chargeStartLevel >= 0 && chargeMaxLevel - chargeStartLevel > 10) {
                    resetPending = true;
                }
                continue;
            }

            if (resetPending && cur != null) {
                cur.endTs = lastUnpluggedTs;
                cur.endLevel = lastUnpluggedLevel;
                finish(out, cur, powerSum, powerCount);
                cur = null;
                powerSum = 0f;
                powerCount = 0;
            }

            if (cur == null) {
                cur = new Record();
                cur.startTs = s.ts;
                cur.endTs = s.ts;
                cur.startLevel = s.level;
                cur.endLevel = s.level;
                powerSum = 0f;
                powerCount = 0;
            }
            cur.endTs = s.ts;
            cur.endLevel = s.level;
            lastUnpluggedTs = s.ts;
            lastUnpluggedLevel = s.level;
            if (s.powerW > 0f && s.powerW < 300f) {
                powerSum += s.powerW;
                powerCount++;
            }
            chargeStartLevel = -1;
            chargeMaxLevel = -1;
            resetPending = false;
        }

        if (cur != null) {
            // If the qualifying charge is still in progress, the old session is closed.
            if (resetPending) {
                cur.endTs = lastUnpluggedTs;
                cur.endLevel = lastUnpluggedLevel;
                cur.ongoing = false;
            } else {
                // A short top-up is still part of the current tracking session, even
                // while the phone remains plugged in.
                cur.ongoing = !lastSampleUnplugged || now - lastUnpluggedTs <= ONGOING_FRESH_MS;
            }
            finish(out, cur, powerSum, powerCount);
        }
        Collections.sort(out, (x, y) -> Long.compare(y.startTs, x.startTs));
        return out;
    }

    /** Start of the active tracking period. A charge gain greater than 10 percentage points resets it. */
    public static long currentSessionStart(List<HistoryStore.Sample> raw, long now) {
        if (raw == null || raw.isEmpty()) return now;
        List<HistoryStore.Sample> samples = new ArrayList<>(raw);
        Collections.sort(samples, (x, y) -> Long.compare(x.ts, y.ts));
        long start = 0L;
        int chargeStartLevel = -1, chargeMaxLevel = -1;
        boolean resetPending = false;
        for (HistoryStore.Sample s : samples) {
            if (!unplugged(s)) {
                if (chargeStartLevel < 0) {
                    chargeStartLevel = s.level;
                    chargeMaxLevel = s.level;
                } else if (s.level >= 0) {
                    chargeMaxLevel = Math.max(chargeMaxLevel, s.level);
                }
                if (chargeStartLevel >= 0 && chargeMaxLevel - chargeStartLevel > 10) resetPending = true;
            } else {
                if (start == 0L || resetPending) start = s.ts;
                chargeStartLevel = -1;
                chargeMaxLevel = -1;
                resetPending = false;
            }
        }
        return resetPending || start == 0L ? now : start;
    }

    private static void finish(List<Record> out, Record r, float powerSum, int powerCount) {
        if (r.endTs - r.startTs < MIN_SESSION_MS) return;
        r.avgPower = powerCount > 0 ? powerSum / powerCount : Float.NaN;
        out.add(r);
    }

    /** Copies whole-device rates and per-app drain from a UsageMath result onto a session. */
    public static void applyResult(Record r, UsageMath.Result res, Map<String, String> labelMap) {
        if (r == null) return;
        r.apps.clear();
        r.labels.clear();
        r.onRate = Float.NaN;
        r.offRate = Float.NaN;
        r.avgRate = Float.NaN;
        r.trackedMs = 0L;
        r.screenOnMs = 0L;
        r.screenOffMs = 0L;
        if (res == null) return;
        r.onRate = res.deviceOnRatePerHour;
        r.offRate = res.deviceOffRatePerHour;
        r.avgRate = res.deviceAvgRatePerHour;
        r.trackedMs = res.trackedMs;
        r.screenOnMs = res.screenOnMs;
        r.screenOffMs = res.screenOffMs;
        for (UsageMath.AppUse u : res.apps) {
            r.apps.add(u);
            String lab = labelMap != null ? labelMap.get(u.pkg) : null;
            if (lab == null || lab.isEmpty()) lab = UsageLabels.labelFor(u.pkg);
            r.labels.put(u.pkg, lab);
        }
    }

    /** Demo-mode session history: generated samples and generated usage events, never persisted. */
    public static List<Record> demo(long now) {
        List<HistoryStore.Sample> samples = DemoData.generate(now);
        List<UsageMath.Event> events = DemoData.usageEvents(now);
        List<Record> out = sessions(samples, now);
        Map<String, String> labels = new HashMap<>();
        for (String pkg : new String[]{DemoData.DEMO_VIDEO, DemoData.DEMO_CHAT, DemoData.DEMO_MUSIC,
                DemoData.DEMO_BROWSER, DemoData.DEMO_MAPS, DemoData.DEMO_GAME, DemoData.DEMO_CAMERA}) {
            String lab = DemoData.demoAppLabel(pkg);
            if (lab != null) labels.put(pkg, lab);
        }
        for (Record r : out) {
            UsageMath.Result res = UsageMath.analyze(r.startTs, r.endTs, events, samples);
            applyResult(r, res, labels);
        }
        return out;
    }
}