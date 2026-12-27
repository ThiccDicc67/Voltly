package com.antigem.voltly;

import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Dedicated charging-session history tab. */
final class ChargeScreen extends Screen {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout rows;
    private TextView status;
    private int seq = 0;
    ChargeScreen(MainActivity a) { super(a); build(); }
    private void build() {
        addTitle("Charging", "Your charging sessions, power and temperature.");
        LinearLayout head = Ui.row(a);
        head.addView(Ui.sectionLabel(a, "CHARGE SESSIONS", p), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = Ui.tv(a, "Refresh", 12f, 700, p.accentText);
        refresh.setOnClickListener(v -> reload());
        head.addView(refresh);
        content.addView(head, matchWrap(0));
        status = Ui.body(a, "Loading charging sessions…", 12.5f, p.muted);
        status.setGravity(Gravity.CENTER);
        content.addView(status, matchWrap(12));
        rows = Ui.col(a);
        content.addView(rows, matchWrap(8));
    }
    void invalidateData() { seq++; }
    @Override public void onShow() { reload(); }
    private void reload() {
        final int token = ++seq;
        status.setText("Updating charge history…");
        status.setVisibility(android.view.View.VISIBLE);
        io.execute(() -> {
            long now = System.currentTimeMillis();
            List<HistoryStore.Sample> samples = prefs.demoHistory() ? DemoData.generate(now) : HistoryStore.get(a).querySince(now - HistoryStore.RETENTION_MS);
            HistoryMath.Analysis analysis = HistoryMath.analyze(samples, now - HistoryStore.RETENTION_MS, now);
            a.runOnUiThread(() -> { if (token == seq && !a.isFinishing()) render(analysis); });
        });
    }
    private void render(HistoryMath.Analysis analysis) {
        rows.removeAllViews();
        List<HistoryMath.Session> sessions = analysis.sessions;
        if (sessions.isEmpty()) { status.setText("No charging sessions recorded yet. Keep background monitoring enabled."); return; }
        status.setText(sessions.size() + " charge sessions · last 30 days");
        for (HistoryMath.Session s : sessions) {
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.cardBg(p, a));
            card.setPadding(Ui.dp(a, 15), Ui.dp(a, 13), Ui.dp(a, 15), Ui.dp(a, 13));
            LinearLayout top = Ui.row(a);
            LinearLayout left = Ui.col(a);
            left.addView(Ui.tv(a, s.startLevel + "% → " + s.endLevel + "%", 16f, 800, p.text));
            left.addView(Ui.tv(a, Ui.fmtDayTime(s.startTs) + " · " + Ui.fmtDuration(s.durationMs()), 11.5f, 500, p.muted), matchWrap(4));
            top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(Ui.tv(a, "+" + s.gain() + "%", 15f, 800, p.accentText));
            card.addView(top);
            String maxTemp = Float.isNaN(s.maxTemp) ? "—" : Ui.fmtTemp(s.maxTemp, prefs.fahrenheit());
            card.addView(Ui.tv(a, "Average " + fmt(s.avgPower) + " W   ·   Peak " + fmt(s.maxPower) + " W\nMax temp " + maxTemp, 11.5f, 600, p.muted), matchWrap(9));
            rows.addView(card, matchWrap(8));
        }
    }
    private String fmt(float v) { return Float.isNaN(v) ? "—" : String.format(java.util.Locale.US, "%.1f", v); }
    @Override public void refresh(BatterySnapshot s) { }
}