package com.antigem.voltly;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Standalone crash-report viewer. Declared with a plain framework theme and built from framework
 * widgets only, so it can still open when the main screen fails during theme or view setup.
 */
public class CrashActivity extends Activity {
    private static final int BG = 0xFF070B10;
    private static final int CARD = 0xFF0F151E;
    private static final int TEXT = 0xFFF2F6FB;
    private static final int MUTED = 0xFF8FA0B5;
    private static final int ACCENT = 0xFFC6FF4A;

    private String report;

    // DEBUG: copies the crash report on focus; removed in release.
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) CrashGuard.copyToClipboard(this, "VOLTLY_CRASH_VIEW\n" + report);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String pending = CrashGuard.pending(this);
        report = pending != null ? pending : "No crash report was saved.";
        buildUi(pending != null);
    }

    private void buildUi(boolean hasReport) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(56), dp(20), dp(28));

        TextView title = new TextView(this);
        title.setText(hasReport ? "Voltly crash report" : "Voltly diagnostics");
        title.setTextSize(24f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(TEXT);
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText(hasReport
                ? "This report is stored only on your device. Use Copy or Share to send it to someone who can help."
                : "The last run did not record a crash. The report was cleared or the app stopped before Java crash handling started.");
        sub.setTextSize(13.5f);
        sub.setTextColor(MUTED);
        sub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        col.addView(sub, slp);

        TextView body = new TextView(this);
        body.setText(report);
        body.setTextSize(11f);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextColor(0xFFDCE6F2);
        body.setTextIsSelectable(true);
        body.setPadding(dp(14), dp(14), dp(14), dp(14));
        body.setBackground(Ui.round(CARD, 16, this));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(16);
        col.addView(body, blp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(18);
        col.addView(buttons, rlp);

        buttons.addView(button("Copy", false, v -> {
            boolean ok = CrashGuard.copyToClipboard(this, report);
            Ui.toast(this, ok ? "Crash report copied" : "Clipboard is unavailable");
        }), weighted(0, dp(8)));
        if (hasReport) {
            buttons.addView(button("Share", false, v -> {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT, "Voltly crash report");
                    send.putExtra(Intent.EXTRA_TEXT, report);
                    startActivity(Intent.createChooser(send, "Share crash report"));
                } catch (Exception e) {
                    Ui.toast(this, "No app available to share the report");
                }
            }), weighted(1, dp(8)));
        }
        buttons.addView(button("Continue to app", true, v -> {
            CrashGuard.clear(this);
            Intent main = new Intent(this, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(main);
            finish();
        }), weighted(hasReport ? 2 : 1, dp(8)));

        if (hasReport) {
            TextView note = new TextView(this);
            note.setText("If the app keeps bringing you back here, tap Share and send the report.");
            note.setTextSize(12f);
            note.setTextColor(MUTED);
            note.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(16);
            col.addView(note, nlp);
        }

        scroll.addView(col, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private TextView button(String label, boolean primary, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(primary ? 0xFF081018 : TEXT);
        t.setPadding(dp(6), dp(14), dp(6), dp(14));
        t.setBackground(Ui.round(primary ? ACCENT : 0xFF172230, 18, this));
        t.setClickable(true);
        t.setOnClickListener(click);
        return t;
    }

    private LinearLayout.LayoutParams weighted(int index, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (index > 0) lp.leftMargin = gap;
        return lp;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}