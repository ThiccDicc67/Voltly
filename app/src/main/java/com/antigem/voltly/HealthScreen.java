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

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Health score, sensor condition, charging habits and a practical care guide. */
public class HealthScreen extends Screen {
    private ScoreRingView ring;
    private TextView scoreLabel, confidenceTv;
    private Factor tempFactor, habitFactor, ageFactor;

    private TextView healthVal, cyclesVal, capacityVal, tempVal, voltageVal, maxTempVal;
    private HabitRow soakRow, deepRow, chargeTempRow;
    private TextView habitNoteTv;

    private HistoryMath.Analysis analysis;
    private int lastScore = -1;
    private int loadSeq = 0;
    private long loadedAt = 0L;
    private boolean loadedDemo = false;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private static class Factor {
        TextView value;
        MiniBarView bar;
    }

    private static class HabitRow {
        TextView value;
        MiniBarView bar;
    }

    public HealthScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        addTitle("Health", "How your battery is ageing — and how to slow it down.");

        // ---------- Score card ----------
        LinearLayout scoreCard = newCard(0);
        LinearLayout top = Ui.row(a);
        ring = new ScoreRingView(a, p);
        top.addView(ring, new LinearLayout.LayoutParams(Ui.dp(a, 142), Ui.dp(a, 142)));
        LinearLayout scoreCol = Ui.col(a);
        TextView kicker = Ui.tv(a, "BATTERY CONDITION", 9.5f, 700, p.muted);
        kicker.setLetterSpacing(0.14f);
        scoreCol.addView(kicker);
        scoreLabel = Ui.tv(a, "Good", 23f, 800, p.text);
        LinearLayout.LayoutParams sllp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sllp.topMargin = Ui.dp(a, 4);
        scoreCol.addView(scoreLabel, sllp);
        TextView scoreBody = Ui.body(a, "From live sensors and the last 7 days of charging habits.", 11.5f, p.muted);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.topMargin = Ui.dp(a, 6);
        scoreCol.addView(scoreBody, sblp);
        confidenceTv = Ui.tv(a, "Early estimate", 10.5f, 700, p.muted);
        confidenceTv.setPadding(Ui.dp(a, 9), Ui.dp(a, 5), Ui.dp(a, 9), Ui.dp(a, 5));
        confidenceTv.setBackground(Ui.round(p.surface2, 100, a));
        LinearLayout.LayoutParams cflp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cflp.topMargin = Ui.dp(a, 10);
        scoreCol.addView(confidenceTv, cflp);
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sclp.leftMargin = Ui.dp(a, 8);
        top.addView(scoreCol, sclp);
        scoreCard.addView(top);

        tempFactor = addFactor(scoreCard, "Temperature");
        habitFactor = addFactor(scoreCard, "Charging habits");
        ageFactor = addFactor(scoreCard, "Age & cycles");
        content.addView(scoreCard);

        // ---------- Condition metrics ----------
        LinearLayout condition = newCard(14);
        condition.addView(Ui.tv(a, "Battery condition", 15.5f, 700, p.text));
        healthVal = addMetricRow(condition, R.drawable.ic_heart, "Stated health");
        capacityVal = addMetricRow(condition, R.drawable.ic_battery, "Est. full capacity");
        cyclesVal = addMetricRow(condition, R.drawable.ic_refresh, "Charge cycles");
        tempVal = addMetricRow(condition, R.drawable.ic_thermo, "Temperature now");
        maxTempVal = addMetricRow(condition, R.drawable.ic_warning, "Peak temperature (7d)");
        voltageVal = addMetricRow(condition, R.drawable.ic_bolt, "Voltage now");
        content.addView(condition);

        // ---------- System tools ----------
        LinearLayout tools = Ui.row(a);
        LinearLayout saver = actionButton("Battery Saver", R.drawable.ic_leaf, true);
        saver.setOnClickListener(v -> Ui.openBatterySaver(a));
        tools.addView(saver, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout usage = actionButton("Battery usage", R.drawable.ic_trends, false);
        usage.setOnClickListener(v -> Ui.openBatteryUsage(a));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ulp.leftMargin = Ui.dp(a, 10);
        tools.addView(usage, ulp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(a, 14);
        content.addView(tools, tlp);

        // ---------- Habits card ----------
        LinearLayout habits = newCard(14);
        habits.addView(Ui.tv(a, "Charging habits", 15.5f, 700, p.text));
        TextView hsub = Ui.tv(a, "Based on tracked readings from the last 7 days", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hslp.topMargin = Ui.dp(a, 3);
        habits.addView(hsub, hslp);
        soakRow = addHabitRow(habits, "Time charging above 90%");
        deepRow = addHabitRow(habits, "Deep discharges (≤ 15%)");
        chargeTempRow = addHabitRow(habits, "Avg. charging temperature");
        habitNoteTv = Ui.body(a, "", 12f, p.muted);
        LinearLayout.LayoutParams hnlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hnlp.topMargin = Ui.dp(a, 14);
        habits.addView(habitNoteTv, hnlp);
        content.addView(habits);

        // ---------- Care guide ----------
        LinearLayout care = newCard(14);
        care.addView(Ui.tv(a, "Care tips", 15.5f, 700, p.text));
        TextView csub = Ui.tv(a, "Small habits that add up over years", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cslp.topMargin = Ui.dp(a, 3);
        care.addView(csub, cslp);

        addTip(care, R.drawable.ic_thermo, p.danger, "Keep it cool",
                "Heat is lithium's biggest enemy. Avoid direct sun, thick cases and heavy gaming while charging.");
        addTip(care, R.drawable.ic_battery, p.accentText, "Stay in the 20–80% zone",
                "Small top-ups are gentler than deep cycles. Unplug around 80–90% when you don't need every percent.");
        addTip(care, R.drawable.ic_shield, p.info, "Avoid deep discharges",
                "Try to plug in before 15%. Regular runs down to 0% add extra stress to the cells.");
        addTip(care, R.drawable.ic_power, p.warning, "Use a certified charger",
                "Your phone's own charger or a reputable USB-PD brick is safest. Skip unbranded high-voltage adapters.");
        addTip(care, R.drawable.ic_moon, p.arcEnd, "Let smart charging help",
                "If your phone offers optimized or adaptive charging, leave it on — it delays the slow, stressful top-up to 100%.");
        addTip(care, R.drawable.ic_leaf, p.success, "Store it at half charge",
                "For spare phones or long breaks, keep the battery around 50% in a cool, dry place.");
        content.addView(care);

        TextView foot = Ui.tv(a, "Health score is an estimate from available sensors and your tracked habits. It is not a medical or warranty measurement.", 11.5f, 500, p.faint);
        foot.setGravity(Gravity.CENTER);
        foot.setLineSpacing(Ui.dp(a, 2.5f), 1f);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(a, 16);
        flp.leftMargin = Ui.dp(a, 6);
        flp.rightMargin = Ui.dp(a, 6);
        content.addView(foot, flp);
    }

    private Factor addFactor(LinearLayout parent, String label) {
        Factor f = new Factor();
        LinearLayout row = Ui.row(a);
        row.addView(Ui.tv(a, label, 12f, 500, p.muted), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        f.value = Ui.tv(a, "—", 12f, 700, p.text);
        row.addView(f.value);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 13);
        parent.addView(row, rlp);
        f.bar = new MiniBarView(a, p);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 6));
        blp.topMargin = Ui.dp(a, 6);
        parent.addView(f.bar, blp);
        return f;
    }

    private TextView addMetricRow(LinearLayout parent, int iconRes, String label) {
        LinearLayout row = Ui.row(a);
        FrameLayout badge = Ui.badge(a, iconRes, p.muted, 30, 16);
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30)));
        TextView lab = Ui.tv(a, label, 13f, 500, p.muted);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.leftMargin = Ui.dp(a, 11);
        row.addView(lab, llp);
        TextView val = Ui.tv(a, "—", 13f, 700, p.text);
        row.addView(val);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 10);
        parent.addView(row, rlp);
        return val;
    }

    private LinearLayout actionButton(String text, int iconRes, boolean primary) {
        LinearLayout contentRow = Ui.row(a);
        contentRow.setGravity(Gravity.CENTER);
        int fg = primary ? p.onAccent : p.text;
        contentRow.addView(Ui.icon(a, iconRes, 16, fg), new LinearLayout.LayoutParams(Ui.dp(a, 16), Ui.dp(a, 16)));
        TextView t = Ui.tv(a, text, 13f, 700, fg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(a, 6);
        contentRow.addView(t, tlp);
        contentRow.setPadding(Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14));
        contentRow.setBackground(Ui.ripple(Ui.round(primary ? p.accent : p.surface2, 18, a),
                primary ? Ui.alpha(p.onAccent, 60) : Ui.alpha(p.accent, 50)));
        contentRow.setClickable(true);
        return contentRow;
    }

    private HabitRow addHabitRow(LinearLayout parent, String label) {
        HabitRow h = new HabitRow();
        LinearLayout row = Ui.row(a);
        row.addView(Ui.tv(a, label, 12.5f, 500, p.muted), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.value = Ui.tv(a, "—", 12.5f, 700, p.text);
        row.addView(h.value);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 15);
        parent.addView(row, rlp);
        h.bar = new MiniBarView(a, p);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 6));
        blp.topMargin = Ui.dp(a, 6);
        parent.addView(h.bar, blp);
        return h;
    }

    private void addTip(LinearLayout parent, int iconRes, int color, String title, String body) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.TOP);
        FrameLayout badge = Ui.badge(a, iconRes, color, 34, 18);
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, title, 13.5f, 700, p.text));
        TextView b = Ui.body(a, body, 12.5f, p.muted);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(a, 4);
        col.addView(b, blp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        row.addView(col, clp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 16);
        parent.addView(row, rlp);
    }

    @Override public void onShow() {
        boolean demo = prefs.demoHistory();
        long now = System.currentTimeMillis();
        if (analysis != null && loadedDemo == demo && now - loadedAt < 25_000L) return;
        loadedDemo = demo;
        loadedAt = now;
        final int token = ++loadSeq;
        final long since = now - HistoryStore.RETENTION_MS;
        executor.execute(() -> {
            List<HistoryStore.Sample> data = demo ? DemoData.generate(now) : HistoryStore.get(a).querySince(since);
            final HistoryMath.Analysis an = HistoryMath.analyze(data, since, now);
            main.post(() -> {
                if (a.isFinishing() || a.isDestroyed() || token != loadSeq) return;
                analysis = an;
                if (a.snapshot != null) recompute(a.snapshot, true);
            });
        });
    }

    public void invalidateData() {
        analysis = null;
        loadedAt = 0L;
        loadedDemo = !prefs.demoHistory();
    }

    @Override public void refresh(BatterySnapshot s) {
        recompute(s, false);
    }

    private void recompute(BatterySnapshot s, boolean animate) {
        HealthMath.Result r = HealthMath.compute(s, analysis);
        ring.setScore(r.score, animate && lastScore != -1);
        lastScore = r.score;
        scoreLabel.setText(r.label);
        scoreLabel.setTextColor(r.score >= 78 ? p.accentText : (r.score >= 62 ? p.warning : p.danger));
        confidenceTv.setText(r.confidence == 2 ? "High confidence" : (r.confidence == 1 ? "Medium confidence" : "Early estimate"));

        Factor[] factors = {tempFactor, habitFactor, ageFactor};
        int[] scores = {r.tempScore, r.habitScore, r.ageScore};
        for (int i = 0; i < 3; i++) {
            int sc = scores[i];
            factors[i].value.setText(sc + " / 100");
            int c = sc >= 80 ? p.arcStart : (sc >= 60 ? p.warning : p.danger);
            factors[i].bar.setProgress(sc / 100f, c);
        }

        healthVal.setText(s.healthLabel());
        healthVal.setTextColor(Ui.healthColor(p, s.health));
        int cap = s.estimatedFullCapacityMah();
        capacityVal.setText(cap > 0 ? Ui.fmtMah(cap) : "Not reported");
        cyclesVal.setText(s.cycleCount >= 0 ? String.valueOf(s.cycleCount) : "Not reported");
        if (s.hasTemp()) {
            tempVal.setText(Ui.fmtTemp(s.tempC, prefs.fahrenheit()));
            tempVal.setTextColor(Ui.tempColor(p, s.tempC));
        } else {
            tempVal.setText("—");
            tempVal.setTextColor(p.muted);
        }
        voltageVal.setText(Ui.fmtVoltage(s.voltageMv));
        boolean hasHistoryTemp = analysis != null && !Float.isNaN(analysis.maxTemp);
        maxTempVal.setText(hasHistoryTemp ? Ui.fmtTemp(analysis.maxTemp, prefs.fahrenheit()) : "—");
        maxTempVal.setTextColor(hasHistoryTemp ? Ui.tempColor(p, analysis.maxTemp) : p.muted);

        boolean hasHabits = analysis != null && analysis.totalSamples >= 2;
        if (hasHabits) {
            float soak = Math.min(100f, analysis.highSoakPct);
            soakRow.value.setText(String.format(Locale.US, "%.0f%% of charging", soak));
            soakRow.bar.setProgress(soak / 100f, soak > 30f ? p.warning : p.arcStart);
            float deep = Math.min(100f, analysis.deepDischargePct);
            deepRow.value.setText(String.format(Locale.US, "%.0f%% of discharge", deep));
            deepRow.bar.setProgress(deep / 100f, deep > 20f ? p.warning : p.arcStart);
            if (!Float.isNaN(analysis.avgChargeTemp)) {
                float avg = analysis.avgChargeTemp;
                chargeTempRow.value.setText(Ui.fmtTemp(avg, prefs.fahrenheit()));
                float cVal = Math.max(10f, Math.min(50f, avg));
                chargeTempRow.bar.setProgress((cVal - 20f) / 25f, Ui.tempColor(p, avg));
            } else {
                chargeTempRow.value.setText("—");
                chargeTempRow.bar.setProgress(0f, p.arcStart);
            }
            habitNoteTv.setText(r.habitNote + ". Built from " + analysis.totalSamples + " tracked readings.");
        } else {
            soakRow.value.setText("—"); soakRow.bar.setProgress(0f, p.arcStart);
            deepRow.value.setText("—"); deepRow.bar.setProgress(0f, p.arcStart);
            chargeTempRow.value.setText("—"); chargeTempRow.bar.setProgress(0f, p.arcStart);
            habitNoteTv.setText("No history yet. Keep Voltly open, turn on Background monitor in Alerts, or enable demo data in Settings to preview habit insights.");
        }
    }
}