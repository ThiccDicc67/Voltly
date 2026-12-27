package com.antigem.voltly;

import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Base class for the six scrollable tabs. Screens are rebuilt on theme changes. */
abstract class Screen {
    protected final MainActivity a;
    protected final Palette p;
    protected final Prefs prefs;
    protected final ScrollView scroll;
    protected final LinearLayout content;

    Screen(MainActivity a) {
        this.a = a;
        this.p = a.pal;
        this.prefs = a.prefs;
        scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(ScrollView.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(p.bg);
        content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(a, 20), Ui.dp(a, 16), Ui.dp(a, 20), Ui.dp(a, 28));
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public ScrollView root() { return scroll; }

    public abstract void refresh(BatterySnapshot s);

    public void onShow() { }

    protected LinearLayout newCard(float topMarginDp) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.cardBg(p, a));
        c.setPadding(Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(a, topMarginDp);
        c.setLayoutParams(lp);
        return c;
    }

    /** Standard screen header with a 28sp title and a soft subtitle. */
    protected void addTitle(String title, String subtitle) {
        TextView t = Ui.tv(a, title, 28f, 800, p.text);
        content.addView(t);
        TextView s = Ui.body(a, subtitle, 13.5f, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 5);
        slp.bottomMargin = Ui.dp(a, 18);
        content.addView(s, slp);
    }

    protected TextView sectionLabel(String text, float topDp, float bottomDp) {
        TextView t = Ui.sectionLabel(a, text, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(a, topDp);
        lp.bottomMargin = Ui.dp(a, bottomDp);
        lp.leftMargin = Ui.dp(a, 4);
        t.setLayoutParams(lp);
        content.addView(t);
        return t;
    }

    protected LinearLayout.LayoutParams matchWrap(float topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(a, topDp);
        return lp;
    }

    protected void addSpacer(float dp) {
        android.view.View v = new android.view.View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(a, dp)));
        content.addView(v);
    }
}