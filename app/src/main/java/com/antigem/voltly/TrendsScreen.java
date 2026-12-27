package com.antigem.voltly;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** History charts, aggregates and recent charging sessions. */
public class TrendsScreen extends Screen {
    private static final long[] RANGES = {3L * 24 * 60 * 60 * 1000, 7L * 24 * 60 * 60 * 1000, Long.MAX_VALUE};
    private static final String[] RANGE_NAMES = {"3D", "7D", "ALL"};
    private static final String[] RANGE_LABELS = {"Last 3 days", "Last 7 days", "All recorded sessions"};

    private int range = 1;
    private int loadSeq = 0;
    private long lastLoadedAt = 0L;
    private int loadedRange = -1;
    private boolean loadedDemo = false;
    private HistoryMath.Analysis lastAnalysis;

    private final TextView[] chips = new TextView[3];
    private LinearLayout demoNote, emptyState, dataWrap, sessionsContainer;
    private TextView demoBadge, periodTv, changeTv, legendRangeTv, sessionsEmpty;
    private HistoryChartView chart;
    private StatCard statDrain, statSessions, statChargeTime, statPeak;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private static class StatCard {
        LinearLayout card;
        TextView value, sub;
    }

    public TrendsScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        // Header with optional demo badge
        LinearLayout header = Ui.row(a);
        LinearLayout titleCol = Ui.col(a);
        titleCol.addView(Ui.tv(a, "Trends", 28f, 800, p.text));
        TextView sub = Ui.body(a, "How your battery has been treating you.", 13.5f, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 5);
        titleCol.addView(sub, slp);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        demoBadge = Ui.pill(a, "DEMO DATA", p.warning, p.warningSoft);
        demoBadge.setVisibility(View.GONE);
        header.addView(demoBadge);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Ui.dp(a, 18);
        content.addView(header, hlp);

        // Range segmented control
        LinearLayout seg = Ui.row(a);
        seg.setBackground(Ui.round(p.surface2, 18, a));
        seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.tv(a, RANGE_NAMES[i], 12.5f, 700, p.muted);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (range == idx) return;
                range = idx;
                updateChipStyles();
                load();
            });
            seg.addView(chip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            chips[i] = chip;
        }
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.bottomMargin = Ui.dp(a, 14);
        content.addView(seg, segLp);
        updateChipStyles();

        demoNote = Ui.col(a);
        demoNote.setBackground(Ui.round(p.warningSoft, 16, a));
        demoNote.setPadding(Ui.dp(a, 13), Ui.dp(a, 11), Ui.dp(a, 13), Ui.dp(a, 11));
        TextView noteTv = Ui.body(a, "You're previewing generated sample readings, not your real battery. Turn demo data off anytime in Settings.", 11.5f, p.warning);
        demoNote.addView(noteTv);
        LinearLayout.LayoutParams dnlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dnlp.bottomMargin = Ui.dp(a, 14);
        demoNote.setVisibility(View.GONE);
        content.addView(demoNote, dnlp);

        // Empty state
        emptyState = Ui.col(a);
        emptyState.setBackground(Ui.cardBg(p, a));
        emptyState.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyState.setPadding(Ui.dp(a, 22), Ui.dp(a, 30), Ui.dp(a, 22), Ui.dp(a, 26));
        FrameLayout bigBadge = Ui.badge(a, R.drawable.ic_trends, p.accentText, 64, 32);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(Ui.dp(a, 64), Ui.dp(a, 64));
        bblp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyState.addView(bigBadge, bblp);

        TextView et = Ui.tv(a, "No history yet", 20f, 800, p.text);
        et.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etlp.topMargin = Ui.dp(a, 18);
        etlp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyState.addView(et, etlp);

        TextView eb = Ui.body(a, "Voltly starts charting as soon as it logs its first reading. Turn on the background monitor for continuous tracking, or preview the experience with sample history.", 13f, p.muted);
        eb.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams eblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eblp.topMargin = Ui.dp(a, 8);
        emptyState.addView(eb, eblp);

        LinearLayout btnRow = Ui.row(a);
        TextView primary = Ui.tv(a, "Enable background monitor", 12.5f, 700, p.onAccent);
        primary.setGravity(Gravity.CENTER);
        primary.setPadding(Ui.dp(a, 10), Ui.dp(a, 13), Ui.dp(a, 10), Ui.dp(a, 13));
        primary.setBackground(Ui.ripple(Ui.round(p.accent, 16, a), Ui.alpha(p.onAccent, 60)));
        primary.setClickable(true);
        primary.setOnClickListener(v -> a.requestMonitorEnable());
        btnRow.addView(primary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView ghost = Ui.tv(a, "Try demo history", 12.5f, 700, p.text);
        ghost.setGravity(Gravity.CENTER);
        ghost.setPadding(Ui.dp(a, 10), Ui.dp(a, 13), Ui.dp(a, 10), Ui.dp(a, 13));
        ghost.setBackground(Ui.ripple(Ui.round(p.surface2, 16, a), Ui.alpha(p.accent, 50)));
        ghost.setClickable(true);
        ghost.setOnClickListener(v -> {
            prefs.setDemoHistory(true);
            a.recreate();
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        glp.leftMargin = Ui.dp(a, 8);
        btnRow.addView(ghost, glp);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = Ui.dp(a, 20);
        emptyState.addView(btnRow, brlp);
        content.addView(emptyState);
        emptyState.setVisibility(View.GONE);

        // Data area
        dataWrap = Ui.col(a);
        dataWrap.setVisibility(View.GONE);
        content.addView(dataWrap);

        // Chart card
        LinearLayout chartCard = Ui.col(a);
        chartCard.setBackground(Ui.cardBg(p, a));
        chartCard.setPadding(Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 16));
        LinearLayout chartHead = Ui.row(a);
        LinearLayout chartTitles = Ui.col(a);
        chartTitles.addView(Ui.tv(a, "Battery level", 15.5f, 700, p.text));
        periodTv = Ui.tv(a, RANGE_LABELS[range], 11.5f, 500, p.muted);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.topMargin = Ui.dp(a, 3);
        chartTitles.addView(periodTv, ptlp);
        chartHead.addView(chartTitles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        changeTv = Ui.tv(a, "—", 12f, 700, p.accentText);
        changeTv.setPadding(Ui.dp(a, 11), Ui.dp(a, 6), Ui.dp(a, 11), Ui.dp(a, 6));
        changeTv.setBackground(Ui.round(p.accentSoft, 100, a));
        chartHead.addView(changeTv);
        chartCard.addView(chartHead);

        chart = new HistoryChartView(a, p);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 228));
        clp.topMargin = Ui.dp(a, 12);
        chartCard.addView(chart, clp);

        LinearLayout legend = Ui.row(a);
        View dot1 = new View(a);
        dot1.setBackground(Ui.round(p.arcStart, 100, a));
        legend.addView(dot1, new LinearLayout.LayoutParams(Ui.dp(a, 8), Ui.dp(a, 8)));
        TextView l1 = Ui.tv(a, "Battery level", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams l1lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l1lp.leftMargin = Ui.dp(a, 6);
        legend.addView(l1, l1lp);
        View dot2 = new View(a);
        dot2.setBackground(Ui.round(Ui.alpha(p.arcEnd, 190), 3, a));
        LinearLayout.LayoutParams d2lp = new LinearLayout.LayoutParams(Ui.dp(a, 10), Ui.dp(a, 14));
        d2lp.leftMargin = Ui.dp(a, 16);
        legend.addView(dot2, d2lp);
        TextView l2 = Ui.tv(a, "Charging", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams l2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2lp.leftMargin = Ui.dp(a, 6);
        legend.addView(l2, l2lp);
        legend.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        legendRangeTv = Ui.tv(a, "", 11.5f, 600, p.muted);
        legend.addView(legendRangeTv);
        LinearLayout.LayoutParams leglp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        leglp.topMargin = Ui.dp(a, 8);
        chartCard.addView(legend, leglp);
        dataWrap.addView(chartCard);

        // Aggregate stats
        LinearLayout statRow1 = Ui.row(a);
        statDrain = addStat(statRow1, "Screen-on drain", R.drawable.ic_trends, p.accentText);
        statSessions = addStat(statRow1, "Screen-off drain", R.drawable.ic_bolt, p.arcEnd);
        LinearLayout.LayoutParams s1lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        s1lp.topMargin = Ui.dp(a, 12);
        statRow1.setLayoutParams(s1lp);
        dataWrap.addView(statRow1);

        LinearLayout statRow2 = Ui.row(a);
        statChargeTime = addStat(statRow2, "Combined drain", R.drawable.ic_clock, p.info);
        statPeak = addStat(statRow2, "Charge sessions", R.drawable.ic_battery, p.warning);
        LinearLayout.LayoutParams s2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        s2lp.topMargin = Ui.dp(a, 12);
        statRow2.setLayoutParams(s2lp);
        dataWrap.addView(statRow2);

        // Sessions card
        LinearLayout sessCard = Ui.col(a);
        sessCard.setBackground(Ui.cardBg(p, a));
        sessCard.setPadding(Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18));
        sessCard.addView(Ui.tv(a, "Recent charge sessions", 15.5f, 700, p.text));
        TextView sessSub = Ui.tv(a, "From plug-in to unplug", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sslp.topMargin = Ui.dp(a, 3);
        sessCard.addView(sessSub, sslp);
        sessionsContainer = Ui.col(a);
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sclp.topMargin = Ui.dp(a, 10);
        sessCard.addView(sessionsContainer, sclp);
        sessionsEmpty = Ui.tv(a, "No charging sessions in this period yet.", 12.5f, 500, p.muted);
        sessCard.addView(sessionsEmpty);
        LinearLayout.LayoutParams sessLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sessLp.topMargin = Ui.dp(a, 14);
        dataWrap.addView(sessCard, sessLp);

        TextView foot = Ui.tv(a, "History is stored only on this device and kept for 30 days.", 11.5f, 500, p.faint);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(a, 16);
        dataWrap.addView(foot, flp);
    }

    private StatCard addStat(LinearLayout parent, String label, int iconRes, int color) {
        StatCard sc = new StatCard();
        sc.card = Ui.col(a);
        sc.card.setBackground(Ui.cardBg(p, a, 22));
        sc.card.setPadding(Ui.dp(a, 15), Ui.dp(a, 15), Ui.dp(a, 15), Ui.dp(a, 15));
        LinearLayout top = Ui.row(a);
        top.addView(Ui.tv(a, label, 11.5f, 600, p.muted), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout badge = Ui.badge(a, iconRes, color, 28, 15);
        top.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 28)));
        sc.card.addView(top);
        sc.value = Ui.tv(a, "—", 23f, 800, p.text);
        sc.value.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(a, 10);
        sc.card.addView(sc.value, vlp);
        sc.sub = Ui.tv(a, "", 10.5f, 500, p.faint);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 5);
        sc.card.addView(sc.sub, slp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(a, 6);
        lp.rightMargin = Ui.dp(a, 6);
        parent.addView(sc.card, lp);
        return sc;
    }

    private void updateChipStyles() {
        for (int i = 0; i < 3; i++) {
            boolean selected = i == range;
            chips[i].setTextColor(selected ? p.onAccent : p.muted);
            chips[i].setBackground(selected ? Ui.round(p.accent, 14, a) : null);
        }
    }

    public void invalidateData() {
        lastLoadedAt = 0L;
        lastAnalysis = null;
        loadedRange = -1;
    }

    @Override public void onShow() {
        boolean demo = prefs.demoHistory();
        long now = System.currentTimeMillis();
        if (lastAnalysis == null || loadedRange != range || loadedDemo != demo || now - lastLoadedAt > 20_000L) load();
    }

    private void load() {
        final int token = ++loadSeq;
        final int myRange = range;
        final boolean demo = prefs.demoHistory();
        final long end = System.currentTimeMillis();
        final long start = RANGES[myRange] == Long.MAX_VALUE ? 0L : end - RANGES[myRange];
        loadedRange = myRange;
        loadedDemo = demo;
        lastLoadedAt = end;
        executor.execute(() -> {
            List<HistoryStore.Sample> data;
            List<SessionMath.Record> savedSessions;
            if (demo) { data = DemoData.generate(end); savedSessions = java.util.Collections.emptyList(); }
            else {
                data = HistoryStore.get(a).querySince(start > 60_000L ? start - 60_000L : 0L);
                savedSessions = HistoryStore.get(a).loadSessions();
            }
            final HistoryMath.Analysis analysis = HistoryMath.analyze(data, start, end);
            final List<SessionMath.Record> sessionData = savedSessions;
            main.post(() -> {
                if (a.isFinishing() || a.isDestroyed() || token != loadSeq) return;
                lastAnalysis = analysis;
                render(analysis, sessionData, start, end, myRange, demo);
            });
        });
    }

    private void render(HistoryMath.Analysis an, List<SessionMath.Record> saved, long start, long end, int r, boolean demo) {
        demoBadge.setVisibility(demo ? View.VISIBLE : View.GONE);
        demoNote.setVisibility(demo ? View.VISIBLE : View.GONE);
        boolean empty = an.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        dataWrap.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        periodTv.setText(RANGE_LABELS[r]);
        String[] labels;
        if (r == 2) {
            labels = new String[]{Ui.fmtDateShort(start), Ui.fmtDateShort((start + end) / 2), "Now"};
        } else {
            labels = new String[]{Ui.fmtTime(start), Ui.fmtTime((start + end) / 2), "Now"};
        }
        chart.setData(an.samples, start, end, labels);

        int change = an.endLevel - an.startLevel;
        changeTv.setText((change >= 0 ? "↑ " : "↓ ") + Math.abs(change) + "%");
        changeTv.setTextColor(change >= 0 ? p.accentText : p.warning);
        changeTv.setBackground(Ui.round(change >= 0 ? p.accentSoft : p.warningSoft, 100, a));

        legendRangeTv.setText(an.minLevel + "% – " + an.maxLevel + "%");

        // Drain cards use the app/session estimates already recorded by Usage access.
        
        double onDrop = 0, offDrop = 0, allDrop = 0;
        long onMs = 0, offMs = 0, allMs = 0;
        int sessionCount = 0;
        for (SessionMath.Record rec : saved) {
            if (rec.startTs < start || rec.startTs > end) continue;
            sessionCount++;
            if (!Float.isNaN(rec.onRate) && rec.screenOnMs > 0) { onDrop += rec.onRate * rec.screenOnMs / 3600000d; onMs += rec.screenOnMs; }
            if (!Float.isNaN(rec.offRate) && rec.screenOffMs > 0) { offDrop += rec.offRate * rec.screenOffMs / 3600000d; offMs += rec.screenOffMs; }
            if (!Float.isNaN(rec.avgRate) && rec.trackedMs > 0) { allDrop += rec.avgRate * rec.trackedMs / 3600000d; allMs += rec.trackedMs; }
        }
        float onRate = onMs > 0 ? (float)(onDrop * 3600000d / onMs) : Float.NaN;
        float offRate = offMs > 0 ? (float)(offDrop * 3600000d / offMs) : Float.NaN;
        float allRate = allMs > 0 ? (float)(allDrop * 3600000d / allMs) : an.avgDrainPerHour;
        statDrain.value.setText(Float.isNaN(onRate) ? "—" : String.format(Locale.US, "%.1f%%/h", onRate));
        statDrain.sub.setText(onMs > 0 ? "while screen is on" : "requires Usage access");
        statSessions.value.setText(Float.isNaN(offRate) ? "—" : String.format(Locale.US, "%.1f%%/h", offRate));
        statSessions.sub.setText(offMs > 0 ? "while screen is off" : "requires Usage access");
        statChargeTime.value.setText(Float.isNaN(allRate) ? "—" : String.format(Locale.US, "%.1f%%/h", allRate));
        statChargeTime.sub.setText(allMs > 0 ? "combined weighted drain" : "overall unplugged estimate");
        statPeak.value.setText(String.valueOf(sessionCount));
        statPeak.sub.setText("charge sessions in this period");

        sessionsContainer.removeAllViews();
        if (an.sessions.isEmpty()) {
            sessionsEmpty.setVisibility(View.VISIBLE);
        } else {
            sessionsEmpty.setVisibility(View.GONE);
            int count = Math.min(3, an.sessions.size());
            for (int i = 0; i < count; i++) {
                HistoryMath.Session s = an.sessions.get(i);
                LinearLayout row = Ui.row(a);
                FrameLayout badge = Ui.badge(a, R.drawable.ic_bolt, p.accentText, 36, 19);
                row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
                LinearLayout col = Ui.col(a);
                TextView title = Ui.tv(a, s.startLevel + "%  →  " + s.endLevel + "%", 14f, 700, p.text);
                col.addView(title);
                String when = (isToday(s.startTs) ? "Today, " : Ui.fmtDayTime(s.startTs) + " • ");
                if (isToday(s.startTs)) when = "Today, " + Ui.fmtTime(s.startTs);
                String subText = when + " • " + Ui.fmtDuration(s.durationMs() > 0 ? s.durationMs() : 1);
                TextView subTv = Ui.tv(a, subText, 11.5f, 500, p.muted);
                LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                stlp.topMargin = Ui.dp(a, 3);
                col.addView(subTv, stlp);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Ui.dp(a, 11);
                row.addView(col, clp);
                LinearLayout right = Ui.col(a);
                right.setGravity(Gravity.END);
                int gain = s.gain();
                right.addView(Ui.tv(a, gain > 0 ? "+" + gain + "%" : "Full", 14f, 700, p.accentText));
                TextView avg = Ui.tv(a, Float.isNaN(s.avgPower) ? "" : Ui.fmtPowerShort(s.avgPower) + " avg", 10.5f, 500, p.faint);
                LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                avlp.topMargin = Ui.dp(a, 3);
                right.addView(avg, avlp);
                row.addView(right);
                LinearLayout details = Ui.col(a);
                details.setVisibility(View.GONE);
                details.setPadding(Ui.dp(a, 47), Ui.dp(a, 9), 0, 0);
                String duration = Ui.fmtDuration(s.durationMs());
                details.addView(Ui.tv(a, "Start: " + Ui.fmtDayTime(s.startTs), 11.5f, 500, p.muted));
                details.addView(Ui.tv(a, "End: " + Ui.fmtDayTime(s.endTs) + "  •  Duration: " + duration, 11.5f, 500, p.muted));
                details.addView(Ui.tv(a, "Maximum temperature: " + (Float.isNaN(s.maxTemp) ? "—" : Ui.fmtTemp(s.maxTemp, prefs.fahrenheit())), 11.5f, 500, p.muted));
                details.addView(Ui.tv(a, "Wattage: avg " + (Float.isNaN(s.avgPower) ? "—" : Ui.fmtPowerShort(s.avgPower)) + "  •  max " + (Float.isNaN(s.maxPower) ? "—" : Ui.fmtPowerShort(s.maxPower)), 11.5f, 500, p.muted));
                row.setClickable(true);
                row.setOnClickListener(v -> details.setVisibility(details.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
                LinearLayout item = Ui.col(a);
                item.addView(row);
                item.addView(details);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = Ui.dp(a, 14);
                sessionsContainer.addView(item, rlp);
            }
        }
    }

    private static boolean isToday(long ts) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(ts);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    @Override public void refresh(BatterySnapshot s) { }
}