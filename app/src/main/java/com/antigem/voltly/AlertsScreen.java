package com.antigem.voltly;

import android.content.res.ColorStateList;
import android.graphics.PorterDuff;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Alert rules: charge limit, low battery, temperature guard and the background monitor. */
public class AlertsScreen extends Screen {
    private static final int[] CHARGE_PRESETS = {80, 90, 100};

    private LinearLayout permissionBanner, chargeBody, lowBody, tempBody;
    private TextView permissionTitle, permissionBody, permissionAction;
    private ToggleSwitch swCharge, swLow, swTemp, swMonitor;
    private TextView chargeValueTv, lowValueTv, tempValueTv;
    private SeekBar chargeSeek, lowSeek, tempSeek;
    private final TextView[] presetViews = new TextView[3];
    private TextView chargeStartTv, chargeEndTv, lowStartTv, lowEndTv, tempStartTv, tempEndTv;
    private TextView monitorStateTv, testTv;
    private View monitorDot;

    public AlertsScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        addTitle("Alerts", "Gentle nudges that protect your battery.");

        // Notification permission banner
        permissionBanner = Ui.col(a);
        permissionBanner.setBackground(Ui.round(p.warningSoft, 20, a));
        permissionBanner.setPadding(Ui.dp(a, 14), Ui.dp(a, 13), Ui.dp(a, 14), Ui.dp(a, 13));
        LinearLayout bannerRow = Ui.row(a);
        bannerRow.setGravity(Gravity.TOP);
        FrameLayout warnBadge = Ui.badge(a, R.drawable.ic_bell, p.warning, 36, 19);
        bannerRow.addView(warnBadge, new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
        LinearLayout bcol = Ui.col(a);
        permissionTitle = Ui.tv(a, "Notifications are blocked", 13.5f, 700, p.warning);
        bcol.addView(permissionTitle);
        permissionBody = Ui.body(a, "Allow notifications so Voltly can nudge you at your charge limit and when the battery runs low.", 12f, p.muted);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pblp.topMargin = Ui.dp(a, 4);
        bcol.addView(permissionBody, pblp);
        permissionAction = Ui.tv(a, "Allow notifications", 12.5f, 700, p.onAccent);
        permissionAction.setGravity(Gravity.CENTER);
        permissionAction.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        permissionAction.setBackground(Ui.ripple(Ui.round(p.warning, 14, a), 0x40000000));
        permissionAction.setClickable(true);
        permissionAction.setOnClickListener(v -> {
            if (!Notifier.hasPermission(a)) a.requestNotificationPermission(null);
            else Ui.openAppNotificationSettings(a);
        });
        LinearLayout.LayoutParams palp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        palp.topMargin = Ui.dp(a, 10);
        bcol.addView(permissionAction, palp);
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bclp.leftMargin = Ui.dp(a, 11);
        bannerRow.addView(bcol, bclp);
        permissionBanner.addView(bannerRow);
        LinearLayout.LayoutParams pnlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pnlp.bottomMargin = Ui.dp(a, 14);
        permissionBanner.setVisibility(View.GONE);
        content.addView(permissionBanner, pnlp);

        sectionLabel("Alert rules", -4, 10);

        // ---------- Charge limit ----------
        LinearLayout chargeCard = newCard(0);
        LinearLayout chHead = Ui.row(a);
        chHead.addView(Ui.badge(a, R.drawable.ic_bolt, p.accentText, 40, 21), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout chCol = Ui.col(a);
        chCol.addView(Ui.tv(a, "Charge limit", 15.5f, 700, p.text));
        TextView chSub = Ui.tv(a, "Nudge me when charging reaches my target.", 12f, 500, p.muted);
        LinearLayout.LayoutParams chslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chslp.topMargin = Ui.dp(a, 3);
        chCol.addView(chSub, chslp);
        LinearLayout.LayoutParams chclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        chclp.leftMargin = Ui.dp(a, 12);
        chHead.addView(chCol, chclp);
        swCharge = new ToggleSwitch(a, p, prefs.alertCharge());
        swCharge.setContentDescription("Charge limit alert");
        chHead.addView(swCharge, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 30)));
        chargeCard.addView(chHead);

        chargeBody = Ui.col(a);
        LinearLayout chValueRow = Ui.row(a);
        chargeValueTv = Ui.tv(a, "80%", 36f, 800, p.text);
        chargeValueTv.setLetterSpacing(-0.02f);
        chValueRow.addView(chargeValueTv);
        TextView chTarget = Ui.tv(a, "target", 12.5f, 500, p.muted);
        LinearLayout.LayoutParams chtlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chtlp.leftMargin = Ui.dp(a, 8);
        chtlp.topMargin = Ui.dp(a, 14);
        chValueRow.addView(chTarget, chtlp);
        chValueRow.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        chValueRow.addView(Ui.pill(a, "LONGEVITY PICK", p.accentText, p.accentSoft));
        chargeBody.addView(chValueRow);

        chargeStartTv = Ui.tv(a, "60%", 10.5f, 600, p.faint);
        chargeEndTv = Ui.tv(a, "100%", 10.5f, 600, p.faint);

        chargeSeek = new SeekBar(a);
        chargeSeek.setMax(8);
        styleSeek(chargeSeek);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cslp.topMargin = Ui.dp(a, 6);
        chargeBody.addView(chargeSeek, cslp);

        LinearLayout chRange = Ui.row(a);
        chRange.addView(chargeStartTv);
        chRange.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        chRange.addView(chargeEndTv);
        chargeBody.addView(chRange);

        LinearLayout presetRow = Ui.row(a);
        for (int i = 0; i < 3; i++) {
            final int val = CHARGE_PRESETS[i];
            TextView pv = Ui.tv(a, val + "%", 12.5f, 700, p.muted);
            pv.setGravity(Gravity.CENTER);
            pv.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
            pv.setClickable(true);
            pv.setOnClickListener(v -> {
                prefs.setChargeLimit(val);
                prefs.setChargeFired(false);
                updateChargeUi();
                a.checkAlertsNow();
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) plp.leftMargin = Ui.dp(a, 8);
            presetRow.addView(pv, plp);
            presetViews[i] = pv;
        }
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = Ui.dp(a, 12);
        chargeBody.addView(presetRow, prlp);

        TextView chFoot = Ui.tv(a, "Charging to 80–90% most days can roughly double the cycle life of a lithium-ion cell compared with staying at 100%.", 11.5f, 500, p.faint);
        chFoot.setLineSpacing(Ui.dp(a, 2.5f), 1f);
        LinearLayout.LayoutParams chflp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chflp.topMargin = Ui.dp(a, 10);
        chargeBody.addView(chFoot, chflp);

        LinearLayout.LayoutParams chblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chblp.topMargin = Ui.dp(a, 10);
        chargeCard.addView(chargeBody, chblp);
        content.addView(chargeCard);

        chargeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                prefs.setChargeLimit(60 + progress * 5);
                prefs.setChargeFired(false);
                updateChargeUi();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { a.checkAlertsNow(); }
        });
        swCharge.setOnCheckedChangeListener((v, on) -> {
            prefs.setAlertCharge(on);
            prefs.setChargeFired(false);
            if (on && !prefs.monitor()) a.requestMonitorEnable();
            updateChargeUi();
            a.checkAlertsNow();
        });

        // ---------- Low battery ----------
        LinearLayout lowCard = newCard(12);
        LinearLayout loHead = Ui.row(a);
        loHead.addView(Ui.badge(a, R.drawable.ic_battery, p.warning, 40, 21), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout loCol = Ui.col(a);
        loCol.addView(Ui.tv(a, "Low battery", 15.5f, 700, p.text));
        TextView loSub = Ui.tv(a, "Remind me to plug in before I run out.", 12f, 500, p.muted);
        LinearLayout.LayoutParams loslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loslp.topMargin = Ui.dp(a, 3);
        loCol.addView(loSub, loslp);
        LinearLayout.LayoutParams loclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        loclp.leftMargin = Ui.dp(a, 12);
        loHead.addView(loCol, loclp);
        swLow = new ToggleSwitch(a, p, prefs.alertLow());
        swLow.setContentDescription("Low battery alert");
        loHead.addView(swLow, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 30)));
        lowCard.addView(loHead);

        lowBody = Ui.col(a);
        LinearLayout loValueRow = Ui.row(a);
        lowValueTv = Ui.tv(a, "15%", 34f, 800, p.text);
        loValueRow.addView(lowValueTv);
        TextView loLeft = Ui.tv(a, "remaining", 12.5f, 500, p.muted);
        LinearLayout.LayoutParams lollp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lollp.leftMargin = Ui.dp(a, 8);
        lollp.topMargin = Ui.dp(a, 12);
        loValueRow.addView(loLeft, lollp);
        lowBody.addView(loValueRow);

        lowStartTv = Ui.tv(a, "5%", 10.5f, 600, p.faint);
        lowEndTv = Ui.tv(a, "30%", 10.5f, 600, p.faint);
        lowSeek = new SeekBar(a);
        lowSeek.setMax(5);
        styleSeek(lowSeek);
        LinearLayout.LayoutParams lslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lslp.topMargin = Ui.dp(a, 6);
        lowBody.addView(lowSeek, lslp);
        LinearLayout loRange = Ui.row(a);
        loRange.addView(lowStartTv);
        loRange.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        loRange.addView(lowEndTv);
        lowBody.addView(loRange);

        LinearLayout.LayoutParams lblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lblp.topMargin = Ui.dp(a, 10);
        lowCard.addView(lowBody, lblp);
        content.addView(lowCard);

        lowSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                prefs.setLowLimit(5 + progress * 5);
                prefs.setLowFired(false);
                updateLowUi();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { a.checkAlertsNow(); }
        });
        swLow.setOnCheckedChangeListener((v, on) -> {
            prefs.setAlertLow(on);
            prefs.setLowFired(false);
            if (on && !prefs.monitor()) a.requestMonitorEnable();
            updateLowUi();
            a.checkAlertsNow();
        });

        // ---------- Temperature guard ----------
        LinearLayout tempCard = newCard(12);
        LinearLayout teHead = Ui.row(a);
        teHead.addView(Ui.badge(a, R.drawable.ic_thermo, p.danger, 40, 21), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout teCol = Ui.col(a);
        teCol.addView(Ui.tv(a, "Temperature guard", 15.5f, 700, p.text));
        TextView teSub = Ui.tv(a, "Alert me if the battery gets unusually hot.", 12f, 500, p.muted);
        LinearLayout.LayoutParams teslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        teslp.topMargin = Ui.dp(a, 3);
        teCol.addView(teSub, teslp);
        LinearLayout.LayoutParams teclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        teclp.leftMargin = Ui.dp(a, 12);
        teHead.addView(teCol, teclp);
        swTemp = new ToggleSwitch(a, p, prefs.alertTemp());
        swTemp.setContentDescription("Temperature guard alert");
        teHead.addView(swTemp, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 30)));
        tempCard.addView(teHead);

        tempBody = Ui.col(a);
        LinearLayout teValueRow = Ui.row(a);
        tempValueTv = Ui.tv(a, "45°C", 34f, 800, p.text);
        teValueRow.addView(tempValueTv);
        TextView teThresh = Ui.tv(a, "threshold", 12.5f, 500, p.muted);
        LinearLayout.LayoutParams tethlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tethlp.leftMargin = Ui.dp(a, 8);
        tethlp.topMargin = Ui.dp(a, 12);
        teValueRow.addView(teThresh, tethlp);
        tempBody.addView(teValueRow);

        tempStartTv = Ui.tv(a, "40°C", 10.5f, 600, p.faint);
        tempEndTv = Ui.tv(a, "55°C", 10.5f, 600, p.faint);
        tempSeek = new SeekBar(a);
        tempSeek.setMax(15);
        styleSeek(tempSeek);
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tslp.topMargin = Ui.dp(a, 6);
        tempBody.addView(tempSeek, tslp);
        LinearLayout teRange = Ui.row(a);
        teRange.addView(tempStartTv);
        teRange.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        teRange.addView(tempEndTv);
        tempBody.addView(teRange);
        TextView teFoot = Ui.tv(a, "Keeps watch whether you're charging or on battery. Many phones slow charging before this point — Voltly tells you when it's getting warm.", 11.5f, 500, p.faint);
        teFoot.setLineSpacing(Ui.dp(a, 2.5f), 1f);
        LinearLayout.LayoutParams teflp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        teflp.topMargin = Ui.dp(a, 10);
        tempBody.addView(teFoot, teflp);

        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.topMargin = Ui.dp(a, 10);
        tempCard.addView(tempBody, tblp);
        content.addView(tempCard);

        tempSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                prefs.setTempLimit(40 + progress);
                prefs.setTempFired(false);
                updateTempUi();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { a.checkAlertsNow(); }
        });
        swTemp.setOnCheckedChangeListener((v, on) -> {
            prefs.setAlertTemp(on);
            prefs.setTempFired(false);
            if (on && !prefs.monitor()) a.requestMonitorEnable();
            updateTempUi();
            a.checkAlertsNow();
        });

        // ---------- Background monitor ----------
        sectionLabel("Always-on monitoring", 22, 10);
        LinearLayout monitorCard = newCard(0);
        LinearLayout moHead = Ui.row(a);
        moHead.addView(Ui.badge(a, R.drawable.ic_activity, p.info, 40, 21), new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout moCol = Ui.col(a);
        moCol.addView(Ui.tv(a, "Background monitor", 15.5f, 700, p.text));
        TextView moSub = Ui.body(a, "A quiet notification with live stats. Required for alerts while Voltly is closed.", 12f, p.muted);
        LinearLayout.LayoutParams moslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        moslp.topMargin = Ui.dp(a, 3);
        moCol.addView(moSub, moslp);
        LinearLayout.LayoutParams moclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        moclp.leftMargin = Ui.dp(a, 12);
        moHead.addView(moCol, moclp);
        swMonitor = new ToggleSwitch(a, p, prefs.monitor());
        swMonitor.setContentDescription("Background monitor");
        LinearLayout.LayoutParams mswlp = new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 30));
        mswlp.leftMargin = Ui.dp(a, 8);
        moHead.addView(swMonitor, mswlp);
        monitorCard.addView(moHead);

        LinearLayout moState = Ui.row(a);
        moState.setBackground(Ui.round(p.surface2, 16, a));
        moState.setPadding(Ui.dp(a, 13), Ui.dp(a, 11), Ui.dp(a, 13), Ui.dp(a, 11));
        monitorDot = new View(a);
        monitorDot.setBackground(Ui.round(p.muted, 100, a));
        moState.addView(monitorDot, new LinearLayout.LayoutParams(Ui.dp(a, 8), Ui.dp(a, 8)));
        monitorStateTv = Ui.tv(a, "Off", 12.5f, 600, p.text);
        LinearLayout.LayoutParams mslp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mslp.leftMargin = Ui.dp(a, 9);
        moState.addView(monitorStateTv, mslp);
        testTv = Ui.tv(a, "Send test", 12f, 700, p.accentText);
        testTv.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 6));
        testTv.setBackground(Ui.ripple(Ui.round(p.accentSoft, 100, a), Ui.alpha(p.accent, 60)));
        testTv.setClickable(true);
        testTv.setOnClickListener(v -> a.sendTestAlert());
        moState.addView(testTv);
        LinearLayout.LayoutParams molp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        molp.topMargin = Ui.dp(a, 12);
        monitorCard.addView(moState, molp);
        content.addView(monitorCard);

        swMonitor.setOnCheckedChangeListener((v, on) -> {
            if (on) a.requestMonitorEnable();
            else a.requestMonitorDisable();
        });

        // ---------- How alerts behave ----------
        LinearLayout infoCard = newCard(14);
        infoCard.addView(Ui.tv(a, "How alerts behave", 15.5f, 700, p.text));
        addInfoRow(infoCard, "One nudge per event — no repeated buzzing.");
        addInfoRow(infoCard, "The charge alert re-arms after you unplug; the low-battery alert re-arms after charging.");
        addInfoRow(infoCard, "Rules are checked on-device whenever the battery level, plug state or temperature changes.");
        addInfoRow(infoCard, "Voltly has no internet permission. Your readings and rules never leave this phone.");
        content.addView(infoCard);
    }

    private void addInfoRow(LinearLayout parent, String text) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.TOP);
        row.addView(Ui.icon(a, R.drawable.ic_check, 15, p.accentText), new LinearLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15)));
        TextView t = Ui.body(a, text, 12.5f, p.muted);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(a, 10);
        row.addView(t, tlp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 12);
        parent.addView(row, rlp);
    }

    @SuppressWarnings("deprecation")
    private void styleSeek(SeekBar sb) {
        ColorStateList accent = ColorStateList.valueOf(p.accent);
        sb.setProgressTintList(accent);
        sb.setThumbTintList(accent);
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(p.dark ? 0xFF223043 : 0xFFDCE5EF));
        if (Build.VERSION.SDK_INT >= 21) {
            sb.setSplitTrack(false);
            sb.setProgressBackgroundTintMode(PorterDuff.Mode.SRC_IN);
        }
    }

    private void syncSwitch(ToggleSwitch sw, boolean value) {
        if (sw.isChecked() != value) sw.setChecked(value, false);
    }

    private void updateChargeUi() {
        int limit = prefs.chargeLimit();
        boolean on = prefs.alertCharge();
        syncSwitch(swCharge, on);
        chargeValueTv.setText(limit + "%");
        int target = Math.max(0, Math.min(8, (limit - 60) / 5));
        if (chargeSeek.getProgress() != target) chargeSeek.setProgress(target);
        chargeSeek.setEnabled(on);
        chargeBody.setAlpha(on ? 1f : 0.45f);
        for (int i = 0; i < 3; i++) {
            boolean selected = CHARGE_PRESETS[i] == limit;
            presetViews[i].setTextColor(selected ? p.onAccent : p.muted);
            presetViews[i].setBackground(selected ? Ui.round(p.accent, 13, a) : Ui.round(p.surface2, 13, a));
            presetViews[i].setAlpha(on ? 1f : 0.6f);
        }
    }

    private void updateLowUi() {
        int limit = prefs.lowLimit();
        boolean on = prefs.alertLow();
        syncSwitch(swLow, on);
        lowValueTv.setText(limit + "%");
        int target = Math.max(0, Math.min(5, (limit - 5) / 5));
        if (lowSeek.getProgress() != target) lowSeek.setProgress(target);
        lowSeek.setEnabled(on);
        lowBody.setAlpha(on ? 1f : 0.45f);
    }

    private void updateTempUi() {
        int limit = prefs.tempLimit();
        boolean on = prefs.alertTemp();
        boolean f = prefs.fahrenheit();
        syncSwitch(swTemp, on);
        tempValueTv.setText(Ui.fmtTempInt(limit, f));
        int target = Math.max(0, Math.min(15, limit - 40));
        if (tempSeek.getProgress() != target) tempSeek.setProgress(target);
        tempStartTv.setText(Ui.fmtTempInt(40, f));
        tempEndTv.setText(Ui.fmtTempInt(55, f));
        tempSeek.setEnabled(on);
        tempBody.setAlpha(on ? 1f : 0.45f);
    }

    private void updateMonitorUi() {
        boolean on = prefs.monitor();
        boolean can = Notifier.canNotify(a);
        syncSwitch(swMonitor, on);
        if (on && can) {
            monitorDot.setBackground(Ui.round(p.success, 100, a));
            monitorStateTv.setText("Active — watching your battery in the background");
            monitorStateTv.setTextColor(p.text);
        } else if (on) {
            monitorDot.setBackground(Ui.round(p.warning, 100, a));
            monitorStateTv.setText("Active, but notifications are blocked");
            monitorStateTv.setTextColor(p.warning);
        } else {
            monitorDot.setBackground(Ui.round(p.muted, 100, a));
            monitorStateTv.setText("Off — alerts won't fire while Voltly is closed");
            monitorStateTv.setTextColor(p.muted);
        }
        boolean testable = on && can;
        testTv.setAlpha(testable ? 1f : 0.4f);
        testTv.setEnabled(testable);
    }

    private void updatePermissionBanner() {
        boolean can = Notifier.canNotify(a);
        permissionBanner.setVisibility(can ? View.GONE : View.VISIBLE);
        if (can) return;
        if (!Notifier.hasPermission(a)) {
            permissionTitle.setText("Notifications are blocked");
            permissionBody.setText("Allow notifications so Voltly can nudge you at your charge limit and when the battery runs low.");
            permissionAction.setText("Allow notifications");
        } else {
            permissionTitle.setText("Notifications are turned off");
            permissionBody.setText("Battery alerts are disabled in system settings for Voltly. Turn them on so alerts can reach you.");
            permissionAction.setText("Open notification settings");
        }
    }

    @Override public void refresh(BatterySnapshot s) {
        updatePermissionBanner();
        updateChargeUi();
        updateLowUi();
        updateTempUi();
        updateMonitorUi();
    }

    @Override public void onShow() {
        updatePermissionBanner();
        updateMonitorUi();
    }
}