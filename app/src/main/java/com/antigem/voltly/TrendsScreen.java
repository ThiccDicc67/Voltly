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
    private LinearLayout demoNote, emptyState, dataWrap;
    private TextView demoBadge, periodTv, changeTv, legendRangeTv;
    private HistoryChartView chart;
    private StatCard statDrain, statSessions, statChargeTime, statTracked;
    private HealthScreen embeddedHealth;
    private LinearLayout chargeSection;
    private TextView chargeSummary;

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

        // Four compact 2×2 summary cards; each card carries its own context/time.
        LinearLayout statsGrid = Ui.col(a);
        LinearLayout statsTop = Ui.row(a);
        LinearLayout statsBottom = Ui.row(a);
        statDrain = addStat(statsTop, "Screen-on drain", R.drawable.ic_trends, p.accentText);
        statSessions = addStat(statsTop, "Screen-off drain", R.drawable.ic_bolt, p.arcEnd);
        statChargeTime = addStat(statsBottom, "Combined drain", R.drawable.ic_clock, p.info);
        statTracked = addStat(statsBottom, "Tracked time", R.drawable.ic_cycle, p.success);
        statsGrid.addView(statsTop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statsGrid.addView(statsBottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = Ui.dp(a, 10);
        dataWrap.addView(statsGrid, statsLp);

        // Charging section remains part of Trends; full session details live in the Charge tab.
        chargeSection = newCard(16);
        chargeSection.addView(Ui.tv(a, "Charging", 16f, 800, p.text));
        chargeSummary = Ui.body(a, "Recent charging sessions appear here.", 12f, p.muted);
        LinearLayout.LayoutParams cslp = matchWrap(6);
        chargeSection.addView(chargeSummary, cslp);
        dataWrap.addView(chargeSection);

        // Battery Health is embedded at the bottom of Trends instead of its own nav tab.
        embeddedHealth = new HealthScreen(a);
        embeddedHealth.root().removeView(embeddedHealth.content);
        TextView healthHeading = Ui.tv(a, "Battery Health", 20f, 800, p.text);
        LinearLayout.LayoutParams hhlp = matchWrap(18);
        dataWrap.addView(healthHeading, hhlp);
        dataWrap.addView(embeddedHealth.content, matchWrap(8));

        TextView foot = Ui.tv(a, "History is stored only on this device and kept for 30 days.", 11.5f, 500, p.faint);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(a, 16);
        dataWrap.addView(foot, flp);
    }

    private StatCard addStat(LinearLayout parent, String label, int iconRes, int color) {
        StatCard sc = new StatCard();
        sc.card = Ui.col(a);
        sc.card.setBackground(Ui.cardBg(p, a, 20));
        sc.card.setPadding(Ui.dp(a, 13), Ui.dp(a, 13), Ui.dp(a, 13), Ui.dp(a, 13));
        FrameLayout badge = Ui.badge(a, iconRes, color, 28, 15);
        sc.card.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30)));
        sc.value = Ui.tv(a, "—", 19f, 800, p.text);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueLp.topMargin = Ui.dp(a, 10);
        sc.card.addView(sc.value, valueLp);
        TextView title = Ui.tv(a, label, 11.5f, 700, p.muted);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(a, 3);
        sc.card.addView(title, titleLp);
        sc.sub = Ui.tv(a, "", 10f, 500, p.faint);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(a, 3);
        sc.card.addView(sc.sub, subLp);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cardLp.setMargins(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        parent.addView(sc.card, cardLp);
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
        for (SessionMath.Record rec : saved) {
            if (rec.startTs < start || rec.startTs > end) continue;
            if (!Float.isNaN(rec.onRate) && rec.screenOnMs > 0) { onDrop += rec.onRate * rec.screenOnMs / 3600000d; onMs += rec.screenOnMs; }
            if (!Float.isNaN(rec.offRate) && rec.screenOffMs > 0) { offDrop += rec.offRate * rec.screenOffMs / 3600000d; offMs += rec.screenOffMs; }
            if (!Float.isNaN(rec.avgRate) && rec.trackedMs > 0) { allDrop += rec.avgRate * rec.trackedMs / 3600000d; allMs += rec.trackedMs; }
        }
        float onRate = onMs > 0 ? (float)(onDrop * 3600000d / onMs) : Float.NaN;
        float offRate = offMs > 0 ? (float)(offDrop * 3600000d / offMs) : Float.NaN;
        float allRate = allMs > 0 ? (float)(allDrop * 3600000d / allMs) : an.avgDrainPerHour;
        statDrain.value.setText(Float.isNaN(onRate) ? "—" : String.format(Locale.US, "%.1f%%/h", onRate));
        statDrain.sub.setText(onMs > 0 ? AppUsageUi.fmtDur(onMs) + " screen-on" : "Usage access needed");
        statSessions.value.setText(Float.isNaN(offRate) ? "—" : String.format(Locale.US, "%.1f%%/h", offRate));
        statSessions.sub.setText(offMs > 0 ? AppUsageUi.fmtDur(offMs) + " screen-off" : "Usage access needed");
        statChargeTime.value.setText(Float.isNaN(allRate) ? "—" : String.format(Locale.US, "%.1f%%/h", allRate));
        statChargeTime.sub.setText(allMs > 0 ? AppUsageUi.fmtDur(allMs) + " combined" : "unplugged estimate");
        statTracked.value.setText(AppUsageUi.fmtDur(allMs > 0 ? allMs : onMs + offMs));
        statTracked.sub.setText(saved.size() + " sessions in this period");
        int chargeCount = 0;
        long chargeGain = 0;
        for (HistoryStore.Sample sample : an.samples) { if (sample.charging()) chargeCount++; }
        chargeSummary.setText(an.sessions.size() + " charge sessions · " + chargeCount + " charging readings · " + (Float.isNaN(an.avgChargePower) ? "—" : String.format(Locale.US, "%.1f W average", an.avgChargePower)));
        embeddedHealth.onShow();
        if (a.snapshot != null) embeddedHealth.refresh(a.snapshot);
    }

    @Override public void refresh(BatterySnapshot s) {
        if (embeddedHealth != null) embeddedHealth.refresh(s);
    }
}