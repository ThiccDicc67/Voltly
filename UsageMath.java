package com.antigem.voltly;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure, local estimation of per-app battery drain. Android does not expose exact per-app
 * battery counters to third-party apps, so this engine reconstructs app activity from
 * UsageEvents (foreground activity and foreground services, split by screen state) and
 * shares each recorded battery-level drop in Voltly's history between the apps that were
 * active at that moment.
 *
 * No Android imports here on purpose: every rule can be exercised by the JVM smoke test.
 */
public final class UsageMath {
    private UsageMath() {}

    // Event kinds. Values mirror android.app.usage.UsageEvents.Event so collectors can map 1:1.
    public static final int EV_FOREGROUND = 1;        // MOVE_TO_FOREGROUND / ACTIVITY_RESUMED
    public static final int EV_BACKGROUND = 2;        // MOVE_TO_BACKGROUND / ACTIVITY_PAUSED
    public static final int EV_SCREEN_ON = 15;        // SCREEN_INTERACTIVE
    public static final int EV_SCREEN_OFF = 16;       // SCREEN_NON_INTERACTIVE
    public static final int EV_FGS_START = 19;        // FOREGROUND_SERVICE_START
    public static final int EV_FGS_STOP = 20;         // FOREGROUND_SERVICE_STOP
    public static final int EV_ACTIVITY_STOPPED = 23; // ACTIVITY_STOPPED
    public static final int EV_DEVICE_SHUTDOWN = 26;  // DEVICE_SHUTDOWN

    /** Minimum tracked (sampled) active time before a %/h rate is shown. */
    public static final long MIN_RATE_MS = 10L * 60_000L;
    /** Apps with less active time than this in the window are treated as blips. */
    public static final long MIN_APP_ACTIVE_MS = 60_000L;
    /** Consecutive history samples further apart than this are not used for attribution. */
    public static final long MAX_SAMPLE_GAP_MS = 30L * 60_000L;
    /** Consecutive history samples closer than this are too noisy to use. */
    public static final long MIN_SAMPLE_GAP_MS = 15_000L;
    /** Sanity ceiling for displayed rates (battery level is an integer, so tiny gaps can spike). */
    public static final float MAX_RATE_PER_HOUR = 100f;
    /** Extra usage events read before the window so foreground/screen/service state is known. */
    public static final long SCREEN_LOOKBACK_MS = 6L * 60L * 60_000L;

    public static final class Event {
        public final long ts;
        public final int type;
        public final String pkg, cls;
        public Event(long ts, int type, String pkg, String cls) {
            this.ts = ts; this.type = type; this.pkg = pkg; this.cls = cls;
        }
    }

    public static final class AppUse {
        public String pkg;
        /** Foreground time while the screen was interactive (what users call screen time). */
        public long screenTimeMs;
        /** Time in foreground or running a foreground service while the screen was on. */
        public long activeOnMs;
        /** Time in foreground or running a foreground service while the screen was off. */
        public long activeOffMs;
        /** Union of foreground-service intervals, regardless of screen state. */
        public long foregroundServiceMs;
        public long launches;
        public long lastForegroundTs;
        /** Estimated battery share attributed to this app, in percentage points. */
        public double usedOnPct, usedOffPct, usedPct;
        /** Tracked (history-covered) active time used as the rate denominator. */
        public long sampledOnMs, sampledOffMs;
        /** Estimated drain in %/hour; NaN when there is not enough tracked history. */
        public float rateOnPerHour = Float.NaN;
        public float rateOffPerHour = Float.NaN;
        public float rateAvgPerHour = Float.NaN;

        public boolean hasFgs() { return foregroundServiceMs > 0; }
        public long totalActiveMs() { return activeOnMs + activeOffMs; }
    }

    public static final class Result {
        public long windowStart, windowEnd;
        public boolean screenTimelineAvailable;
        public long screenOnMs, screenOffMs;
        public long trackedMs, trackedOnMs, trackedOffMs;
        public double trackedDropOnPct, trackedDropOffPct;
        public float deviceOnRatePerHour = Float.NaN;
        public float deviceOffRatePerHour = Float.NaN;
        public float deviceAvgRatePerHour = Float.NaN;
        public final List<AppUse> apps = new ArrayList<>();

        public AppUse find(String pkg) {
            for (AppUse a : apps) if (a.pkg.equals(pkg)) return a;
            return null;
        }
    }

    public static Result empty(long windowStart, long windowEnd) {
        Result r = new Result();
        r.windowStart = windowStart;
        r.windowEnd = windowEnd;
        return r;
    }

    /**
     * @param events  usage events; may include a lookback before windowStart, sorted here
     * @param samples battery history samples; pairs outside the window are clipped
     */
    public static Result analyze(long winStart, long winEnd, List<Event> events, List<HistoryStore.Sample> samples) {
        Result empty = empty(winStart, winEnd);
        if (winEnd <= winStart || events == null || events.isEmpty()) return empty;

        List<Event> sorted = new ArrayList<>(events.size());
        for (Event e : events) if (e != null) sorted.add(e);
        if (sorted.isEmpty()) return empty;
        Collections.sort(sorted, (a, b) -> Long.compare(a.ts, b.ts));
        if (sorted.get(0).ts > winEnd) return empty;

        Builder b = new Builder(winStart, winEnd);
        b.run(sorted);
        return b.finish(samples);
    }

    // ------------------------------------------------------------------
    // Timeline reconstruction
    // ------------------------------------------------------------------

    private static final class Builder {
        final long ws, we;
        final Result res = new Result();

        boolean screenOn = true, sawScreenEvent = false;
        long screenSince;
        final List<long[]> screenOnRaw = new ArrayList<>(), screenOffRaw = new ArrayList<>();

        final List<String> actOrder = new ArrayList<>();
        final Map<String, String> actPkg = new HashMap<>();
        String fgPkg = null;
        long fgSince;
        final Map<String, List<long[]>> fgRaw = new HashMap<>();
        final Map<String, Integer> launches = new HashMap<>();
        final Map<String, Long> lastFg = new HashMap<>();

        final Map<String, Set<String>> fgsKeys = new HashMap<>();
        final Map<String, Long> fgsSince = new HashMap<>();
        final Map<String, List<long[]>> fgsRaw = new HashMap<>();

        Builder(long ws, long we) { this.ws = ws; this.we = we; }

        void run(List<Event> events) {
            // Events before the window are read as lookback so the screen/foreground/service state
            // at windowStart is known. If the event log starts inside the window (common for long
            // ranges Android has partially pruned), leave the earlier uncovered period out of the
            // timeline instead of assuming anything about it.
            long t0 = Math.max(ws, events.get(0).ts);
            screenSince = t0;
            fgSince = t0;
            for (Event ev : events) {
                long ts = ev.ts;
                if (ts > we) break;
                switch (ev.type) {
                    case EV_SCREEN_ON:
                        sawScreenEvent = true;
                        if (!screenOn) {
                            addRaw(screenOffRaw, screenSince, ts);
                            screenOn = true;
                            screenSince = ts;
                        }
                        break;
                    case EV_SCREEN_OFF:
                        sawScreenEvent = true;
                        if (screenOn) {
                            addRaw(screenOnRaw, screenSince, ts);
                            screenOn = false;
                            screenSince = ts;
                        }
                        break;
                    case EV_FOREGROUND:
                        resume(ts, ev.pkg, ev.cls);
                        break;
                    case EV_BACKGROUND:
                    case EV_ACTIVITY_STOPPED:
                        pause(ts, ev.pkg, ev.cls);
                        break;
                    case EV_FGS_START:
                        fgsStart(ts, ev.pkg, ev.cls);
                        break;
                    case EV_FGS_STOP:
                        fgsStop(ts, ev.pkg, ev.cls);
                        break;
                    case EV_DEVICE_SHUTDOWN:
                        shutdown(ts);
                        break;
                    default:
                        break;
                }
            }
            addRaw(screenOn ? screenOnRaw : screenOffRaw, screenSince, we);
            if (fgPkg != null) addTo(fgRaw, fgPkg, fgSince, we);
            for (Map.Entry<String, Long> e : fgsSince.entrySet()) addTo(fgsRaw, e.getKey(), e.getValue(), we);
        }

        private static String keyOf(String pkg, String cls) {
            return pkg + '\u0000' + (cls == null ? "" : cls);
        }

        void resume(long ts, String pkg, String cls) {
            if (pkg == null) return;
            String key = keyOf(pkg, cls);
            boolean nameless = cls == null || cls.isEmpty();
            // Drop stale entries of the same package when the event has no class name, or when
            // a nameless entry exists for the package and a named activity takes over.
            String prefix = pkg + '\u0000';
            for (int i = actOrder.size() - 1; i >= 0; i--) {
                String k = actOrder.get(i);
                if (k.equals(key)) {
                    actOrder.remove(i);
                } else if (nameless && k.startsWith(prefix)) {
                    actOrder.remove(i);
                } else if (!nameless && k.startsWith(prefix) && k.length() == prefix.length()) {
                    actOrder.remove(i);
                }
            }
            actPkg.put(key, pkg);
            actOrder.add(key);
            setForeground(ts, pkg);
        }

        void pause(long ts, String pkg, String cls) {
            if (pkg == null) return;
            String key = keyOf(pkg, cls);
            boolean removed = actOrder.remove(key);
            if (!removed && (cls == null || cls.isEmpty())) {
                String prefix = pkg + '\u0000';
                for (int i = actOrder.size() - 1; i >= 0; i--) {
                    if (actOrder.get(i).startsWith(prefix)) actOrder.remove(i);
                }
            }
            String next = actOrder.isEmpty() ? null : actPkg.get(actOrder.get(actOrder.size() - 1));
            setForeground(ts, next);
        }

        void setForeground(long ts, String newPkg) {
            if (newPkg == null ? fgPkg == null : newPkg.equals(fgPkg)) return;
            if (fgPkg != null) addTo(fgRaw, fgPkg, fgSince, ts);
            fgPkg = newPkg;
            fgSince = ts;
            if (newPkg != null && ts >= ws && ts <= we) {
                Integer c = launches.get(newPkg);
                launches.put(newPkg, c == null ? 1 : c + 1);
                lastFg.put(newPkg, ts);
            }
        }

        void fgsStart(long ts, String pkg, String cls) {
            if (pkg == null) return;
            Set<String> set = fgsKeys.get(pkg);
            if (set == null) {
                set = new HashSet<>();
                fgsKeys.put(pkg, set);
            }
            set.add(cls == null ? "" : cls);
            if (set.size() == 1 && !fgsSince.containsKey(pkg)) fgsSince.put(pkg, ts);
        }

        void fgsStop(long ts, String pkg, String cls) {
            if (pkg == null) return;
            Set<String> set = fgsKeys.get(pkg);
            if (set == null) return;
            boolean removed = set.remove(cls == null ? "" : cls);
            // A stop without a matching class name ends the package's active services; this
            // tolerates OEM events that omit the service class.
            if (!removed) set.clear();
            if (set.isEmpty()) {
                fgsKeys.remove(pkg);
                Long st = fgsSince.remove(pkg);
                if (st != null) addTo(fgsRaw, pkg, st, ts);
            }
        }

        void shutdown(long ts) {
            if (fgPkg != null) {
                addTo(fgRaw, fgPkg, fgSince, ts);
                fgPkg = null;
                fgSince = ts;
            }
            actOrder.clear();
            actPkg.clear();
            for (String pkg : fgsKeys.keySet()) {
                Long st = fgsSince.remove(pkg);
                if (st != null) addTo(fgsRaw, pkg, st, ts);
            }
            fgsKeys.clear();
            if (screenOn) {
                addRaw(screenOnRaw, screenSince, ts);
                screenOn = false;
                screenSince = ts;
            }
        }

        void addRaw(List<long[]> raw, long a, long b) {
            long s = Math.max(a, ws), e = Math.min(b, we);
            if (e > s) raw.add(new long[]{s, e});
        }

        void addTo(Map<String, List<long[]>> map, String pkg, long a, long b) {
            long s = Math.max(a, ws), e = Math.min(b, we);
            if (e <= s) return;
            List<long[]> l = map.get(pkg);
            if (l == null) {
                l = new ArrayList<>();
                map.put(pkg, l);
            }
            l.add(new long[]{s, e});
        }

        Result finish(List<HistoryStore.Sample> rawSamples) {
            res.windowStart = ws;
            res.windowEnd = we;
            res.screenTimelineAvailable = sawScreenEvent;

            List<long[]> screenOnIvs = merge(screenOnRaw);
            List<long[]> screenOffIvs = merge(screenOffRaw);
            res.screenOnMs = totalLen(screenOnIvs);
            res.screenOffMs = totalLen(screenOffIvs);

            Set<String> pkgs = new HashSet<>();
            pkgs.addAll(fgRaw.keySet());
            pkgs.addAll(fgsRaw.keySet());
            List<Pkg> kept = new ArrayList<>();
            for (String pkg : pkgs) {
                Pkg t = new Pkg();
                t.pkg = pkg;
                List<long[]> fg = merge(fgRaw.get(pkg));
                List<long[]> fgs = merge(fgsRaw.get(pkg));
                List<long[]> active = mergeAll(fg, fgs);
                t.onIvs = intersect(active, screenOnIvs);
                t.offIvs = intersect(active, screenOffIvs);
                t.screenTimeMs = totalLen(intersect(fg, screenOnIvs));
                t.activeOnMs = totalLen(t.onIvs);
                t.activeOffMs = totalLen(t.offIvs);
                t.fgsMs = totalLen(fgs);
                if (t.activeOnMs + t.activeOffMs < MIN_APP_ACTIVE_MS) continue;
                Integer lc = launches.get(pkg);
                t.launches = lc == null ? 0 : lc;
                Long lf = lastFg.get(pkg);
                t.lastFg = lf == null ? 0L : lf;
                kept.add(t);
            }

            List<Step> steps = buildSteps(rawSamples, ws, we);
            // Whole-device rates, split by the screen timeline.
            for (Step st : steps) {
                long ovOn = overlapMillis(screenOnIvs, st.a, st.b);
                long ovOff = overlapMillis(screenOffIvs, st.a, st.b);
                if (ovOn > 0) {
                    res.trackedOnMs += ovOn;
                    res.trackedDropOnPct += st.drop * ((double) ovOn / st.dt);
                }
                if (ovOff > 0) {
                    res.trackedOffMs += ovOff;
                    res.trackedDropOffPct += st.drop * ((double) ovOff / st.dt);
                }
            }
            res.trackedMs = res.trackedOnMs + res.trackedOffMs;
            if (res.trackedOnMs >= MIN_RATE_MS) {
                res.deviceOnRatePerHour = rate(res.trackedDropOnPct, res.trackedOnMs);
            }
            if (res.trackedOffMs >= MIN_RATE_MS) {
                res.deviceOffRatePerHour = rate(res.trackedDropOffPct, res.trackedOffMs);
            }
            if (res.trackedMs >= MIN_RATE_MS) {
                res.deviceAvgRatePerHour = rate(res.trackedDropOnPct + res.trackedDropOffPct, res.trackedMs);
            }

            int n = steps.size();
            double[] sumOn = new double[n], sumOff = new double[n];
            double[] fOn = new double[n], fOff = new double[n];
            for (Pkg t : kept) {
                coverage(t.onIvs, steps, fOn);
                coverage(t.offIvs, steps, fOff);
                for (int j = 0; j < n; j++) {
                    sumOn[j] += fOn[j];
                    sumOff[j] += fOff[j];
                }
            }
            for (Pkg t : kept) {
                coverage(t.onIvs, steps, fOn);
                coverage(t.offIvs, steps, fOff);
                double dropOn = 0, dropOff = 0, sampOnMs = 0, sampOffMs = 0;
                for (int j = 0; j < n; j++) {
                    Step st = steps.get(j);
                    if (fOn[j] > 0.0) {
                        double w = fOn[j] / Math.max(1.0, sumOn[j]);
                        dropOn += st.drop * w;
                        sampOnMs += st.dt * w;
                    }
                    if (fOff[j] > 0.0) {
                        double w = fOff[j] / Math.max(1.0, sumOff[j]);
                        dropOff += st.drop * w;
                        sampOffMs += st.dt * w;
                    }
                }
                AppUse u = new AppUse();
                u.pkg = t.pkg;
                u.screenTimeMs = t.screenTimeMs;
                u.activeOnMs = t.activeOnMs;
                u.activeOffMs = t.activeOffMs;
                u.foregroundServiceMs = t.fgsMs;
                u.launches = t.launches;
                u.lastForegroundTs = t.lastFg;
                u.usedOnPct = dropOn;
                u.usedOffPct = dropOff;
                u.usedPct = dropOn + dropOff;
                u.sampledOnMs = Math.round(sampOnMs);
                u.sampledOffMs = Math.round(sampOffMs);
                if (sampOnMs >= MIN_RATE_MS) u.rateOnPerHour = rate(dropOn, sampOnMs);
                if (sampOffMs >= MIN_RATE_MS) u.rateOffPerHour = rate(dropOff, sampOffMs);
                if (sampOnMs + sampOffMs >= MIN_RATE_MS) u.rateAvgPerHour = rate(dropOn + dropOff, sampOnMs + sampOffMs);
                res.apps.add(u);
            }
            Collections.sort(res.apps, new Comparator<AppUse>() {
                @Override public int compare(AppUse x, AppUse y) {
                    int c = Double.compare(y.usedPct, x.usedPct);
                    if (c != 0) return c;
                    c = Long.compare(y.totalActiveMs(), x.totalActiveMs());
                    if (c != 0) return c;
                    return x.pkg.compareTo(y.pkg);
                }
            });
            return res;
        }
    }

    private static final class Pkg {
        String pkg;
        long screenTimeMs, activeOnMs, activeOffMs, fgsMs, launches, lastFg;
        List<long[]> onIvs, offIvs;
    }

    private static final class Step {
        long a, b, dt;
        int drop;
    }

    // ------------------------------------------------------------------
    // History sampling and attribution helpers
    // ------------------------------------------------------------------

    /**
     * Consecutive history samples form a usable discharge step when they are unplugged,
     * close enough together and the level did not rise. Charging periods are excluded.
     */
    private static List<Step> buildSteps(List<HistoryStore.Sample> rawSamples, long ws, long we) {
        List<Step> steps = new ArrayList<>();
        if (rawSamples == null || rawSamples.size() < 2) return steps;
        List<HistoryStore.Sample> s = new ArrayList<>(rawSamples);
        Collections.sort(s, (x, y) -> Long.compare(x.ts, y.ts));
        for (int i = 1; i < s.size(); i++) {
            HistoryStore.Sample a = s.get(i - 1), b = s.get(i);
            long dt = b.ts - a.ts;
            if (dt < MIN_SAMPLE_GAP_MS || dt > MAX_SAMPLE_GAP_MS) continue;
            if (b.ts <= ws || a.ts >= we) continue;
            if (a.charging() || b.charging() || a.plugged != 0 || b.plugged != 0) continue;
            if (a.level < 0 || a.level > 100 || b.level < 0 || b.level > 100) continue;
            int drop = a.level - b.level;
            if (drop < 0) continue;
            Step st = new Step();
            st.a = a.ts; st.b = b.ts; st.dt = dt; st.drop = drop;
            steps.add(st);
        }
        return steps;
    }

    /** For each sample step, the fraction of the step covered by the merged app intervals. */
    private static void coverage(List<long[]> intervals, List<Step> steps, double[] out) {
        int n = steps.size();
        Arrays.fill(out, 0.0);
        if (intervals == null || intervals.isEmpty() || n == 0) return;
        int p = 0;
        for (int j = 0; j < n; j++) {
            Step st = steps.get(j);
            while (p < intervals.size() && intervals.get(p)[1] <= st.a) p++;
            long ov = 0;
            for (int q = p; q < intervals.size(); q++) {
                long[] iv = intervals.get(q);
                if (iv[0] >= st.b) break;
                long s = Math.max(st.a, iv[0]), e = Math.min(st.b, iv[1]);
                if (e > s) ov += e - s;
            }
            if (ov > 0) out[j] = Math.min(1.0, (double) ov / st.dt);
        }
    }

    private static List<long[]> merge(List<long[]> raw) {
        List<long[]> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        List<long[]> copy = new ArrayList<>(raw);
        Collections.sort(copy, (a, b) -> a[0] == b[0] ? Long.compare(a[1], b[1]) : Long.compare(a[0], b[0]));
        long cs = copy.get(0)[0], ce = copy.get(0)[1];
        for (int i = 1; i < copy.size(); i++) {
            long[] iv = copy.get(i);
            if (iv[0] <= ce) {
                if (iv[1] > ce) ce = iv[1];
            } else {
                out.add(new long[]{cs, ce});
                cs = iv[0]; ce = iv[1];
            }
        }
        out.add(new long[]{cs, ce});
        return out;
    }

    private static List<long[]> mergeAll(List<long[]> a, List<long[]> b) {
        List<long[]> all = new ArrayList<>(a.size() + b.size());
        all.addAll(a);
        all.addAll(b);
        return merge(all);
    }

    /** Intersection of two merged, disjoint, sorted interval lists. */
    private static List<long[]> intersect(List<long[]> a, List<long[]> b) {
        List<long[]> out = new ArrayList<>();
        int i = 0, j = 0;
        while (i < a.size() && j < b.size()) {
            long s = Math.max(a.get(i)[0], b.get(j)[0]);
            long e = Math.min(a.get(i)[1], b.get(j)[1]);
            if (e > s) out.add(new long[]{s, e});
            if (a.get(i)[1] < b.get(j)[1]) i++; else j++;
        }
        return out;
    }

    private static long totalLen(List<long[]> ivs) {
        long t = 0;
        for (long[] iv : ivs) t += Math.max(0, iv[1] - iv[0]);
        return t;
    }

    private static long overlapMillis(List<long[]> merged, long a, long b) {
        if (b <= a || merged.isEmpty()) return 0;
        int lo = 0, hi = merged.size() - 1, first = merged.size();
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (merged.get(mid)[1] > a) { first = mid; hi = mid - 1; } else lo = mid + 1;
        }
        long total = 0;
        for (int i = first; i < merged.size(); i++) {
            long[] iv = merged.get(i);
            if (iv[0] >= b) break;
            long s = Math.max(a, iv[0]), e = Math.min(b, iv[1]);
            if (e > s) total += e - s;
        }
        return total;
    }

    public static float rate(double dropPct, double trackedMs) {
        if (trackedMs <= 0) return Float.NaN;
        double r = dropPct / (trackedMs / 3600000.0);
        if (r < 0) r = 0;
        if (r > MAX_RATE_PER_HOUR) r = MAX_RATE_PER_HOUR;
        return (float) r;
    }
}