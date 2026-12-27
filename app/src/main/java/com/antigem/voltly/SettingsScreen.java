package com.antigem.voltly;

import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/** Appearance, units, monitoring, data controls and system shortcuts. */
public class SettingsScreen extends Screen {
    private interface IndexListener { void onSelect(int index); }

    private static final String[] THEME_KEYS = {"system", "light", "dark"};
    private static final String[] THEME_LABELS = {"System", "Light", "Dark"};
    private static final int[] CAPACITY_PRESETS = {5000, 6000, 7000, 7500};

    private TextView[] themeChips, unitChips, cellChips;
    private ToggleSwitch swMonitor, swRecord, swDemo;
    private AlertsScreen embeddedAlerts;
    private TextView capacityValue, capacitySub, cellNote;

    public SettingsScreen(MainActivity a) {
        super(a);
        build();
    }

    private void build() {
        addTitle("Settings", "Make Voltly feel like yours.");

        // ================= APPEARANCE =================
        sectionLabel("Appearance", 0, 10);
        LinearLayout appearance = newCard(0);

        addSettingLabel(appearance, "Theme", "System follows your phone's dark mode.", 0);
        themeChips = addSegment(appearance, THEME_LABELS, themeIndex(prefs.theme()), idx -> {
            if (!THEME_KEYS[idx].equals(prefs.theme())) {
                prefs.setTheme(THEME_KEYS[idx]);
                a.recreate();
            }
        });
        styleSegment(themeChips, themeIndex(prefs.theme()));

        addDivider(appearance, 18, 16);
        Palette.Accent currentAccent = Palette.accent(prefs.accent());
        addSettingLabel(appearance, "Accent color", "One palette drives gauges, charts and highlights.", 0);
        LinearLayout swatches = Ui.row(a);
        for (Palette.Accent acc : Palette.accents()) {
            boolean selected = acc.key.equals(prefs.accent());
            FrameLayout sw = new FrameLayout(a);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(acc.c1);
            if (selected) oval.setStroke(Ui.dp(a, 2.5f), p.text);
            sw.setBackground(Ui.ripple(oval, Ui.alpha(p.onAccent, 70)));
            if (selected) {
                ImageView check = Ui.icon(a, R.drawable.ic_check, 18, p.onAccent);
                FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18));
                clp.gravity = Gravity.CENTER;
                sw.addView(check, clp);
            }
            sw.setContentDescription(acc.name + " accent");
            sw.setClickable(true);
            sw.setOnClickListener(v -> {
                if (!acc.key.equals(prefs.accent())) {
                    prefs.setAccent(acc.key);
                    a.recreate();
                }
            });
            LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40));
            swlp.rightMargin = Ui.dp(a, 12);
            swatches.addView(sw, swlp);
        }
        swatches.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        swatches.addView(Ui.pill(a, currentAccent.name, p.accentText, p.accentSoft));
        LinearLayout.LayoutParams swlp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swlp2.topMargin = Ui.dp(a, 12);
        appearance.addView(swatches, swlp2);

        addDivider(appearance, 18, 16);
        addSettingLabel(appearance, "Temperature unit", "Used across gauges, alerts and specs.", 0);
        unitChips = addSegment(appearance, new String[]{"°C", "°F"}, prefs.fahrenheit() ? 1 : 0, idx -> {
            boolean wantF = idx == 1;
            if (prefs.fahrenheit() != wantF) {
                prefs.setFahrenheit(wantF);
                styleSegment(unitChips, idx);
                a.refreshAll();
            }
        });
        styleSegment(unitChips, prefs.fahrenheit() ? 1 : 0);
        content.addView(appearance);

        // ================= ALERTS =================
        // Reuse the alert rules UI, but leave its background-monitor controls in the
        // dedicated Monitoring section below to avoid duplicate switches.
        embeddedAlerts = new AlertsScreen(a);
        LinearLayout alertContent = embeddedAlerts.content;
        View alertInfo = alertContent.getChildAt(alertContent.getChildCount() - 1);
        alertContent.removeView(alertInfo);
        for (int i = 0; i < 7 && alertContent.getChildCount() > 0; i++) {
            View child = alertContent.getChildAt(0);
            alertContent.removeViewAt(0);
            content.addView(child);
        }
        content.addView(alertInfo);

        // ================= MONITORING =================
        sectionLabel("Monitoring", 22, 10);
        LinearLayout monitoring = newCard(0);
        swMonitor = addToggleRow(monitoring, R.drawable.ic_activity, p.info,
                "Background monitor", "Live notification and alert checks while Voltly is closed.", prefs.monitor(), 0, true);
        swMonitor.setOnCheckedChangeListener((v, on) -> {
            if (on) a.requestMonitorEnable(); else a.requestMonitorDisable();
        });
        addDivider(monitoring, 16, 16);
        swRecord = addToggleRow(monitoring, R.drawable.ic_clock, p.accentText,
                "Record battery history", "Keep 30 days of readings on this device for charts and health insights.", prefs.recordHistory(), 0, true);
        swRecord.setOnCheckedChangeListener((v, on) -> {
            prefs.setRecordHistory(on);
            if (on) prefs.setLastLog(0L, -1, -1);
        });
        content.addView(monitoring);

        // ================= BATTERY =================
        sectionLabel("Battery", 22, 10);
        LinearLayout battery = newCard(0);

        LinearLayout capRow = Ui.row(a);
        capRow.addView(Ui.badge(a, R.drawable.ic_battery, p.accentText, 38, 20),
                new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
        LinearLayout capCol = Ui.col(a);
        capCol.addView(Ui.tv(a, "Design capacity", 13.5f, 700, p.text));
        capacitySub = Ui.body(a, "Rated full-charge capacity used in stats and time estimates.", 11.5f, p.muted);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cslp.topMargin = Ui.dp(a, 3);
        capCol.addView(capacitySub, cslp);
        LinearLayout.LayoutParams cclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cclp.leftMargin = Ui.dp(a, 12);
        cclp.rightMargin = Ui.dp(a, 4);
        capRow.addView(capCol, cclp);
        capacityValue = Ui.tv(a, "—", 13f, 700, p.accentText);
        LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cvlp.leftMargin = Ui.dp(a, 8);
        capRow.addView(capacityValue, cvlp);
        capRow.addView(Ui.icon(a, R.drawable.ic_chevron_right, 18, p.faint),
                new LinearLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18)));
        capRow.setPadding(Ui.dp(a, 2), Ui.dp(a, 10), Ui.dp(a, 2), Ui.dp(a, 10));
        capRow.setBackground(Ui.ripple(new ColorDrawable(Color.TRANSPARENT), Ui.alpha(p.accent, 45)));
        capRow.setClickable(true);
        capRow.setOnClickListener(v -> showCapacitySheet());
        battery.addView(capRow);

        addDivider(battery, 6, 10);
        addSettingLabel(battery, "Cell configuration", "Series cells used to scale voltage, current and power.", 0);
        cellChips = addSegment(battery, new String[]{"Auto", "1 cell", "2 cells"}, cellsIndex(prefs.cellsOverride()), idx -> {
            if (prefs.cellsOverride() != idx) {
                prefs.setCellsOverride(idx);
                styleSegment(cellChips, idx);
                a.reloadSnapshot();
            }
        });
        styleSegment(cellChips, cellsIndex(prefs.cellsOverride()));
        cellNote = Ui.tv(a, "", 11f, 500, p.faint);
        LinearLayout.LayoutParams cnlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cnlp.topMargin = Ui.dp(a, 8);
        battery.addView(cellNote, cnlp);
        content.addView(battery);

        // ================= DATA =================
        sectionLabel("Data", 22, 10);
        LinearLayout data = newCard(0);
        swDemo = addToggleRow(data, R.drawable.ic_trends, p.warning,
                "Demo history", "Preview charts and habits with generated sample readings. Your real data is never overwritten.", prefs.demoHistory(), 0, true);
        swDemo.setOnCheckedChangeListener((v, on) -> {
            prefs.setDemoHistory(on);
            a.onDemoHistoryChanged();
        });
        addDivider(data, 16, 6);
        addActionRow(data, R.drawable.ic_share, p.accentText, "Export history (CSV)",
                "Share your tracked readings as a spreadsheet.", p.text, false, this::exportHistory);
        addDivider(data, 6, 6);
        addActionRow(data, R.drawable.ic_trash, p.danger, "Clear history",
                "Permanently delete all recorded readings on this device.", p.danger, false, this::confirmClearHistory);
        content.addView(data);

        // ================= SYSTEM =================
        sectionLabel("System & shortcuts", 22, 10);
        LinearLayout system = newCard(0);
        addActionRow(system, R.drawable.ic_leaf, p.success, "Battery Saver",
                "Open Android's battery saver settings.", p.text, true, () -> Ui.openBatterySaver(a));
        addDivider(system, 10, 10);
        addActionRow(system, R.drawable.ic_trends, p.info, "Battery usage",
                "See which apps are using the most battery.", p.text, true, () -> Ui.openBatteryUsage(a));
        addDivider(system, 10, 10);
        addActionRow(system, R.drawable.ic_apps, p.accentText, "Usage access",
                "Required for the Apps tab's per-app drain estimates.", p.text, true, () -> Ui.openUsageAccessSettings(a));
        addDivider(system, 10, 10);
        addActionRow(system, R.drawable.ic_bell, p.accentText, "Notification settings",
                "Manage alert and monitor notifications.", p.text, true, () -> Ui.openAppNotificationSettings(a));
        content.addView(system);

        // ================= ABOUT =================
        sectionLabel("About", 22, 10);
        LinearLayout about = newCard(0);
        LinearLayout brand = Ui.row(a);
        brand.addView(Ui.badge(a, R.drawable.ic_bolt, p.accentText, 46, 25), new LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46)));
        LinearLayout brandCol = Ui.col(a);
        brandCol.addView(Ui.tv(a, "Voltly", 18f, 800, p.text));
        TextView ver = Ui.tv(a, "Version " + BuildInfo.VERSION_NAME + "  •  Made for Android", 11.5f, 500, p.muted);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(a, 3);
        brandCol.addView(ver, vlp);
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bclp.leftMargin = Ui.dp(a, 12);
        brand.addView(brandCol, bclp);
        about.addView(brand);
        TextView blurb = Ui.body(a, "A private, modern battery companion. No ads, no accounts, no trackers — and no internet permission at all.", 12.5f, p.muted);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(a, 14);
        about.addView(blurb, blp);
        addDivider(about, 16, 6);
        addActionRow(about, R.drawable.ic_lock, p.success, "Privacy",
                "What Voltly reads, stores and never does.", p.text, false, () -> a.showInfoSheet("Privacy, by design",
                "Voltly reads the battery information Android shares with apps: level, charging state, voltage, temperature, current, charge counter, health and cycle count when available.\n\nEverything else — your settings, alert rules and up to 30 days of battery history — is stored only in this app's private storage on this phone.\n\nApps (optional): if you turn on Usage access in system settings, Voltly reads Android's local usage events (which app was in the foreground, screen on/off times and foreground-service intervals) to estimate per-app drain from your own battery history. Those events are processed and kept only on this device, are not shared, and you can revoke access at any time.\n\nVoltly does not request the internet permission. There are no analytics, ads, accounts or crash reporters. Nothing is uploaded or sold. Uninstalling the app removes all of its data.\n\nBattery health scores, time estimates and per-app drain are careful approximations, not manufacturer diagnostics."));
        addDivider(about, 6, 6);
        addActionRow(about, R.drawable.ic_info, p.muted, "Open-source licenses",
                "Typeface and component credits.", p.text, false, () -> a.showInfoSheet("Open-source licenses",
                "Manrope typeface\nCopyright © 2018 The Manrope Project Authors. Licensed under the SIL Open Font License, Version 1.1.\n\nVoltly is built on the Android framework and Material design language. Icons are original vector assets inspired by Material Symbols (Apache License 2.0).\n\nAndroid is a trademark of Google LLC."));
        content.addView(about);

        TextView foot = Ui.tv(a, "Voltly " + BuildInfo.VERSION_NAME + "  •  Private by design  •  No internet permission", 11.5f, 600, p.faint);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(a, 20);
        flp.bottomMargin = Ui.dp(a, 4);
        content.addView(foot, flp);
    }

    // ---------- Building blocks ----------

    private static int themeIndex(String key) {
        for (int i = 0; i < THEME_KEYS.length; i++) if (THEME_KEYS[i].equals(key)) return i;
        return 0;
    }

    private void addSettingLabel(LinearLayout parent, String title, String subtitle, float topDp) {
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, title, 13.5f, 700, p.text));
        TextView sub = Ui.tv(a, subtitle, 11.5f, 500, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(a, topDp);
        parent.addView(col, lp);
    }

    private void addDivider(LinearLayout parent, float topDp, float bottomDp) {
        View v = new View(a);
        v.setBackgroundColor(p.strokeSoft);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 1));
        lp.topMargin = Ui.dp(a, topDp);
        lp.bottomMargin = Ui.dp(a, bottomDp);
        parent.addView(v, lp);
    }

    private TextView[] addSegment(LinearLayout parent, String[] labels, int selected, IndexListener listener) {
        LinearLayout seg = Ui.row(a);
        seg.setBackground(Ui.round(p.surface2, 16, a));
        seg.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        TextView[] chips = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            final int position = i;
            TextView chip = Ui.tv(a, labels[i], 12.5f, 700, p.muted);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> listener.onSelect(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(a, 4);
            seg.addView(chip, lp);
            chips[i] = chip;
        }
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = Ui.dp(a, 11);
        parent.addView(seg, segLp);
        return chips;
    }

    private void styleSegment(TextView[] chips, int selected) {
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == selected;
            chips[i].setTextColor(on ? p.onAccent : p.muted);
            chips[i].setBackground(on ? Ui.round(p.accent, 13, a) : null);
        }
    }

    private ToggleSwitch addToggleRow(LinearLayout parent, int iconRes, int color, String title, String subtitle, boolean checked, float topDp, boolean dividerAfter) {
        LinearLayout row = Ui.row(a);
        row.addView(Ui.badge(a, iconRes, color, 38, 20), new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, title, 13.5f, 700, p.text));
        TextView sub = Ui.body(a, subtitle, 11.5f, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        clp.rightMargin = Ui.dp(a, 4);
        row.addView(col, clp);
        ToggleSwitch sw = new ToggleSwitch(a, p, checked);
        sw.setContentDescription(title);
        row.addView(sw, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 30)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, topDp);
        parent.addView(row, rlp);
        return sw;
    }

    private void addActionRow(LinearLayout parent, int iconRes, int color, String title, String subtitle, int titleColor, boolean leadingDivider, Runnable action) {
        LinearLayout row = Ui.row(a);
        row.addView(Ui.badge(a, iconRes, color, 38, 20), new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
        LinearLayout col = Ui.col(a);
        col.addView(Ui.tv(a, title, 13.5f, 700, titleColor));
        TextView sub = Ui.tv(a, subtitle, 11.5f, 500, p.muted);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(a, 3);
        col.addView(sub, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(a, 12);
        row.addView(col, clp);
        row.addView(Ui.icon(a, R.drawable.ic_chevron_right, 18, p.faint));
        row.setPadding(Ui.dp(a, 2), Ui.dp(a, 10), Ui.dp(a, 2), Ui.dp(a, 10));
        row.setBackground(Ui.ripple(new ColorDrawable(Color.TRANSPARENT), Ui.alpha(p.accent, 45)));
        row.setClickable(true);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(a, 4);
        parent.addView(row, rlp);
    }

    // ---------- Actions ----------

    private void exportHistory() {
        final File out = ExportProvider.fileFor(a);
        final File sessionsOut = ExportProvider.fileFor(a, ExportProvider.SESSIONS_FILE_NAME);
        Ui.toast(a, "Preparing CSV files…");
        HistoryStore.get(a).exportCsvAsync(out, sessionsOut, (ok, rows, sessionRows) -> {
            if (!ok) { Ui.toast(a, "Couldn't create the export files"); return; }
            if (rows == 0 && sessionRows == 0) { Ui.toast(a, "No history to export yet"); return; }
            Uri readingsUri = ExportProvider.uriFor(a);
            Uri sessionsUri = ExportProvider.uriFor(a, ExportProvider.SESSIONS_FILE_NAME);
            ArrayList<Uri> streams = new ArrayList<>();
            if (rows > 0) streams.add(readingsUri);
            if (sessionRows > 0) streams.add(sessionsUri);
            Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE);
            send.setType("text/csv");
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, streams);
            send.putExtra(Intent.EXTRA_SUBJECT, "Voltly battery history");
            send.putExtra(Intent.EXTRA_TEXT, "Exported " + rows + " readings and " + sessionRows + " session rows from Voltly.");
            if (!streams.isEmpty()) {
                ClipData clip = ClipData.newUri(a.getContentResolver(), "Voltly battery history", streams.get(0));
                for (int i = 1; i < streams.size(); i++) clip.addItem(new ClipData.Item(streams.get(i)));
                send.setClipData(clip);
            }
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                a.startActivity(Intent.createChooser(send, "Share battery history"));
            } catch (Exception e) {
                Ui.toast(a, "No app available to share the CSV files");
            }
        });
    }

    private void confirmClearHistory() {
        a.showConfirm("Clear all history?", "This permanently deletes every recorded battery reading on this device. Demo data and your settings stay as they are.",
                "Clear history", true, () -> HistoryStore.get(a).clearAsync(() -> {
                    prefs.setLastLog(0L, -1, -1);
                    a.onHistoryCleared();
                    Ui.toast(a, "History cleared");
                }));
    }

    // ---------- Battery settings ----------

    private static int cellsIndex(int override) {
        return override == 1 ? 1 : (override == 2 ? 2 : 0);
    }

    private static int clampCapacity(int value) {
        int clamped = Math.max(1000, Math.min(20000, value));
        return Math.round(clamped / 100f) * 100;
    }

    private TextView stepButton(String label) {
        TextView t = Ui.tv(a, label, 13f, 700, p.text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        t.setBackground(Ui.ripple(Ui.round(p.surface2, 16, a), Ui.alpha(p.accent, 50)));
        t.setClickable(true);
        return t;
    }

    private void updateBatterySection() {
        if (capacityValue == null) return;
        int custom = prefs.designCapacityMah();
        int profile = DeviceProfile.designCapacityMah();
        int effective = custom > 0 ? custom : profile;
        if (effective > 0) {
            capacityValue.setText(Ui.fmtMah(effective));
            capacitySub.setText(custom > 0
                    ? "Custom rated capacity. Tap to adjust or reset to automatic."
                    : "Automatic for this device. Tap to change or override.");
        } else {
            capacityValue.setText("Auto");
            capacitySub.setText("Not in the device table — estimated from the charge counter. Tap to set.");
        }
        if (cellNote != null) {
            int cells = prefs.cellsOverride();
            if (cells == 0) {
                int auto = DeviceProfile.seriesCells();
                cellNote.setText(auto == 2
                        ? "Automatic currently uses 2 cells in series (2S)."
                        : "Automatic currently uses a single cell. Choose 2 cells for a dual-cell series pack.");
            } else {
                cellNote.setText(cells == 2 ? "Using 2 cells in series (2S)." : "Using a single cell.");
            }
        }
    }

    private void showCapacitySheet() {
        int custom = prefs.designCapacityMah();
        int profile = DeviceProfile.designCapacityMah();
        int effective = custom > 0 ? custom : profile;
        if (effective <= 0 && a.snapshot != null) {
            int est = a.snapshot.estimatedFullCapacityMah();
            if (est > 0) effective = est;
        }
        if (effective <= 0) effective = 5000;
        final int[] chosen = {clampCapacity(effective)};

        LinearLayout sheet = Ui.col(a);
        sheet.setBackground(Ui.round(p.surface, 28, a));
        sheet.setPadding(Ui.dp(a, 22), Ui.dp(a, 16), Ui.dp(a, 22), Ui.dp(a, 20));
        a.addSheetHandle(sheet);

        LinearLayout head = Ui.row(a);
        head.addView(Ui.tv(a, "Design capacity", 20f, 800, p.text),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(a.sheetCloseButton(), new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 36)));
        sheet.addView(head);

        TextView desc = Ui.body(a, "Rated battery capacity. On dual-cell series phones this is the marketed single-cell-equivalent figure — 7,000 mAh for 2 × 3,500 mAh cells.", 12.5f, p.muted);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(a, 8);
        sheet.addView(desc, dlp);

        final TextView valTv = Ui.tv(a, "", 34f, 800, p.text);
        valTv.setGravity(Gravity.CENTER);
        valTv.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 18));
        valTv.setBackground(Ui.round(p.surface2, 20, a));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(a, 16);
        sheet.addView(valTv, vlp);

        final Runnable[] render = new Runnable[1];
        final TextView[] presetChips = new TextView[CAPACITY_PRESETS.length];
        LinearLayout presets = Ui.row(a);
        for (int i = 0; i < CAPACITY_PRESETS.length; i++) {
            final int preset = CAPACITY_PRESETS[i];
            TextView chip = Ui.tv(a, String.format(Locale.US, "%,d", preset), 12f, 700, p.muted);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> { chosen[0] = preset; render[0].run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(a, 6);
            presets.addView(chip, lp);
            presetChips[i] = chip;
        }
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(a, 10);
        sheet.addView(presets, plp);

        LinearLayout stepRow = Ui.row(a);
        TextView minus = stepButton("− 100 mAh");
        minus.setOnClickListener(v -> { chosen[0] = clampCapacity(chosen[0] - 100); render[0].run(); });
        TextView plus = stepButton("+ 100 mAh");
        plus.setOnClickListener(v -> { chosen[0] = clampCapacity(chosen[0] + 100); render[0].run(); });
        stepRow.addView(minus, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plusLp.leftMargin = Ui.dp(a, 10);
        stepRow.addView(plus, plusLp);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(a, 8);
        sheet.addView(stepRow, stlp);

        render[0] = () -> {
            valTv.setText(String.format(Locale.US, "%,d mAh", chosen[0]));
            for (int i = 0; i < CAPACITY_PRESETS.length; i++) {
                boolean on = CAPACITY_PRESETS[i] == chosen[0];
                presetChips[i].setTextColor(on ? p.onAccent : p.muted);
                presetChips[i].setBackground(on ? Ui.round(p.accent, 14, a) : Ui.round(p.surface2, 14, a));
            }
        };

        LinearLayout actions = Ui.row(a);
        TextView autoBtn = Ui.tv(a, "Use automatic", 12.5f, 700, p.text);
        autoBtn.setGravity(Gravity.CENTER);
        autoBtn.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14));
        autoBtn.setBackground(Ui.ripple(Ui.round(p.surface2, 18, a), Ui.alpha(p.accent, 50)));
        autoBtn.setClickable(true);
        actions.addView(autoBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView save = Ui.tv(a, "Save", 12.5f, 700, p.onAccent);
        save.setGravity(Gravity.CENTER);
        save.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14));
        save.setBackground(Ui.ripple(Ui.round(p.accent, 18, a), Ui.alpha(p.onAccent, 60)));
        save.setClickable(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = Ui.dp(a, 10);
        actions.addView(save, slp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(a, 18);
        sheet.addView(actions, alp);

        final Dialog[] holder = new Dialog[1];
        holder[0] = a.presentSheet(sheet, false);
        autoBtn.setOnClickListener(v -> {
            prefs.setDesignCapacityMah(0);
            holder[0].dismiss();
            a.reloadSnapshot();
        });
        save.setOnClickListener(v -> {
            prefs.setDesignCapacityMah(chosen[0]);
            holder[0].dismiss();
            a.reloadSnapshot();
        });
        render[0].run();
    }

    @Override public void refresh(BatterySnapshot s) {
        if (swMonitor != null && swMonitor.isChecked() != prefs.monitor()) swMonitor.setChecked(prefs.monitor(), false);
        if (swRecord != null && swRecord.isChecked() != prefs.recordHistory()) swRecord.setChecked(prefs.recordHistory(), false);
        if (swDemo != null && swDemo.isChecked() != prefs.demoHistory()) swDemo.setChecked(prefs.demoHistory(), false);
        if (unitChips != null) styleSegment(unitChips, prefs.fahrenheit() ? 1 : 0);
        if (cellChips != null) styleSegment(cellChips, cellsIndex(prefs.cellsOverride()));
        updateBatterySection();
        if (embeddedAlerts != null) embeddedAlerts.refresh(s);
    }

    @Override public void onShow() {
        if (embeddedAlerts != null) embeddedAlerts.onShow();
    }
}