package com.antigem.voltly;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Apps tab: per-app battery drain estimated from Android usage events and Voltly's own
 * battery history. Shows whole-device screen-on / screen-off / average drain, a sortable
 * app list, and a detail sheet per app with screen-on drain, screen-off drain and the
 * combined average.
 */
public class AppsScreen extends Screen {
    private static final long AUTO_RELOAD_MS = 15_000L;
    private static final String NO_HISTORY = "Needs 10+ min of unplugged history";
    private static final String FOOTER =
            "Rates are estimates. Voltly shares each recorded battery-level drop in your history between the apps " +
            "that were active at that moment — on screen in the foreground, or off screen through a foreground " +
            "service. Android doesn't give third-party apps exact per-app battery counters. Charging periods are " +
            "excluded, and usage data never leaves this device.";

    private int range = UsageCollector.RANGE_24H;
    private int sortMode = 0; // 0 = amount drained, 1 = drain speed, 2 = launches
    private boolean sortAscending = false;

    private int loadSeq = 0;
    private boolean loading = false;
    private int reqRange = -1;
    private boolean reqDemo = false;

    private UsageMath.Result result;
    private int resultRange = -1;
    private boolean resultDemo = false;
    private long resultAt = 0L;
    private Map<String, UsageCollector.AppMeta> meta = new HashMap<>();
    private final HashMap<String, UsageCollector.AppMeta> metaCache = new HashMap<>();
    private boolean hasAccess = false;
    private int lastRenderedCap = Integer.MIN_VALUE;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    // Header & states
    private TextView demoBadge, updatedTv, sortHeadingTv;
    private LinearLayout rangeWrap, permCard, demoNote, loadingCard, dataWrap, emptyCard;
    private final TextView[] rangeChips = new TextView[3];
    private final TextView[] sortChips = new TextView[3];
    private TextView sortDirection;

    // Summary KPIs
    private TextView kpiOnVal, kpiOnSub, kpiOffVal, kpiOffSub, kpiAvgVal, kpiAvgSub, summaryNote;

    // Apps list
    private LinearLayout appsHeader, appsCard, appsContainer;
    private LinearLayout appsPanel, historyPanel;
    private HistoryScreen historyScreen;
    private TextView historyTab, appsTab;

    public AppsScreen(MainActivity a) {
        super(a);
        build();
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private void build() {
        // History is the left subtab; Apps remains the default view.
        LinearLayout subTabs = Ui.row(a);
        subTabs.setBackground(Ui.round(p.surface2, 18, a));
        subTabs.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        appsTab = Ui.tv(a, "Apps", 12.5f, 700, p.onAccent);
        historyTab = Ui.tv(a, "History", 12.5f, 700, p.muted);
        for (TextView tab : new TextView[]{historyTab, appsTab}) {
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            subTabs.addView(tab, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        appsTab.setOnClickListener(v -> showSubtab(false));
        historyTab.setOnClickListener(v -> showSubtab(true));
        content.addView(subTabs, matchWrap(0));
        appsPanel = Ui.col(a);
        historyPanel = Ui.col(a);
        content.addView(appsPanel);
        content.addView(historyPanel);
        historyPanel.setVisibility(View.GONE);
        historyScreen = new HistoryScreen(a);
        historyScreen.root().removeView(historyScreen.content);
        historyPanel.addView(historyScreen.content);
        final float[] swipeStart = new float[2];
        scroll.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) { swipeStart[0] = ev.getX(); swipeStart[1] = ev.getY(); }
            else if (ev.getAction() == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - swipeStart[0], dy = ev.getY() - swipeStart[1];
                if (Math.abs(dx) > Ui.dp(a, 64) && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    showSubtab(dx < 0);
                }
            }
            return false;
        });

        // Header
        LinearLayout header = Ui.row(a);
        LinearLayout titleCol = Ui.col(a);
        titleCol.addView(Ui.tv(a, "App usage", 28f, 800, p.text));
        TextView sub = Ui.body(a, "Estimated drain for each app, from your own battery history.", 13.5f, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 5);
        titleCol.addView(sub, slp);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        demoBadge = Ui.pill(a, "DEMO DATA", p.warning, p.warningSoft);
        demoBadge.setVisibility(View.GONE);
        header.addView(demoBadge);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Ui.dp(a, 18);
        appsPanel.addView(header, hlp);

        // Range selector
        LinearLayout seg = Ui.row(a);
        seg.setBackground(Ui.round(p.surface2, 18, a));
        seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        for (int i = 0; i < rangeChips.length; i++) {
            final int idx = i;
            TextView chip = Ui.tv(a, UsageCollector.RANGE_NAMES[i], 12.5f, 700, p.muted);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (range == idx) return;
                range = idx;
                styleRangeChips();
                if (prefs.demoHistory() || hasAccess) load(); else applyState();
            });
            seg.addView(chip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            rangeChips[i] = chip;
        }
        rangeWrap = seg;
        LinearLayout.LayoutParams rglp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rglp.bottomMargin = Ui.dp(a, 14);
        appsPanel.addView(rangeWrap, rglp);
        styleRangeChips();

        buildPermissionCard();
        buildDemoNote();
        buildLoadingCard();
        buildDataArea();

        applyState();
    }

    public void reloadHistory() { if (historyScreen != null) historyScreen.reload(); }

    private void showSubtab(boolean history) {
        appsPanel.setVisibility(history ? View.GONE : View.VISIBLE);
        historyPanel.setVisibility(history ? View.VISIBLE : View.GONE);
        historyTab.setTextColor(history ? p.onAccent : p.muted);
        historyTab.setBackground(history ? Ui.round(p.accent, 14, a) : null);
        appsTab.setTextColor(history ? p.muted : p.onAccent);
        appsTab.setBackground(history ? null : Ui.round(p.accent, 14, a));
        if (history) historyScreen.onShow();
    }

    private void buildPermissionCard() {
        permCard = newCard(0);
        LinearLayout head = Ui.row(a);
        head.addView(Ui.badge(a, R.drawable.ic_apps, p.info, 40, 21), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, "Allow usage access", 16f, 700, p.text));
        TextView sub = Ui.tv(a, "Voltly needs Android's Usage access to see which apps were active.", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        head.addView(col, clp);
        permCard.addView(head);

        TextView body = Ui.body(a, "Android keeps per-app screen time and foreground activity behind a special permission. " +
                "With Usage access, Voltly estimates each app's drain (%/h) from your own battery history. " +
                "Usage data is read on this device and never leaves your phone.", 12.5f, p.muted);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(a, 12);
        permCard.addView(body, blp);

        TextView button = Ui.tv(a, "Open usage access settings", 13.5f, 700, p.onAccent);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, Ui.dp(a, 13), 0, Ui.dp(a, 13));
        button.setBackground(Ui.ripple(Ui.round(p.accent, 16, a), Ui.alpha(p.onAccent, 60)));
        button.setClickable(true);
        button.setOnClickListener(v -> Ui.openUsageAccessSettings(a));
        LinearLayout.LayoutParams btnlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnlp.topMargin = Ui.dp(a, 16);
        permCard.addView(button, btnlp);

        TextView hint = Ui.body(a, "Choose Voltly in the list and allow usage access, then come back — this tab refreshes by itself.", 11f, p.faint);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(a, 10);
        permCard.addView(hint, hlp);
        appsPanel.addView(permCard);
    }

    private void buildDemoNote() {
        demoNote = Ui.col(a);
        demoNote.setBackground(Ui.round(p.warningSoft, 16, a));
        demoNote.setPadding(Ui.dp(a, 13), Ui.dp(a, 11), Ui.dp(a, 13), Ui.dp(a, 11));
        demoNote.addView(Ui.body(a, "You're previewing generated sample app usage. Turn demo data off anytime in Settings.", 11.5f, p.warning));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(a, 14);
        demoNote.setVisibility(View.GONE);
        appsPanel.addView(demoNote, lp);
    }

    private void buildLoadingCard() {
        loadingCard = newCard(0);
        LinearLayout row = Ui.row(a);
        row.addView(Ui.badge(a, R.drawable.ic_activity, p.accentText, 38, 20), new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, "Reading app usage…", 15f, 700, p.text));
        TextView sub = Ui.body(a, "Matching Android usage events with your battery history.", 11.5f, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        row.addView(col, clp);
        loadingCard.addView(row);
        appsPanel.addView(loadingCard);
    }

    private void buildDataArea() {
        dataWrap = Ui.col(a);
        dataWrap.setVisibility(View.GONE);

        // ----- Whole-device drain summary -----
        LinearLayout summary = newCard(0);
        LinearLayout sumHead = Ui.row(a);
        LinearLayout sumCol = Ui.col(a);
        sumCol.addView(Ui.tv(a, "Battery drain", 15.5f, 700, p.text));
        TextView sumSub = Ui.tv(a, "Whole device, from your battery history", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sslp.topMargin = Ui.dp(a, 3);
        sumCol.addView(sumSub, sslp);
        sumHead.addView(sumCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updatedTv = Ui.tv(a, "Refresh", 11f, 700, p.muted);
        updatedTv.setGravity(Gravity.CENTER);
        updatedTv.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6));
        updatedTv.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 100, a), Ui.alpha(p.accent, 70)));
        updatedTv.setClickable(true);
        updatedTv.setOnClickListener(v -> load());
        sumHead.addView(updatedTv);
        summary.addView(sumHead);

        LinearLayout kpis = Ui.row(a);
        kpis.setGravity(Gravity.TOP);
        kpiOnVal = addKpi(kpis, "SCREEN ON");
        kpiOnSub = lastKpiSub;
        addKpiDivider(kpis);
        kpiOffVal = addKpi(kpis, "SCREEN OFF");
        kpiOffSub = lastKpiSub;
        addKpiDivider(kpis);
        kpiAvgVal = addKpi(kpis, "COMBINED");
        kpiAvgSub = lastKpiSub;
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = Ui.dp(a, 14);
        summary.addView(kpis, klp);

        summaryNote = Ui.body(a, "Rates appear after 10+ minutes of unplugged battery history. Screen time still works without it.", 11.5f, p.faint);
        LinearLayout.LayoutParams snlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        snlp.topMargin = Ui.dp(a, 12);
        summaryNote.setVisibility(View.GONE);
        summary.addView(summaryNote, snlp);
        dataWrap.addView(summary);

        // ----- Apps header with sort chips -----
        appsHeader = Ui.row(a);
        sortHeadingTv = Ui.sectionLabel(a, "Apps", p);
        appsHeader.addView(sortHeadingTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout sortWrap = Ui.row(a);
        sortWrap.setBackground(Ui.round(p.surface2, 100, a));
        sortWrap.setPadding(Ui.dp(a, 3), Ui.dp(a, 3), Ui.dp(a, 3), Ui.dp(a, 3));
        String[] sortLabels = {"Drain", "Rate", "Opens"};
        for (int i = 0; i < sortLabels.length; i++) {
            final int idx = i;
            TextView chip = Ui.tv(a, sortLabels[i], 10.5f, 700, p.muted);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6));
            chip.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 100, a), Ui.alpha(p.accent, 60)));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (sortMode == idx) return;
                sortMode = idx;
                styleSortChips();
                if (result != null) renderAppsList();
            });
            sortWrap.addView(chip);
            sortChips[i] = chip;
        }
        sortDirection = Ui.tv(a, "↓", 13f, 800, p.muted);
        sortDirection.setGravity(Gravity.CENTER);
        sortDirection.setPadding(Ui.dp(a, 9), Ui.dp(a, 5), Ui.dp(a, 9), Ui.dp(a, 5));
        sortDirection.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 100, a), Ui.alpha(p.accent, 60)));
        sortDirection.setOnClickListener(v -> {
            sortAscending = !sortAscending;
            styleSortChips();
            if (result != null) renderAppsList();
        });
        sortWrap.addView(sortDirection);
        appsHeader.addView(sortWrap);
        LinearLayout.LayoutParams ahlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ahlp.topMargin = Ui.dp(a, 20);
        ahlp.bottomMargin = Ui.dp(a, 9);
        ahlp.leftMargin = Ui.dp(a, 4);
        dataWrap.addView(appsHeader, ahlp);
        styleSortChips();

        // ----- Apps list card -----
        appsCard = Ui.col(a);
        appsCard.setBackground(Ui.cardBg(p, a));
        appsCard.setPadding(Ui.dp(a, 18), Ui.dp(a, 5), Ui.dp(a, 18), Ui.dp(a, 5));
        appsContainer = Ui.col(a);
        appsCard.addView(appsContainer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dataWrap.addView(appsCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ----- Empty state -----
        emptyCard = newCard(0);
        emptyCard.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyCard.setPadding(Ui.dp(a, 22), Ui.dp(a, 26), Ui.dp(a, 22), Ui.dp(a, 24));
        FrameLayout bigBadge = Ui.badge(a, R.drawable.ic_apps, p.accentText, 60, 30);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(Ui.dp(a, 60), Ui.dp(a, 60));
        bblp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyCard.addView(bigBadge, bblp);
        TextView et = Ui.tv(a, "No app activity yet", 18f, 800, p.text);
        et.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etlp.topMargin = Ui.dp(a, 14);
        etlp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyCard.addView(et, etlp);
        TextView eb = Ui.body(a, "Android hasn't recorded any app usage in this period yet. Open a few apps, then refresh. " +
                "If you just granted Usage access, give Android a moment to start collecting events.", 12.5f, p.muted);
        eb.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams eblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eblp.topMargin = Ui.dp(a, 8);
        emptyCard.addView(eb, eblp);
        TextView refresh = Ui.tv(a, "Refresh", 13f, 700, p.onAccent);
        refresh.setGravity(Gravity.CENTER);
        refresh.setPadding(Ui.dp(a, 28), Ui.dp(a, 12), Ui.dp(a, 28), Ui.dp(a, 12));
        refresh.setBackground(Ui.ripple(Ui.round(p.accent, 16, a), Ui.alpha(p.onAccent, 60)));
        refresh.setClickable(true);
        refresh.setOnClickListener(v -> load());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 16);
        emptyCard.addView(refresh, rlp);
        emptyCard.setVisibility(View.GONE);
        dataWrap.addView(emptyCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView foot = Ui.body(a, FOOTER, 11.5f, p.faint);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(a, 16);
        dataWrap.addView(foot, flp);

        appsPanel.addView(dataWrap);
    }

    private TextView lastKpiSub;

    private TextView addKpi(LinearLayout parent, String label) {
        LinearLayout col = Ui.col(a);
        TextView lab = Ui.tv(a, label, 9.5f, 700, p.faint);
        lab.setLetterSpacing(0.1f);
        col.addView(lab);
        TextView val = Ui.tv(a, "—", 17.5f, 800, p.text);
        val.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(a, 5);
        col.addView(val, vlp);
        TextView sub = Ui.tv(a, "", 10f, 500, p.faint);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 4);
        col.addView(sub, slp);
        parent.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        lastKpiSub = sub;
        return val;
    }

    private void addKpiDivider(LinearLayout parent) {
        View v = new View(a);
        v.setBackgroundColor(p.strokeSoft);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(a, 1), Ui.dp(a, 44));
        lp.leftMargin = Ui.dp(a, 10);
        lp.rightMargin = Ui.dp(a, 10);
        lp.topMargin = Ui.dp(a, 2);
        parent.addView(v, lp);
    }

    private void styleRangeChips() {
        for (int i = 0; i < rangeChips.length; i++) {
            boolean on = i == range;
            rangeChips[i].setTextColor(on ? p.onAccent : p.muted);
            rangeChips[i].setBackground(on ? Ui.round(p.accent, 14, a) : null);
        }
    }

    private void styleSortChips() {
        for (int i = 0; i < sortChips.length; i++) {
            boolean on = i == sortMode;
            sortChips[i].setTextColor(on ? p.onAccent : p.muted);
            sortChips[i].setBackground(Ui.ripple(Ui.round(on ? p.accent : Color.TRANSPARENT, 100, a), Ui.alpha(p.accent, 60)));
        }
        if (sortDirection != null) {
            sortDirection.setText(sortAscending ? "↑" : "↓");
            sortDirection.setTextColor(p.muted);
        }
    }

    // ------------------------------------------------------------------
    // State & loading
    // ------------------------------------------------------------------

    @Override public void onShow() {
        boolean demo = prefs.demoHistory();
        boolean granted = UsageCollector.hasUsageAccess(a);
        hasAccess = granted;
        boolean effective = demo || granted;
        long now = System.currentTimeMillis();
        if (!effective) {
            cancelLoading();
            applyState();
            return;
        }
        if (loading && reqRange == range && reqDemo == demo) {
            applyState();
            return;
        }
        boolean stale = result == null || resultRange != range || resultDemo != demo || now - resultAt > AUTO_RELOAD_MS;
        if (stale) load(); else applyState();
    }

    @Override public void refresh(BatterySnapshot s) {
        if (a.isFinishing()) return;
        boolean demo = prefs.demoHistory();
        boolean granted = UsageCollector.hasUsageAccess(a);
        boolean wasAccess = hasAccess;
        hasAccess = granted;
        boolean effective = demo || granted;
        if (!effective) {
            cancelLoading();
            applyState();
            return;
        }
        boolean accessRegained = granted && !wasAccess && result != null && !resultDemo;
        boolean fresh = result != null && resultRange == range && resultDemo == demo && !accessRegained;
        if (!fresh) {
            if (!(loading && reqRange == range && reqDemo == demo)) load();
            else applyState();
            return;
        }
        int cap = capacityMah();
        if (cap != lastRenderedCap) renderData();
    }

    private void cancelLoading() {
        if (loading || reqRange != -1) {
            loadSeq++;
            loading = false;
            reqRange = -1;
        }
    }

    private void load() {
        boolean demo = prefs.demoHistory();
        boolean granted = UsageCollector.hasUsageAccess(a);
        hasAccess = granted;
        if (!demo && !granted) {
            cancelLoading();
            applyState();
            return;
        }
        final long now = System.currentTimeMillis();
        final int myRange = range;
        final long sessionStart = demo
                ? SessionMath.currentSessionStart(DemoData.generate(now), now)
                : HistoryStore.get(a).currentSessionStart(now);
        final int token = ++loadSeq;
        loading = true;
        reqRange = myRange;
        reqDemo = demo;
        applyState();
        executor.execute(() -> {
            UsageCollector.Loaded loaded;
            try {
                loaded = UsageCollector.loadWindow(a, sessionStart, now, demo, metaCache);
            } catch (Throwable t) {
                loaded = new UsageCollector.Loaded();
                loaded.result = UsageMath.empty(sessionStart, now);
            }
            final UsageCollector.Loaded out = loaded;
            main.post(() -> {
                if (a.isFinishing() || a.isDestroyed() || token != loadSeq) return;
                loading = false;
                reqRange = -1;
                result = out.result;
                meta = out.meta;
                resultRange = myRange;
                resultDemo = demo;
                resultAt = System.currentTimeMillis();
                hasAccess = UsageCollector.hasUsageAccess(a);
                applyState();
            });
        });
    }

    private void applyState() {
        boolean demo = prefs.demoHistory();
        boolean effective = demo || hasAccess;
        boolean fresh = result != null && resultRange == range && resultDemo == demo;
        boolean showLoading = effective && !fresh && loading && reqRange == range && reqDemo == demo;
        // App statistics are scoped to the active charge-reset session, never calendar-day tabs.
        rangeWrap.setVisibility(View.GONE);
        demoBadge.setVisibility(demo && effective ? View.VISIBLE : View.GONE);
        demoNote.setVisibility(demo && effective ? View.VISIBLE : View.GONE);
        permCard.setVisibility(effective ? View.GONE : View.VISIBLE);
        loadingCard.setVisibility(showLoading ? View.VISIBLE : View.GONE);
        dataWrap.setVisibility(effective && fresh ? View.VISIBLE : View.GONE);
        if (effective && fresh) renderData();
    }

    private int capacityMah() {
        if (a.snapshot == null) return -1;
        return a.snapshot.estimatedFullCapacityMah();
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    private void renderData() {
        if (result == null) return;
        UsageMath.Result r = result;
        int cap = capacityMah();
        lastRenderedCap = cap;

        updatedTv.setText(resultAt > 0 ? "Updated " + Ui.fmtTime(resultAt) : "Refresh");
        setKpi(kpiOnVal, kpiOnSub, r.deviceOnRatePerHour, Float.isNaN(r.deviceOnRatePerHour) ? "needs history" : fmtDur(r.screenOnMs));
        setKpi(kpiOffVal, kpiOffSub, r.deviceOffRatePerHour, Float.isNaN(r.deviceOffRatePerHour) ? "needs history" : fmtDur(r.screenOffMs));
        setKpi(kpiAvgVal, kpiAvgSub, r.deviceAvgRatePerHour, Float.isNaN(r.deviceAvgRatePerHour) ? "needs history" : "over " + fmtDur(r.trackedMs));
        summaryNote.setVisibility(Float.isNaN(r.deviceAvgRatePerHour) ? View.VISIBLE : View.GONE);

        boolean empty = r.apps.isEmpty();
        sortHeadingTv.setText("APPS" + (empty ? "" : " · " + r.apps.size()));
        // Only this label counts the apps; keep the sort chips hidden on empty state too.
        appsHeader.setVisibility(View.VISIBLE);
        if (sortChips[0] != null && sortChips[0].getParent() instanceof View) {
            ((View) sortChips[0].getParent()).setVisibility(empty ? View.GONE : View.VISIBLE);
        }
        appsCard.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyCard.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (!empty) renderAppsList();
    }

    private void setKpi(TextView value, TextView sub, float rate, String subText) {
        boolean ok = !Float.isNaN(rate);
        value.setText(fmtRate(rate));
        value.setTextColor(ok ? p.text : p.faint);
        sub.setText(subText);
    }

    private void renderAppsList() {
        if (result == null) return;
        appsContainer.removeAllViews();
        List<UsageMath.AppUse> list = new ArrayList<>(result.apps);
        final int mode = sortMode;
        final boolean ascending = sortAscending;
        Collections.sort(list, (x, y) -> {
            int c;
            if (mode == 1) {
                float xr = Float.isNaN(x.rateAvgPerHour) ? -1f : x.rateAvgPerHour;
                float yr = Float.isNaN(y.rateAvgPerHour) ? -1f : y.rateAvgPerHour;
                c = Float.compare(yr, xr);
            } else if (mode == 2) {
                c = Long.compare(y.launches, x.launches);
            } else {
                c = Double.compare(y.usedPct, x.usedPct);
            }
            if (ascending) c = -c;
            if (c == 0) c = x.pkg.compareTo(y.pkg);
            return c;
        });
        double maxUsed = 0.0;
        for (UsageMath.AppUse u : list) maxUsed = Math.max(maxUsed, u.usedPct);
        boolean showBars = maxUsed > 0.05;
        int cap = capacityMah();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) addRowDivider(appsContainer);
            appsContainer.addView(buildAppRow(list.get(i), maxUsed, showBars, cap));
        }
    }

    private void addRowDivider(LinearLayout parent) {
        View v = new View(a);
        v.setBackgroundColor(p.strokeSoft);
        parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1)));
    }

    private LinearLayout buildAppRow(final UsageMath.AppUse app, double maxUsed, boolean showBar, int cap) {
        UsageCollector.AppMeta m = meta.get(app.pkg);
        String label = m != null ? m.label : UsageLabels.labelFor(app.pkg);
        LinearLayout row = Ui.row(a);
        row.setPadding(0, Ui.dp(a, 11), 0, Ui.dp(a, 11));
        row.addView(appIconView(label, app.pkg, m, 40), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));

        LinearLayout col = Ui.col(a);
        TextView name = Ui.tv(a, label, 14f, 700, p.text);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView sub = Ui.tv(a, appSub(app), 11.5f, 500, p.muted);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        if (showBar) {
            MiniBarView bar = new MiniBarView(a, p);
            bar.setProgress(maxUsed > 0 ? (float) (app.usedPct / maxUsed) : 0f, p.arcStart);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 4));
            blp.topMargin = Ui.dp(a, 8);
            col.addView(bar, blp);
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        clp.rightMargin = Ui.dp(a, 8);
        row.addView(col, clp);

        LinearLayout right = Ui.col(a);
        right.setGravity(Gravity.END);
        boolean hasRate = !Float.isNaN(app.rateAvgPerHour);
        TextView rate = Ui.tv(a, fmtRate(app.rateAvgPerHour), 14.5f, 800, hasRate ? p.text : p.faint);
        right.addView(rate);
        TextView used = Ui.tv(a, usedLabel(app.usedPct, cap), 11f, 500, p.muted);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = Ui.dp(a, 4);
        right.addView(used, ulp);
        row.addView(right);

        row.setBackground(Ui.ripple(new ColorDrawable(Color.TRANSPARENT), Ui.alpha(p.accent, 45)));
        row.setClickable(true);
        row.setOnClickListener(v -> showAppSheet(app));
        return row;
    }

    private String appSub(UsageMath.AppUse app) {
        String timePart;
        if (app.screenTimeMs >= 60_000L) {
            timePart = fmtDur(app.screenTimeMs) + " on screen";
        } else if (app.activeOffMs >= 60_000L) {
            timePart = fmtDur(app.activeOffMs) + " in background";
        } else {
            timePart = fmtDur(Math.max(app.screenTimeMs, app.activeOffMs)) + " active";
        }
        if (app.launches > 0) {
            return timePart + " · " + app.launches + (app.launches == 1 ? " launch" : " launches");
        }
        return timePart;
    }

    /** App icon, demo glyph badge, or a colored initial when PackageManager hides the app. */
    private FrameLayout appIconView(String label, String pkg, UsageCollector.AppMeta m, int sizeDp) {
        FrameLayout box = new FrameLayout(a);
        if (m != null && m.icon != null) {
            ImageView iv = new ImageView(a);
            iv.setImageDrawable(m.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            lp.gravity = Gravity.CENTER;
            box.addView(iv, lp);
        } else if (m != null && m.demoIconRes != 0) {
            box.setBackground(Ui.round(p.accentSoft, sizeDp * 0.3f, a));
            int inner = Math.round(sizeDp * 0.5f);
            ImageView iv = Ui.icon(a, m.demoIconRes, inner, p.accentText);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(a, inner), Ui.dp(a, inner));
            lp.gravity = Gravity.CENTER;
            box.addView(iv, lp);
        } else {
            int[] colors = {p.info, p.success, p.warning, p.accentText, p.danger, p.arcEnd};
            int color = colors[Math.floorMod(pkg.hashCode(), colors.length)];
            box.setBackground(Ui.round(Ui.alpha(color, p.dark ? 0x2A : 0x1F), sizeDp * 0.3f, a));
            TextView letter = Ui.tv(a, UsageLabels.upperInitial(label), sizeDp * 0.42f, 800, color);
            letter.setGravity(Gravity.CENTER);
            box.addView(letter, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return box;
    }

    // ------------------------------------------------------------------
    // Per-app detail sheet
    // ------------------------------------------------------------------

    private void showAppSheet(final UsageMath.AppUse app) {
        if (a.isFinishing() || result == null) return;
        final int cap = capacityMah();
        final boolean demo = resultDemo;
        UsageCollector.AppMeta m = meta.get(app.pkg);
        final String label = m != null ? m.label : UsageLabels.labelFor(app.pkg);

        ScrollView sv = new ScrollView(a);
        sv.setBackground(Ui.round(p.surface, 28, a));
        sv.setClipToOutline(true);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout sheet = Ui.col(a);
        sheet.setPadding(Ui.dp(a, 22), Ui.dp(a, 16), Ui.dp(a, 22), Ui.dp(a, 22));
        sv.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        a.addSheetHandle(sheet);

        // Header: icon, app name, package, close
        LinearLayout head = Ui.row(a);
        head.addView(appIconView(label, app.pkg, m, 46), new LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46)));
        LinearLayout titleCol = Ui.col(a);
        TextView name = Ui.tv(a, label, 20f, 800, p.text);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(name);
        TextView pkg = Ui.tv(a, app.pkg, 11.5f, 500, p.muted);
        pkg.setSingleLine(true);
        pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(a, 4);
        titleCol.addView(pkg, plp);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = Ui.dp(a, 12);
        tclp.rightMargin = Ui.dp(a, 8);
        head.addView(titleCol, tclp);
        head.addView(a.sheetCloseButton(), new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
        sheet.addView(head);

        // Period + demo tags
        LinearLayout tags = Ui.row(a);
        tags.addView(Ui.pill(a, UsageCollector.RANGE_TITLES[range], p.accentText, p.accentSoft));
        if (demo) {
            TextView dp = Ui.pill(a, "DEMO DATA", p.warning, p.warningSoft);
            LinearLayout.LayoutParams dplp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dplp.leftMargin = Ui.dp(a, 6);
            tags.addView(dp, dplp);
        }
        LinearLayout.LayoutParams taglp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taglp.topMargin = Ui.dp(a, 14);
        sheet.addView(tags, taglp);

        // Battery used card
        LinearLayout usedCard = Ui.col(a);
        usedCard.setBackground(Ui.round(p.surface2, 20, a));
        usedCard.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        LinearLayout usedRow = Ui.row(a);
        LinearLayout usedLeft = Ui.col(a);
        usedLeft.addView(Ui.tv(a, "Battery used", 11.5f, 600, p.muted));
        TextView pct = Ui.tv(a, fmtPct(app.usedPct), 30f, 800, p.text);
        pct.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams pctlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pctlp.topMargin = Ui.dp(a, 4);
        usedLeft.addView(pct, pctlp);
        usedRow.addView(usedLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int usedMah = (int) Math.round(app.usedPct * cap / 100.0);
        if (cap > 0 && usedMah > 0) {
            LinearLayout usedRight = Ui.col(a);
            usedRight.setGravity(Gravity.END);
            TextView mah = Ui.tv(a, "≈ " + Ui.fmtMah(usedMah), 14f, 700, p.text);
            usedRight.addView(mah);
            TextView ofCap = Ui.tv(a, "of " + Ui.fmtMah(cap), 10.5f, 500, p.faint);
            LinearLayout.LayoutParams oclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            oclp.topMargin = Ui.dp(a, 4);
            usedRight.addView(ofCap, oclp);
            usedRow.addView(usedRight);
        }
        usedCard.addView(usedRow);
        LinearLayout.LayoutParams uclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uclp.topMargin = Ui.dp(a, 14);
        sheet.addView(usedCard, uclp);

        // Drain rates: screen on, screen off, average
        TextView rateLabel = Ui.sectionLabel(a, "Drain rate", p);
        LinearLayout.LayoutParams rllp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rllp.topMargin = Ui.dp(a, 20);
        rllp.bottomMargin = Ui.dp(a, 9);
        rllp.leftMargin = Ui.dp(a, 2);
        sheet.addView(rateLabel, rllp);

        LinearLayout rateCard = Ui.col(a);
        rateCard.setBackground(Ui.round(p.surface2, 20, a));
        rateCard.setPadding(Ui.dp(a, 15), Ui.dp(a, 2), Ui.dp(a, 15), Ui.dp(a, 2));

        String onSub;
        if (!Float.isNaN(app.rateOnPerHour)) {
            onSub = withMahPerHour(fmtDur(app.activeOnMs) + " active", app.rateOnPerHour, cap);
        } else {
            onSub = app.activeOnMs < 60_000L ? "No screen-on activity in this period" : NO_HISTORY;
        }
        addRateRow(rateCard, "Screen on", onSub, app.rateOnPerHour, false);

        String offSub;
        if (!Float.isNaN(app.rateOffPerHour)) {
            offSub = withMahPerHour(fmtDur(app.activeOffMs) + " background", app.rateOffPerHour, cap);
        } else {
            offSub = app.activeOffMs < 60_000L ? "No background activity in this period" : NO_HISTORY;
        }
        addRateRow(rateCard, "Screen off", offSub, app.rateOffPerHour, false);

        String avgSub;
        if (!Float.isNaN(app.rateAvgPerHour)) {
            avgSub = withMahPerHour("Weighted across " + fmtDur(app.totalActiveMs()) + " active", app.rateAvgPerHour, cap);
        } else {
            avgSub = app.totalActiveMs() < 60_000L ? "No activity in this period" : NO_HISTORY;
        }
        addRateRow(rateCard, "Average", avgSub, app.rateAvgPerHour, true);

        LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sheet.addView(rateCard, rclp);

        // Activity details
        TextView actLabel = Ui.sectionLabel(a, "Activity", p);
        LinearLayout.LayoutParams allp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        allp.topMargin = Ui.dp(a, 20);
        allp.bottomMargin = Ui.dp(a, 9);
        allp.leftMargin = Ui.dp(a, 2);
        sheet.addView(actLabel, allp);

        LinearLayout actCard = Ui.col(a);
        actCard.setBackground(Ui.round(p.surface2, 20, a));
        actCard.setPadding(Ui.dp(a, 15), Ui.dp(a, 2), Ui.dp(a, 15), Ui.dp(a, 2));
        addInfoRow(actCard, "Screen time", app.screenTimeMs > 0 ? fmtDur(app.screenTimeMs) : "None", false);
        addInfoRow(actCard, "Background active", app.activeOffMs > 0 ? fmtDur(app.activeOffMs) : "None", true);
        addInfoRow(actCard, "Total active", fmtDur(app.totalActiveMs()), true);
        addInfoRow(actCard, "Launches", String.valueOf(app.launches), true);
        addInfoRow(actCard, "Last used", app.lastForegroundTs > 0 ? fmtWhen(app.lastForegroundTs, System.currentTimeMillis()) : "—", true);
        addInfoRow(actCard, "Foreground service", app.hasFgs() ? "Ran " + fmtDur(app.foregroundServiceMs) : "Not seen", true);
        sheet.addView(actCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView note = Ui.body(a, "Voltly estimates these numbers on this device. Each battery-level drop in your history " +
                "is shared between the apps active at that moment — in the foreground while the screen is on, or via a " +
                "foreground service with the screen off. The average is weighted by how long the app was active each " +
                "way. Charging periods are excluded. Android doesn't provide exact per-app battery counters to " +
                "third-party apps, so treat the rates as close estimates.", 11.5f, p.faint);
        note.setLineSpacing(Ui.dp(a, 3.5f), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(a, 16);
        sheet.addView(note, nlp);

        a.presentSheet(sv, true);
    }

    private void addRateRow(LinearLayout parent, String title, String sub, float rate, boolean highlight) {
        if (parent.getChildCount() > 0) {
            View div = new View(a);
            div.setBackgroundColor(p.strokeSoft);
            parent.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1)));
        }
        LinearLayout row = Ui.row(a);
        row.setPadding(0, Ui.dp(a, 13), 0, Ui.dp(a, 13));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, title, 13.5f, 700, p.text));
        TextView subTv = Ui.tv(a, sub, 11.5f, 500, p.muted);
        subTv.setLineSpacing(Ui.dp(a, 2.5f), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 4);
        col.addView(subTv, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.dp(a, 10);
        row.addView(col, clp);
        boolean ok = !Float.isNaN(rate);
        TextView val = Ui.tv(a, fmtRate(rate), 18f, 800, !ok ? p.faint : (highlight ? p.accentText : p.text));
        row.addView(val);
        parent.addView(row);
    }

    private void addInfoRow(LinearLayout parent, String label, String value, boolean dividerBefore) {
        if (dividerBefore) {
            View v = new View(a);
            v.setBackgroundColor(p.strokeSoft);
            parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1)));
        }
        LinearLayout row = Ui.row(a);
        row.setPadding(0, Ui.dp(a, 11), 0, Ui.dp(a, 11));
        row.addView(Ui.tv(a, label, 12.5f, 500, p.muted), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = Ui.tv(a, value, 13f, 700, p.text);
        val.setGravity(Gravity.END);
        row.addView(val);
        parent.addView(row);
    }

    // ------------------------------------------------------------------
    // Formatting
    // ------------------------------------------------------------------

    private static String fmtRate(float rate) {
        if (Float.isNaN(rate)) return "—";
        return String.format(Locale.US, "%.1f%%/h", rate);
    }

    private static String fmtPct(double pct) {
        return String.format(Locale.US, "%.1f%%", Math.max(0.0, pct));
    }

    private static String usedLabel(double pct, int cap) {
        String p = fmtPct(pct);
        if (cap > 0) {
            int mah = (int) Math.round(pct * cap / 100.0);
            if (mah > 0) return p + " · " + Ui.fmtMah(mah);
        }
        return p;
    }

    private static String fmtDur(long ms) {
        if (ms <= 0) return "None";
        if (ms < 60_000L) return "<1m";
        return Ui.fmtDurationLong(ms);
    }

    private static String withMahPerHour(String base, float rate, int cap) {
        if (cap > 0) {
            double mahH = rate * cap / 100.0;
            if (mahH >= 0.5) return base + " · ≈ " + Ui.fmtMah((int) Math.round(mahH)) + "/h";
        }
        return base;
    }

    private static String fmtWhen(long ts, long now) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(ts);
        y.setTimeInMillis(now);
        if (x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)) {
            return "Today, " + Ui.fmtTime(ts);
        }
        Calendar z = (Calendar) y.clone();
        z.add(Calendar.DAY_OF_YEAR, -1);
        if (x.get(Calendar.YEAR) == z.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == z.get(Calendar.DAY_OF_YEAR)) {
            return "Yesterday, " + Ui.fmtTime(ts);
        }
        return Ui.fmtDayTime(ts);
    }
}