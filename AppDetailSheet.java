package com.antigem.voltly;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Tall detail sheet for one app's estimated drain: screen on, screen off and the average. */
final class AppDetailSheet {
    private static final String NO_HISTORY = "Needs 10+ min of unplugged history";

    private AppDetailSheet() {}

    static void show(MainActivity a, UsageMath.AppUse app, int cap, String periodLabel, boolean demo,
                     UsageCollector.AppMeta m) {
        if (a == null || a.isFinishing() || app == null) return;
        final Palette p = a.pal;
        final String label = m != null && m.label != null ? m.label : UsageLabels.labelFor(app.pkg);

        ScrollView sv = new ScrollView(a);
        sv.setBackground(Ui.round(p.surface, 28, a));
        sv.setClipToOutline(true);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout sheet = Ui.col(a);
        sheet.setPadding(Ui.dp(a, 22), Ui.dp(a, 16), Ui.dp(a, 22), Ui.dp(a, 22));
        sv.addView(sheet, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        a.addSheetHandle(sheet);

        // Header: icon, app name, package, close
        LinearLayout head = Ui.row(a);
        head.addView(AppUsageUi.iconView(a, p, label, app.pkg, m, 46), new LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46)));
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
        TextView period = Ui.pill(a, periodLabel != null && !periodLabel.isEmpty() ? periodLabel : "Usage", p.accentText, p.accentSoft);
        period.setSingleLine(true);
        period.setEllipsize(TextUtils.TruncateAt.END);
        tags.addView(period, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        TextView pct = Ui.tv(a, AppUsageUi.fmtPct(app.usedPct), 30f, 800, p.text);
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
            onSub = AppUsageUi.withMahPerHour(AppUsageUi.fmtDur(app.activeOnMs) + " active", app.rateOnPerHour, cap);
        } else {
            onSub = app.activeOnMs < 60_000L ? "No screen-on activity in this period" : NO_HISTORY;
        }
        addRateRow(a, p, rateCard, "Screen on", onSub, app.rateOnPerHour, false);

        String offSub;
        if (!Float.isNaN(app.rateOffPerHour)) {
            offSub = AppUsageUi.withMahPerHour(AppUsageUi.fmtDur(app.activeOffMs) + " background", app.rateOffPerHour, cap);
        } else {
            offSub = app.activeOffMs < 60_000L ? "No background activity in this period" : NO_HISTORY;
        }
        addRateRow(a, p, rateCard, "Screen off", offSub, app.rateOffPerHour, false);

        String avgSub;
        if (!Float.isNaN(app.rateAvgPerHour)) {
            avgSub = AppUsageUi.withMahPerHour("Weighted across " + AppUsageUi.fmtDur(app.totalActiveMs()) + " active", app.rateAvgPerHour, cap);
        } else {
            avgSub = app.totalActiveMs() < 60_000L ? "No activity in this period" : NO_HISTORY;
        }
        addRateRow(a, p, rateCard, "Average", avgSub, app.rateAvgPerHour, true);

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
        addInfoRow(a, p, actCard, "Screen time", app.screenTimeMs > 0 ? AppUsageUi.fmtDur(app.screenTimeMs) : "None", false);
        addInfoRow(a, p, actCard, "Background active", app.activeOffMs > 0 ? AppUsageUi.fmtDur(app.activeOffMs) : "None", true);
        addInfoRow(a, p, actCard, "Total active", AppUsageUi.fmtDur(app.totalActiveMs()), true);
        addInfoRow(a, p, actCard, "Launches", String.valueOf(app.launches), true);
        addInfoRow(a, p, actCard, "Last used", app.lastForegroundTs > 0
                ? AppUsageUi.fmtWhen(app.lastForegroundTs, System.currentTimeMillis()) : "—", true);
        addInfoRow(a, p, actCard, "Foreground service", app.hasFgs() ? "Ran " + AppUsageUi.fmtDur(app.foregroundServiceMs) : "Not seen", true);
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

    private static void addInfoRow(MainActivity a, Palette p, LinearLayout parent, String label, String value, boolean dividerBefore) {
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
}