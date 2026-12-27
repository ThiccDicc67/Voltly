package com.antigem.voltly;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Dashboard: hero gauge, live sensors, live watts chart, specs and a contextual insight. */
public class HomeScreen extends Screen {
    private BatteryGaugeView gauge;
    private TextView pctTv, pillText, etaTv, updatedTv, dateTv;
    private LinearLayout pillWrap;
    private ImageView pillIcon;
    private TextView headerPillText;
    private LinearLayout headerPillWrap;
    private ImageView headerPillIcon;

    private Metric power, current, voltage, temp;

    private PowerChartView powerChart, tempChart;
    private TextView chartAvg, chartPeak, chartNow;
    private final List<Float> powerSamples = new ArrayList<>();
    private final List<Float> tempSamples = new ArrayList<>();
    private long lastTempSampleAt = 0L;
    private TextView tempChartAvg, tempChartPeak, tempChartNow;
    private long lastSampleAt = 0L;

    private TextView detailHealth, detailSource, detailTech, detailCycles;
    private TextView insightTv;

    private static class Metric {
        LinearLayout card;
        FrameLayout badge;
        ImageView icon;
        TextView value, sub;
    }

    public HomeScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        // ---------- Header ----------
        LinearLayout header = Ui.row(a);
        FrameLayout logo = Ui.badge(a, R.drawable.ic_bolt, p.accentText, 38, 22);
        header.addView(logo, new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
        TextView wordmark = Ui.tv(a, "Voltly", 24f, 800, p.text);
        wordmark.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.leftMargin = Ui.dp(a, 11);
        header.addView(wordmark, wlp);
        android.view.View spacer = new android.view.View(a);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        headerPillWrap = Ui.row(a);
        headerPillWrap.setPadding(Ui.dp(a, 11), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
        headerPillIcon = Ui.icon(a, R.drawable.ic_bolt, 14, p.accentText);
        headerPillWrap.addView(headerPillIcon, new LinearLayout.LayoutParams(Ui.dp(a, 14), Ui.dp(a, 14)));
        headerPillText = Ui.tv(a, "Reading…", 11.5f, 700, p.accentText);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.leftMargin = Ui.dp(a, 5);
        headerPillWrap.addView(headerPillText, ptlp);
        header.addView(headerPillWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 32)));
        content.addView(header);

        LinearLayout dateRow = Ui.row(a);
        dateTv = Ui.tv(a, Ui.greeting() + " · " + Ui.fmtDateLong(System.currentTimeMillis()), 12.5f, 500, p.muted);
        dateRow.addView(dateTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updatedTv = Ui.tv(a, "Live", 11f, 600, p.faint);
        dateRow.addView(updatedTv);
        LinearLayout.LayoutParams drlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drlp.topMargin = Ui.dp(a, 12);
        content.addView(dateRow, drlp);

        // ---------- Hero gauge card ----------
        FrameLayout hero = new FrameLayout(a);
        hero.setBackground(Ui.cardBg(p, a, 30));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 338));
        hlp.topMargin = Ui.dp(a, 16);
        hero.setLayoutParams(hlp);

        gauge = new BatteryGaugeView(a, p);
        hero.addView(gauge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout center = Ui.col(a);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout labelWrap = Ui.col(a);
        labelWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView levelLabel = Ui.tv(a, "BATTERY LEVEL", 10f, 700, p.muted);
        levelLabel.setLetterSpacing(0.17f);
        labelWrap.addView(levelLabel);
        center.addView(labelWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pctTv = Ui.tv(a, "—%", 72f, 800, p.text);
        pctTv.setLetterSpacing(-0.04f);
        LinearLayout.LayoutParams pctLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pctLp.topMargin = Ui.dp(a, 8);
        center.addView(pctTv, pctLp);

        pillWrap = Ui.row(a);
        pillWrap.setPadding(Ui.dp(a, 12), Ui.dp(a, 7), Ui.dp(a, 13), Ui.dp(a, 7));
        pillIcon = Ui.icon(a, R.drawable.ic_bolt, 14, p.accentText);
        pillWrap.addView(pillIcon, new LinearLayout.LayoutParams(Ui.dp(a, 14), Ui.dp(a, 14)));
        pillText = Ui.tv(a, "Reading battery…", 12f, 700, p.accentText);
        LinearLayout.LayoutParams ptlp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp2.leftMargin = Ui.dp(a, 6);
        pillWrap.addView(pillText, ptlp2);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(a, 8);
        center.addView(pillWrap, plp);

        etaTv = Ui.tv(a, "Estimating…", 12f, 500, p.muted);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.dp(a, 11);
        center.addView(etaTv, elp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        hero.addView(center, clp);
        content.addView(hero);

        // ---------- Sensor grid ----------
        LinearLayout row1 = Ui.row(a);
        power = addMetric(row1, R.drawable.ic_power, "Power", p.accentText);
        current = addMetric(row1, R.drawable.ic_activity, "Current", p.arcEnd);
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.topMargin = Ui.dp(a, 14);
        row1.setLayoutParams(r1lp);
        content.addView(row1);

        LinearLayout row2 = Ui.row(a);
        voltage = addMetric(row2, R.drawable.ic_bolt, "Voltage", p.info);
        temp = addMetric(row2, R.drawable.ic_thermo, "Temperature", p.success);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = Ui.dp(a, 12);
        row2.setLayoutParams(r2lp);
        content.addView(row2);

        // ---------- Live power chart ----------
        LinearLayout live = newCard(14);
        LinearLayout liveHead = Ui.row(a);
        LinearLayout liveTitle = Ui.col(a);
        liveTitle.addView(Ui.tv(a, "Live power", 15.5f, 700, p.text));
        TextView liveSub = Ui.tv(a, "Watts over the last 2 minutes", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams lsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lsl.topMargin = Ui.dp(a, 3);
        liveTitle.addView(liveSub, lsl);
        liveHead.addView(liveTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView livePill = Ui.pill(a, "● LIVE", p.accentText, p.accentSoft);
        liveHead.addView(livePill);
        live.addView(liveHead);

        powerChart = new PowerChartView(a, p);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 128));
        chlp.topMargin = Ui.dp(a, 14);
        live.addView(powerChart, chlp);

        LinearLayout liveFoot = Ui.row(a);
        TextView[] footVals = new TextView[3];
        String[] footLabels = {"AVG", "PEAK", "NOW"};
        for (int i = 0; i < 3; i++) {
            LinearLayout col = Ui.col(a);
            TextView val = Ui.tv(a, "—", 14.5f, 700, p.text);
            TextView lab = Ui.tv(a, footLabels[i], 9.5f, 700, p.faint);
            lab.setLetterSpacing(0.12f);
            LinearLayout.LayoutParams labLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labLp.topMargin = Ui.dp(a, 4);
            col.addView(val);
            col.addView(lab, labLp);
            liveFoot.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            footVals[i] = val;
        }
        chartAvg = footVals[0]; chartPeak = footVals[1]; chartNow = footVals[2];
        LinearLayout.LayoutParams lflp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lflp.topMargin = Ui.dp(a, 8);
        live.addView(liveFoot, lflp);
        content.addView(live);

        // ---------- Live temperature chart (same chart treatment as power) ----------
        LinearLayout tempLive = newCard(14);
        LinearLayout tempHead = Ui.row(a);
        LinearLayout tempTitle = Ui.col(a);
        tempTitle.addView(Ui.tv(a, "Live temperature", 15.5f, 700, p.text));
        TextView tempSub = Ui.tv(a, "Battery temperature over the last 2 minutes", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams tsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsl.topMargin = Ui.dp(a, 3);
        tempTitle.addView(tempSub, tsl);
        tempHead.addView(tempTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tempHead.addView(Ui.pill(a, "● LIVE", p.success, p.successSoft));
        tempLive.addView(tempHead);
        tempChart = new PowerChartView(a, p);
        LinearLayout.LayoutParams tchlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 128));
        tchlp.topMargin = Ui.dp(a, 14);
        tempLive.addView(tempChart, tchlp);
        LinearLayout tempFoot = Ui.row(a);
        TextView[] tempVals = new TextView[3];
        String[] tempLabels = {"AVG", "PEAK", "NOW"};
        for (int i = 0; i < 3; i++) {
            LinearLayout col = Ui.col(a);
            TextView val = Ui.tv(a, "—", 14.5f, 700, p.text);
            TextView lab = Ui.tv(a, tempLabels[i], 9.5f, 700, p.faint);
            lab.setLetterSpacing(0.12f);
            LinearLayout.LayoutParams labLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labLp.topMargin = Ui.dp(a, 4);
            col.addView(val); col.addView(lab, labLp);
            tempFoot.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tempVals[i] = val;
        }
        tempChartAvg = tempVals[0]; tempChartPeak = tempVals[1]; tempChartNow = tempVals[2];
        LinearLayout.LayoutParams tflp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tflp.topMargin = Ui.dp(a, 8);
        tempLive.addView(tempFoot, tflp);
        content.addView(tempLive);

        // ---------- Battery details ----------
        LinearLayout details = newCard(14);
        details.addView(Ui.tv(a, "Battery details", 15.5f, 700, p.text));
        detailHealth = addDetailRow(details, R.drawable.ic_heart, "Battery health");
        detailSource = addDetailRow(details, R.drawable.ic_power, "Power source");
        detailTech = addDetailRow(details, R.drawable.ic_battery, "Technology");
        detailCycles = addDetailRow(details, R.drawable.ic_refresh, "Charge cycles");

        android.view.View div = new android.view.View(a);
        div.setBackgroundColor(p.strokeSoft);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1));
        divLp.topMargin = Ui.dp(a, 8);
        divLp.bottomMargin = Ui.dp(a, 6);
        details.addView(div, divLp);

        LinearLayout allRow = Ui.row(a);
        allRow.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6));
        allRow.setClickable(true);
        allRow.setBackground(Ui.ripple(new ColorDrawable(Color.TRANSPARENT), Ui.alpha(p.accent, 50)));
        TextView allTv = Ui.tv(a, "All battery specs", 13.5f, 700, p.accentText);
        allRow.addView(allTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        allRow.addView(Ui.icon(a, R.drawable.ic_chevron_right, 18, p.accentText));
        allRow.setOnClickListener(v -> a.showSpecsSheet());
        details.addView(allRow);
        content.addView(details);

        // ---------- Smart insight ----------
        LinearLayout insight = newCard(14);
        GradientDrawable ig = Ui.gradient(Ui.blend(p.surface, p.arcStart, p.dark ? 0.11f : 0.07f), p.surface, 26, a, GradientDrawable.Orientation.TL_BR);
        ig.setStroke(Ui.dp(a, 1), Ui.alpha(p.arcStart, 55));
        insight.setBackground(ig);
        LinearLayout insightRow = Ui.row(a);
        insightRow.setGravity(Gravity.TOP);
        FrameLayout ib = Ui.badge(a, R.drawable.ic_leaf, p.accentText, 36, 19);
        insightRow.addView(ib, new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
        LinearLayout insightCol = Ui.col(a);
        TextView it = Ui.tv(a, "SMART INSIGHT", 10f, 700, p.accentText);
        it.setLetterSpacing(0.13f);
        insightCol.addView(it);
        insightTv = Ui.body(a, "Reading battery sensors…", 13f, p.text);
        LinearLayout.LayoutParams insLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        insLp.topMargin = Ui.dp(a, 5);
        insightCol.addView(insightTv, insLp);
        LinearLayout.LayoutParams icolLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        icolLp.leftMargin = Ui.dp(a, 12);
        insightRow.addView(insightCol, icolLp);
        insight.addView(insightRow);
        content.addView(insight);
    }

    private Metric addMetric(LinearLayout parent, int iconRes, String title, int color) {
        Metric m = new Metric();
        m.card = Ui.col(a);
        m.card.setBackground(Ui.cardBg(p, a, 22));
        m.card.setPadding(Ui.dp(a, 15), Ui.dp(a, 15), Ui.dp(a, 15), Ui.dp(a, 15));
        m.card.setMinimumHeight(Ui.dp(a, 130));
        m.badge = new FrameLayout(a);
        m.badge.setBackground(Ui.round(Ui.alpha(color, 30), 11, a));
        m.icon = Ui.icon(a, iconRes, 19, color);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(a, 19), Ui.dp(a, 19));
        ilp.gravity = Gravity.CENTER;
        m.badge.addView(m.icon, ilp);
        m.card.addView(m.badge, new LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)));
        m.value = Ui.tv(a, "—", 21f, 800, p.text);
        m.value.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(a, 14);
        m.card.addView(m.value, vlp);
        TextView label = Ui.tv(a, title, 12f, 600, p.muted);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(a, 4);
        m.card.addView(label, tlp);
        m.sub = Ui.tv(a, "", 10.5f, 500, p.faint);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 2);
        m.card.addView(m.sub, slp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(a, 5);
        lp.rightMargin = Ui.dp(a, 5);
        parent.addView(m.card, lp);
        return m;
    }

    private TextView addDetailRow(LinearLayout parent, int iconRes, String label) {
        LinearLayout row = Ui.row(a);
        FrameLayout badge = Ui.badge(a, iconRes, p.muted, 30, 16);
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30)));
        TextView lab = Ui.tv(a, label, 13f, 500, p.muted);
        LinearLayout.LayoutParams labLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labLp.leftMargin = Ui.dp(a, 11);
        row.addView(lab, labLp);
        TextView val = Ui.tv(a, "—", 13f, 700, p.text);
        row.addView(val);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 5);
        parent.addView(row, rlp);
        return val;
    }

    private void setPercent(int pct) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String num = String.valueOf(pct), pctSign = "%";
        sb.append(num).append(pctSign);
        int start = num.length(), end = sb.length();
        sb.setSpan(new RelativeSizeSpan(0.42f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(p.muted), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        pctTv.setText(sb);
    }

    private void setPill(String text, int fg, int bg, boolean filledAccent) {
        pillText.setText(text);
        pillText.setTextColor(fg);
        pillIcon.setColorFilter(fg);
        pillWrap.setBackground(Ui.round(bg, 100, a));
        pillIcon.setImageResource(R.drawable.ic_bolt);
        pillIcon.setVisibility(android.view.View.VISIBLE);
    }

    private void setHeaderPill(String text, int fg, int bg) {
        headerPillText.setText(text);
        headerPillText.setTextColor(fg);
        headerPillIcon.setColorFilter(fg);
        headerPillWrap.setBackground(Ui.round(bg, 100, a));
    }

    private void setMetricColor(Metric m, int color) {
        m.badge.setBackground(Ui.round(Ui.alpha(color, 30), 11, a));
        m.icon.setColorFilter(color);
    }

    private String insightFor(BatterySnapshot s) {
        if (s.hasTemp() && s.tempC >= 45f) {
            return "The battery is at " + Ui.fmtTemp(s.tempC, prefs.fahrenheit()) + ". Unplug it, take off the case and let it cool in the shade.";
        }
        if (s.isCharging() && s.percent() >= 80) {
            return "You're at " + s.percent() + "%. Unplug soon — lithium batteries age faster when held at full charge for long periods.";
        }
        if (s.isCharging() && s.hasTemp() && s.tempC >= 38f) {
            return "Charging is warming the battery (" + Ui.fmtTemp(s.tempC, prefs.fahrenheit()) + "). Move it out of the sun or remove the case to keep it cool.";
        }
        if (s.isCharging()) {
            String w = Float.isNaN(s.powerW()) ? "" : " at " + Ui.fmtPower(s.powerW());
            return "Charging" + w + ". For everyday top-ups, unplugging around 80–90% is gentler on long-term capacity.";
        }
        if (s.isFull()) {
            return "Fully charged. Unplug when you can — staying at 100% while plugged adds unnecessary stress.";
        }
        if (s.percent() <= 15) {
            return "Battery is low at " + s.percent() + "%. Plug in soon, or open Battery Saver from Health to stretch the last few percent.";
        }
        if (s.percent() <= 35) {
            return "At " + s.percent() + "%, a small top-up now keeps you away from deep discharges, which stress the cells.";
        }
        if (s.hasTemp() && s.tempC < 10f) {
            return "It's cold (" + Ui.fmtTemp(s.tempC, prefs.fahrenheit()) + "). Capacity drops temporarily in the cold — that's normal, not damage.";
        }
        if (!Float.isNaN(s.powerW()) && s.powerW() > 0.05f && s.isDischarging()) {
            return "Running on battery at " + Ui.fmtPower(s.powerW()) + ". Heat and time spent at 100% are a lithium battery's two biggest enemies.";
        }
        return "All looks good. Keep the battery cool and avoid sitting at 100% for hours to slow down long-term wear.";
    }

    @Override public void refresh(BatterySnapshot s) {
        int pct = s.percent();
        setPercent(pct);
        gauge.setValue(pct, s.isCharging());

        float w = s.powerW();
        boolean hasPower = !Float.isNaN(w);
        if (s.isCharging()) {
            String label = s.chargingSpeedLabel();
            setPill(label + (hasPower ? " • " + Ui.fmtPower(w) : ""), p.accentText, p.accentSoft, true);
            if (s.remainingMs > 0) etaTv.setText("Full in " + Ui.fmtDuration(s.remainingMs));
            else if (s.remainingMs == 0) etaTv.setText("Fully charged — ready when you are");
            else etaTv.setText("Calculating time remaining");
            setHeaderPill("Charging", p.accentText, p.accentSoft);
        } else if (s.isFull()) {
            setPill("Fully charged", p.accentText, p.accentSoft, true);
            etaTv.setText("Unplug when you're ready");
            setHeaderPill("Full", p.accentText, p.accentSoft);
        } else if (s.isPlugged()) {
            setPill(s.statusLabel(), p.text, p.surface2, false);
            etaTv.setText(s.plugLabel() + " connected");
            setHeaderPill("Plugged in", p.muted, p.surface2);
        } else {
            setPill("On battery" + (hasPower ? " • " + Ui.fmtPower(w) : ""), p.text, p.surface2, false);
            if (s.remainingMs > 0) etaTv.setText(Ui.fmtDuration(s.remainingMs) + " remaining");
            else etaTv.setText("Estimating time left");
            setHeaderPill("On battery", p.muted, p.surface2);
        }

        updatedTv.setText(Ui.fmtUpdated(s.timestamp, System.currentTimeMillis()));

        // Sensors
        power.value.setText(hasPower ? Ui.fmtPower(w) : "—");
        power.sub.setText(s.isCharging() ? "Into the battery" : (s.isDischarging() ? "Used right now" : "Live power"));
        current.value.setText(Ui.fmtCurrent(s.currentMa()));
        if (s.hasCurrent()) current.sub.setText(s.isCharging() ? "Flowing in" : "Flowing out");
        else current.sub.setText("Not reported");
        voltage.value.setText(Ui.fmtVoltage(s.voltageMv));
        if (s.voltageMv > 0) voltage.sub.setText(s.cellCount > 1 ? s.cellCount + "-cell pack" : "Cell voltage");
        else voltage.sub.setText("Not reported");
        if (s.hasTemp()) {
            temp.value.setText(Ui.fmtTemp(s.tempC, prefs.fahrenheit()));
            temp.sub.setText(s.tempStatus());
            setMetricColor(temp, Ui.tempColor(p, s.tempC));
        } else {
            temp.value.setText("—");
            temp.sub.setText("Not reported");
            setMetricColor(temp, p.muted);
        }

        // Chart history
        if (hasPower) {
            long now = s.timestamp;
            if (powerSamples.isEmpty() || now - lastSampleAt >= 2500L) {
                powerSamples.add(w);
                if (powerSamples.size() > 60) powerSamples.remove(0);
                lastSampleAt = now;
            }
            if (!powerSamples.isEmpty()) powerSamples.set(powerSamples.size() - 1, w);
        }
        powerChart.setData(powerSamples);
        if (powerSamples.isEmpty()) {
            chartAvg.setText("—"); chartPeak.setText("—"); chartNow.setText("—");
        } else {
            float sum = 0f, peak = 0f;
            for (float v : powerSamples) { sum += v; peak = Math.max(peak, v); }
            chartAvg.setText(Ui.fmtPowerShort(sum / powerSamples.size()));
            chartPeak.setText(Ui.fmtPowerShort(peak));
            chartNow.setText(Ui.fmtPowerShort(powerSamples.get(powerSamples.size() - 1)));
        }

        if (s.hasTemp()) {
            if (tempSamples.isEmpty() || s.timestamp - lastTempSampleAt >= 2500L) {
                tempSamples.add(s.tempC);
                if (tempSamples.size() > 60) tempSamples.remove(0);
                lastTempSampleAt = s.timestamp;
            }
            if (!tempSamples.isEmpty()) tempSamples.set(tempSamples.size() - 1, s.tempC);
        }
        tempChart.setData(tempSamples);
        if (tempSamples.isEmpty()) {
            tempChartAvg.setText("—"); tempChartPeak.setText("—"); tempChartNow.setText("—");
        } else {
            float sum = 0f, peak = -1000f;
            for (float v : tempSamples) { sum += v; peak = Math.max(peak, v); }
            float avg = sum / tempSamples.size();
            tempChartAvg.setText(Ui.fmtTemp(avg, prefs.fahrenheit()));
            tempChartPeak.setText(Ui.fmtTemp(peak, prefs.fahrenheit()));
            tempChartNow.setText(Ui.fmtTemp(tempSamples.get(tempSamples.size() - 1), prefs.fahrenheit()));
        }

        // Details
        detailHealth.setText(s.healthLabel());
        detailSource.setText(s.isPlugged() ? s.plugLabel() : "On battery");
        detailTech.setText(s.technology);
        detailCycles.setText(s.cycleCount >= 0 ? String.valueOf(s.cycleCount) : "—");

        insightTv.setText(insightFor(s));
    }
}