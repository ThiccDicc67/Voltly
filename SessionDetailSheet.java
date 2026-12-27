package com.antigem.voltly;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Tall detail sheet for one saved unplugged session: battery drop, drain rates and per-app rows. */
final class SessionDetailSheet {
    private SessionDetailSheet() {}

    static void show(MainActivity a, SessionMath.Record r, int cap, boolean demo) {
        if (a == null || a.isFinishing() || r == null) return;
        final Palette p = a.pal;
        final long now = System.currentTimeMillis();
        final String range = AppUsageUi.sessionRange(r.startTs, r.endTs, now);

        ScrollView sv = new ScrollView(a);
        sv.setBackground(Ui.round(p.surface, 28, a));
        sv.setClipToOutline(true);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout sheet = Ui.col(a);
        sheet.setPadding(Ui.dp(a, 22), Ui.dp(a, 16), Ui.dp(a, 22), Ui.dp(a, 22));
        sv.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        a.addSheetHandle(sheet);

        // Header: icon, title, when, close
        LinearLayout head = Ui.row(a);
        head.addView(Ui.badge(a, R.drawable.ic_trends, p.accentText, 46, 24), new LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46)));
        LinearLayout titleCol = Ui.col(a);
        titleCol.addView(Ui.tv(a, "Battery session", 20f, 800, p.text));
        TextView when = Ui.tv(a, range, 11.5f, 500, p.muted);
        when.setSingleLine(true);
        when.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Ui.dp(a, 4);
        titleCol.addView(when, wlp);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = Ui.dp(a, 12);
        tclp.rightMargin = Ui.dp(a, 8);
        head.addView(titleCol, tclp);
        head.addView(a.sheetCloseButton(), new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
        sheet.addView(head);

        // Tags
        LinearLayout tags = Ui.row(a);
        tags.addView(Ui.pill(a, r.ongoing ? "IN PROGRESS" : "UNPLUGGED SESSION",
                r.ongoing ? p.accentText : p.muted, r.ongoing ? p.accentSoft : p.surface2));
        if (demo) {
            TextView dp = Ui.pill(a, "DEMO DATA", p.warning, p.warningSoft);
            LinearLayout.LayoutParams dplp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dplp.leftMargin = Ui.dp(a, 6);
            tags.addView(dp, dplp);
        }
        LinearLayout.LayoutParams taglp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taglp.topMargin = Ui.dp(a, 14);
        sheet.addView(tags, taglp);

        // Battery drop card
        LinearLayout dropCard = Ui.col(a);
        dropCard.setBackground(Ui.round(p.surface2, 20, a));
        dropCard.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        LinearLayout dropRow = Ui.row(a);
        LinearLayout dropLeft = Ui.col(a);
        dropLeft.addView(Ui.tv(a, "Battery drop", 11.5f, 600, p.muted));
        TextView dropTv = Ui.tv(a, "−" + r.drop() + "%", 30f, 800, r.drop() > 0 ? p.text : p.muted);
        dropTv.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dtlp.topMargin = Ui.dp(a, 4);
        dropLeft.addView(dropTv, dtlp);
        dropRow.addView(dropLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout dropRight = Ui.col(a);
        dropRight.setGravity(Gravity.END);
        dropRight.addView(Ui.tv(a, r.startLevel + "%  →  " + r.endLevel + "%", 14f, 700, p.text));
        TextView dur = Ui.tv(a, AppUsageUi.fmtDur(r.durationMs()) + " unplugged", 11f, 500, p.muted);
        LinearLayout.LayoutParams durlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        durlp.topMargin = Ui.dp(a, 4);
        dropRight.addView(dur, durlp);
        if (!Float.isNaN(r.avgPower)) {
            TextView pw = Ui.tv(a, "≈ " + Ui.fmtPowerShort(r.avgPower) + " avg", 10.5f, 500, p.faint);
            LinearLayout.LayoutParams pwlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pwlp.topMargin = Ui.dp(a, 3);
            dropRight.addView(pw, pwlp);
        }
        dropRow.addView(dropRight);
        dropCard.addView(dropRow);
        LinearLayout.LayoutParams dclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dclp.topMargin = Ui.dp(a, 14);
        sheet.addView(dropCard, dclp);

        // Drain rates
        boolean anyRate = !Float.isNaN(r.onRate) || !Float.isNaN(r.offRate) || !Float.isNaN(r.avgRate);
        float fallbackRate = r.basicRatePerHour();
        if (anyRate || !Float.isNaN(fallbackRate)) {
            TextView rateLabel = Ui.sectionLabel(a, "Drain rate", p);
            LinearLayout.LayoutParams rllp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rllp.topMargin = Ui.dp(a, 20);
            rllp.bottomMargin = Ui.dp(a, 9);
            rllp.leftMargin = Ui.dp(a, 2);
            sheet.addView(rateLabel, rllp);

            LinearLayout rateCard = Ui.col(a);
            rateCard.setBackground(Ui.round(p.surface2, 20, a));
            rateCard.setPadding(Ui.dp(a, 15), Ui.dp(a, 2), Ui.dp(a, 15), Ui.dp(a, 2));
            if (anyRate) {
                String onSub = r.screenOnMs <= 0 ? "No screen-on time in this session"
                        : AppUsageUi.withMahPerHour(AppUsageUi.fmtDur(r.screenOnMs) + " screen on", r.onRate, cap);
                addRateRow(a, p, rateCard, "Screen on", onSub, r.onRate, false);
                String offSub = r.screenOffMs <= 0 ? "No screen-off time in this session"
                        : AppUsageUi.withMahPerHour(AppUsageUi.fmtDur(r.screenOffMs) + " screen off", r.offRate, cap);
                addRateRow(a, p, rateCard, "Screen off", offSub, r.offRate, false);
                String avgSub = AppUsageUi.withMahPerHour("Over " + AppUsageUi.fmtDur(r.trackedMs) + " of tracked readings", r.avgRate, cap);
                addRateRow(a, p, rateCard, "Average", avgSub, r.avgRate, true);
            } else {
                addRateRow(a, p, rateCard, "Average",
                        AppUsageUi.fmtDur(r.durationMs()) + " unplugged · " + r.drop() + "% drop", fallbackRate, true);
            }
            sheet.addView(rateCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // Per-app drain: rows mirror the Apps tab and open the same app detail sheet.
        LinearLayout appHead = Ui.row(a);
        TextView appLabel = Ui.sectionLabel(a, "Per-app drain", p);
        appHead.addView(appLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!r.apps.isEmpty()) appHead.addView(Ui.pill(a, r.appCount() + (r.appCount() == 1 ? " APP" : " APPS"), p.accentText, p.accentSoft));
        LinearLayout.LayoutParams ahlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ahlp.topMargin = Ui.dp(a, 20);
        ahlp.bottomMargin = Ui.dp(a, 9);
        ahlp.leftMargin = Ui.dp(a, 2);
        ahlp.rightMargin = Ui.dp(a, 2);
        sheet.addView(appHead, ahlp);

        if (r.apps.isEmpty()) {
            LinearLayout empty = Ui.col(a);
            empty.setBackground(Ui.round(p.surface2, 20, a));
            empty.setPadding(Ui.dp(a, 15), Ui.dp(a, 14), Ui.dp(a, 15), Ui.dp(a, 14));
            String msg = demo
                    ? "No foreground app activity was generated for this demo session."
                    : "No per-app drain was saved for this session. Allow Usage access in Android settings and Voltly estimates per-app drain for every new session the same way as the Apps tab — completed sessions keep their recorded drop either way.";
            empty.addView(Ui.body(a, msg, 12.5f, p.muted));
            sheet.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            double maxUsed = 0.0;
            for (UsageMath.AppUse u : r.apps) maxUsed = Math.max(maxUsed, u.usedPct);
            boolean showBars = maxUsed > 0.05;
            LinearLayout appsCard = Ui.col(a);
            appsCard.setBackground(Ui.round(p.surface2, 20, a));
            appsCard.setPadding(Ui.dp(a, 14), Ui.dp(a, 2), Ui.dp(a, 14), Ui.dp(a, 2));
            final String periodLabel = "Session · " + range;
            for (int i = 0; i < r.apps.size(); i++) {
                if (i > 0) {
                    View div = new View(a);
                    div.setBackgroundColor(p.strokeSoft);
                    appsCard.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1)));
                }
                appsCard.addView(buildAppRow(a, p, r, r.apps.get(i), maxUsed, showBars, cap, demo, periodLabel));
            }
            sheet.addView(appsCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        TextView note = Ui.body(a, "Per-app drain is estimated the same way as the Apps tab: each recorded battery-level drop " +
                "during this session is shared between the apps active at that moment — in the foreground while the screen " +
                "is on, or through a foreground service with the screen off. Charging is excluded. Android doesn't provide " +
                "exact per-app battery counters to third-party apps, so treat the rates as close estimates.", 11.5f, p.faint);
        note.setLineSpacing(Ui.dp(a, 3.5f), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(a, 16);
        sheet.addView(note, nlp);

        a.presentSheet(sv, true);
    }

    private static LinearLayout buildAppRow(MainActivity a, Palette p, SessionMath.Record r, final UsageMath.AppUse u,
                                            double maxUsed, boolean showBar, int cap, boolean demo, String periodLabel) {
        UsageCollector.AppMeta m = UsageCollector.metaFor(a, u.pkg, r.labels.get(u.pkg), demo);
        LinearLayout row = Ui.row(a);
        row.setPadding(0, Ui.dp(a, 11), 0, Ui.dp(a, 11));
        row.addView(AppUsageUi.iconView(a, p, m.label, u.pkg, m, 38), new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));

        LinearLayout col = Ui.col(a);
        TextView name = Ui.tv(a, m.label, 13.5f, 700, p.text);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView sub = Ui.tv(a, AppUsageUi.appSub(u), 11f, 500, p.muted);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        if (showBar) {
            MiniBarView bar = new MiniBarView(a, p);
            bar.setProgress(maxUsed > 0 ? (float) (u.usedPct / maxUsed) : 0f, p.arcStart);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 4));
            blp.topMargin = Ui.dp(a, 7);
            col.addView(bar, blp);
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 11);
        clp.rightMargin = Ui.dp(a, 8);
        row.addView(col, clp);

        LinearLayout right = Ui.col(a);
        right.setGravity(Gravity.END);
        boolean hasRate = !Float.isNaN(u.rateAvgPerHour);
        TextView rate = Ui.tv(a, AppUsageUi.fmtRate(u.rateAvgPerHour), 14f, 800, hasRate ? p.text : p.faint);
        right.addView(rate);
        TextView used = Ui.tv(a, AppUsageUi.usedLabel(u.usedPct, cap), 10.5f, 500, p.muted);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = Ui.dp(a, 4);
        right.addView(used, ulp);
        row.addView(right);

        row.setOnClickListener(v -> AppDetailSheet.show(a, u, cap, periodLabel, demo, m));
        return row;
    }

    private static void addRateRow(MainActivity a, Palette p, LinearLayout parent, String title, String sub, float rate, boolean highlight) {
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
        TextView val = Ui.tv(a, AppUsageUi.fmtRate(rate), 18f, 800, !ok ? p.faint : (highlight ? p.accentText : p.text));
        row.addView(val);
        parent.addView(row);
    }
}