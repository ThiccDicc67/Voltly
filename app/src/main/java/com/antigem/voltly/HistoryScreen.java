package com.antigem.voltly;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All saved battery-drain sessions retained locally for the last 30 days. */
final class HistoryScreen extends Screen {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout rows;
    private TextView status;
    private boolean loading;

    HistoryScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        addTitle("History", "Your previous battery sessions from the last 30 days.");
        LinearLayout head = Ui.row(a);
        TextView label = Ui.sectionLabel(a, "ALL SESSIONS", p);
        head.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = Ui.tv(a, "Refresh", 12f, 700, p.accentText);
        refresh.setPadding(Ui.dp(a, 10), Ui.dp(a, 7), Ui.dp(a, 10), Ui.dp(a, 7));
        refresh.setBackground(Ui.ripple(Ui.round(p.accentSoft, 100, a), Ui.alpha(p.accent, 55)));
        refresh.setOnClickListener(v -> reload());
        head.addView(refresh);
        content.addView(head, matchWrap(0));

        status = Ui.body(a, "Loading saved sessions…", 12.5f, p.muted);
        status.setGravity(Gravity.CENTER);
        content.addView(status, matchWrap(18));
        rows = Ui.col(a);
        content.addView(rows, matchWrap(12));
        TextView foot = Ui.body(a, "Sessions stay on this phone. Older records are automatically removed after 30 days.", 11.5f, p.faint);
        foot.setGravity(Gravity.CENTER);
        content.addView(foot, matchWrap(18));
    }

    @Override public void onShow() { reload(); }

    void reload() {
        if (loading) return;
        loading = true;
        status.setVisibility(View.VISIBLE);
        status.setText("Updating session history…");
        io.execute(() -> {
            HistoryStore store = HistoryStore.get(a);
            store.refreshSessionsSync();
            List<SessionMath.Record> saved = store.loadSessions();
            long cutoff = System.currentTimeMillis() - HistoryStore.RETENTION_MS;
            List<SessionMath.Record> kept = new ArrayList<>();
            for (SessionMath.Record r : saved) if (r.startTs >= cutoff && !r.ongoing) kept.add(r);
            a.runOnUiThread(() -> {
                loading = false;
                render(kept);
            });
        });
    }

    private void render(List<SessionMath.Record> saved) {
        rows.removeAllViews();
        if (saved.isEmpty()) {
            status.setText("No previous sessions yet. Voltly will save them as it records battery history.");
            status.setVisibility(View.VISIBLE);
            return;
        }
        status.setText(saved.size() + " sessions · newest first");
        status.setVisibility(View.VISIBLE);
        for (int i = 0; i < saved.size(); i++) {
            SessionMath.Record r = saved.get(i);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.cardBg(p, a));
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
            LinearLayout top = Ui.row(a);
            LinearLayout left = Ui.col(a);
            left.addView(Ui.tv(a, r.startLevel + "%  →  " + r.endLevel + "%", 16f, 800, p.text));
            TextView date = Ui.tv(a, Ui.fmtDayTime(r.startTs) + " · " + Ui.fmtDuration(r.durationMs()), 11.5f, 500, p.muted);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.dp(a, 4);
            left.addView(date, dlp);
            top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout right = Ui.col(a);
            right.setGravity(Gravity.END);
            right.addView(Ui.tv(a, "−" + r.drop() + "%", 15f, 700, p.warning));
            TextView rate = Ui.tv(a, Float.isNaN(r.avgRate) ? "—" : String.format(java.util.Locale.US, "%.1f%%/h", r.avgRate), 11f, 600, p.muted);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(a, 4);
            right.addView(rate, rlp);
            top.addView(right);
            card.addView(top);
            TextView details = Ui.tv(a, "Screen on " + AppUsageUi.fmtDur(r.screenOnMs) +
                    "  ·  Screen off " + AppUsageUi.fmtDur(r.screenOffMs) +
                    "  ·  " + (r.apps.size()) + " apps", 11f, 500, p.faint);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(a, 10);
            card.addView(details, tlp);
            card.setClickable(true);
            card.setOnClickListener(v -> SessionDetailSheet.show(a, r, a.snapshot == null ? -1 : a.snapshot.estimatedFullCapacityMah(), prefs.demoHistory()));
            LinearLayout.LayoutParams clp = matchWrap(i == 0 ? 0 : 10);
            rows.addView(card, clp);
        }
    }

    @Override public void refresh(BatterySnapshot s) { }
}
