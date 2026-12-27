package com.antigem.voltly;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** Single-activity shell: edge-to-edge layout, six tabs, live battery receiver and sheets. */
public class MainActivity extends Activity {
    private static final int REQ_NOTIF = 4101;
    private static final String[] TAB_LABELS = {"Home", "Trends", "Apps", "History", "Health", "Settings"};
    private static final int[] TAB_ICONS = {R.drawable.ic_home, R.drawable.ic_trends, R.drawable.ic_apps,
            R.drawable.ic_cycle, R.drawable.ic_heart, R.drawable.ic_settings};

    public Prefs prefs;
    public Palette pal;
    public BatterySnapshot snapshot;

    private FrameLayout content;
    private LinearLayout bottomBar;
    private final Screen[] screens = new Screen[6];
    private final LinearLayout[] navItems = new LinearLayout[6];
    private final ImageView[] navIcons = new ImageView[6];
    private final TextView[] navLabels = new TextView[6];
    private int currentTab = 0;
    private int bottomInset = 0;
    private Runnable pendingPermissionAction;
    private boolean pausedForSettings = false;
    private Dialog activeSheet;
    private boolean receiverRegistered = false;
    private boolean routedToCrash = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastWidgetAt = 0L;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshAll();
            handler.postDelayed(this, 20_000L);
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) return;
            BatteryManager bm = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
            onBatteryUpdated(BatteryReader.fromIntent(MainActivity.this, intent, bm, System.currentTimeMillis()));
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // If the previous run ended with an uncaught error, hand over to the standalone report
        // viewer, which uses a plain framework theme and needs none of the app's custom UI setup.
        if (CrashGuard.pending(this) != null) {
            routedToCrash = true;
            startActivity(new Intent(this, CrashActivity.class));
            finish();
            return;
        }
        startApp(savedInstanceState);
    }

    private void startApp(Bundle savedInstanceState) {
        prefs = new Prefs(this);
        pal = Palette.of(this, prefs);
        Notifier.ensureChannels(this);
        snapshot = BatteryReader.read(this);
        if (savedInstanceState != null) currentTab = clampTab(savedInstanceState.getInt("tab", 0));
        buildUi();
        // System-bar styling must run after setContentView(): before the decor view exists,
        // Window.getInsetsController() has nothing to return and throws on recent Android versions.
        applySystemBars();
        if (prefs.monitor()) MonitorService.start(this);
        selectTab(currentTab, false);
    }

    private static int clampTab(int t) { return Math.max(0, Math.min(5, t)); }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
    }

    @Override protected void onStart() {
        super.onStart();
        if (routedToCrash) return;
        if (!receiverRegistered) {
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(batteryReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(batteryReceiver, f);
            receiverRegistered = true;
        }
        if (prefs.monitor()) MonitorService.start(this);
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 20_000L);
    }

    @Override protected void onResume() {
        super.onResume();
        if (routedToCrash) return;
        // If the user went to system notification settings for us, finish what they started once
        // they come back with notifications allowed.
        if (pausedForSettings) {
            pausedForSettings = false;
            if (pendingPermissionAction != null) {
                if (Notifier.hasPermission(this)) runPendingPermissionAction();
                else pendingPermissionAction = null;
            }
        }
        // Permissions or notification settings may have changed while we were in the background.
        refreshAll();
    }

    @Override protected void onDestroy() {
        if (activeSheet != null) {
            try { activeSheet.dismiss(); } catch (Exception ignored) { }
            activeSheet = null;
        }
        super.onDestroy();
    }

    @Override protected void onStop() {
        super.onStop();
        if (routedToCrash) return;
        handler.removeCallbacks(ticker);
        if (receiverRegistered) {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (currentTab != 0) {
            selectTab(0, true);
        } else {
            super.onBackPressed();
        }
    }

    // ---------------- Window & layout ----------------

    @SuppressWarnings("deprecation")
    private void applySystemBars() {
        Window w = getWindow();
        // getDecorView() creates the decor window if needed; getInsetsController() itself reads it
        // through PhoneWindow and crashes if no decor exists yet.
        View decor = w.getDecorView();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }
            WindowInsetsController c = decor != null ? decor.getWindowInsetsController() : null;
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(pal.dark ? 0 : mask, mask);
            }
        } else {
            // Light nav-bar icons only exist from API 27; keep a dark bar on API 26 in light theme.
            if (Build.VERSION.SDK_INT == 26 && !pal.dark) w.setNavigationBarColor(0xFF0D1723);
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!pal.dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 27) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            if (decor != null) decor.setSystemUiVisibility(flags);
        }
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(pal.bg);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content = new FrameLayout(this);
        content.setBackgroundColor(pal.bg);
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackgroundColor(pal.bg);

        LinearLayout navPill = new LinearLayout(this);
        navPill.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable pillBg = Ui.gradient(pal.dark ? pal.surface2 : pal.surface, pal.surface, 28, this, GradientDrawable.Orientation.TL_BR);
        pillBg.setStroke(Ui.dp(this, 1), pal.stroke);
        navPill.setBackground(pillBg);
        navPill.setElevation(Ui.dp(this, 10));
        navPill.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));

        for (int i = 0; i < 6; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            item.setClickable(true);
            // Rounded foreground ripple so taps feel native without disturbing the selected pill.
            GradientDrawable mask = Ui.round(Color.WHITE, 20, this);
            item.setForeground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.alpha(pal.accent, 55)), null, mask));

            ImageView icon = Ui.icon(this, TAB_ICONS[i], 23, pal.muted);
            item.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 23), Ui.dp(this, 23)));
            TextView label = Ui.tv(this, TAB_LABELS[i], 10f, 600, pal.muted);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(this, 4);
            item.addView(label, llp);
            item.setOnClickListener(v -> selectTab(idx, true));
            navPill.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            navItems[i] = item; navIcons[i] = icon; navLabels[i] = label;
        }
        LinearLayout.LayoutParams nplp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nplp.leftMargin = Ui.dp(this, 14);
        nplp.rightMargin = Ui.dp(this, 14);
        nplp.topMargin = Ui.dp(this, 6);
        nplp.bottomMargin = Ui.dp(this, 8);
        bottomBar.addView(navPill, nplp);
        column.addView(bottomBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top; bottom = bars.bottom; left = bars.left; right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            bottomInset = bottom;
            v.setPadding(left, 0, right, 0);
            content.setPadding(0, top, 0, 0);
            bottomBar.setPadding(0, 0, 0, bottom);
            return insets;
        });

        setContentView(root);
        root.requestApplyInsets();
    }

    private void styleNav() {
        for (int i = 0; i < 6; i++) {
            boolean selected = i == currentTab;
            navIcons[i].setColorFilter(selected ? pal.accentText : pal.muted);
            navLabels[i].setTextColor(selected ? pal.accentText : pal.muted);
            navItems[i].setBackground(selected ? Ui.round(pal.accentSoft, 20, this) : Ui.round(Color.TRANSPARENT, 20, this));
        }
    }

    private Screen createScreen(int index) {
        switch (index) {
            case 0: return new HomeScreen(this);
            case 1: return new TrendsScreen(this);
            case 2: return new AppsScreen(this);
            case 3: return new HistoryScreen(this);
            case 4: return new HealthScreen(this);
            default: return new SettingsScreen(this);
        }
    }

    public void selectTab(int index, boolean animate) {
        index = clampTab(index);
        if (index == currentTab && content.getChildCount() > 0 && screens[index] != null) {
            if (animate) styleNav();
            return;
        }
        currentTab = index;
        if (screens[index] == null) screens[index] = createScreen(index);
        Screen s = screens[index];
        content.removeAllViews();
        View v = s.root();
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationY(0f);
        content.addView(v);
        if (animate) {
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(this, 10));
            v.animate().alpha(1f).translationY(0f).setDuration(200L).start();
        }
        styleNav();
        s.onShow();
        if (snapshot != null) s.refresh(snapshot);
    }

    // ---------------- Live data & callbacks ----------------

    private void onBatteryUpdated(BatterySnapshot s) {
        snapshot = s;
        refreshAll();
        HistoryStore.get(this).maybeLog(this, s, false);
        long now = System.currentTimeMillis();
        if (now - lastWidgetAt > 30_000L) {
            lastWidgetAt = now;
            VoltlyWidgetProvider.updateAll(this, s);
        }
    }

    public void refreshAll() {
        if (snapshot == null) return;
        for (Screen s : screens) if (s != null) s.refresh(snapshot);
        checkAlertsNow();
    }

    /** Re-reads the battery after a battery-related setting (capacity or cell count) changed. */
    public void reloadSnapshot() {
        snapshot = BatteryReader.read(this);
        refreshAll();
        if (prefs.monitor()) MonitorService.refresh(this);
        VoltlyWidgetProvider.updateAll(this, snapshot);
    }

    /** Re-evaluates alert rules against the latest reading without waiting for the next broadcast. */
    public void checkAlertsNow() {
        if (snapshot != null) AlertEngine.evaluate(this, prefs, snapshot);
    }

    public void onDemoHistoryChanged() {
        if (screens[1] instanceof TrendsScreen) ((TrendsScreen) screens[1]).invalidateData();
        if (screens[4] instanceof HealthScreen) ((HealthScreen) screens[4]).invalidateData();
        if (screens[3] instanceof HistoryScreen) ((HistoryScreen) screens[3]).reload();
        refreshAll();
    }

    public void onHistoryCleared() {
        if (screens[1] instanceof TrendsScreen) ((TrendsScreen) screens[1]).invalidateData();
        if (screens[4] instanceof HealthScreen) ((HealthScreen) screens[4]).invalidateData();
        if (screens[3] instanceof HistoryScreen) ((HistoryScreen) screens[3]).reload();
        refreshAll();
    }

    // ---------------- Monitor & permissions ----------------

    public void requestNotificationPermission(Runnable after) {
        if (Build.VERSION.SDK_INT < 33 || Notifier.hasPermission(this)) {
            if (after != null) after.run();
            return;
        }
        // After a denial the system may no longer show its own dialog. Send the user to the app's
        // notification settings instead, then complete the pending action on return if allowed.
        if (prefs.notifAsked() && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
            pendingPermissionAction = after;
            pausedForSettings = true;
            Ui.toast(this, "Enable notifications for Voltly in settings to continue");
            if (!Ui.openAppNotificationSettings(this)) {
                pausedForSettings = false;
                pendingPermissionAction = null;
            }
            return;
        }
        pendingPermissionAction = after;
        prefs.setNotifAsked(true);
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
    }

    private void runPendingPermissionAction() {
        Runnable action = pendingPermissionAction;
        pendingPermissionAction = null;
        if (action != null) action.run();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_NOTIF) return;
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            runPendingPermissionAction();
        } else {
            pendingPermissionAction = null;
            Ui.toast(this, "Notification permission is needed for alerts and background monitoring");
        }
        refreshAll();
    }

    public void requestMonitorEnable() {
        if (prefs.monitor()) { refreshAll(); return; }
        requestNotificationPermission(() -> {
            prefs.setMonitor(true);
            MonitorService.start(this);
            VoltlyWidgetProvider.updateAll(this, snapshot);
            Ui.toast(this, "Background monitor is on");
            refreshAll();
        });
    }

    public void requestMonitorDisable() {
        prefs.setMonitor(false);
        MonitorService.stop(this);
        Ui.toast(this, "Background monitor is off");
        refreshAll();
    }

    public void sendTestAlert() {
        if (!prefs.monitor()) {
            Ui.toast(this, "Turn on Background monitor first");
            return;
        }
        requestNotificationPermission(() -> {
            if (Notifier.canNotify(this)) {
                MonitorService.test(this);
            } else {
                Ui.toast(this, "Notifications are turned off for Voltly");
                Ui.openAppNotificationSettings(this);
            }
        });
    }

    // ---------------- Sheets & dialogs ----------------

    /** Presents a rounded sheet floating above the navigation bar. Attach a view with tag "sheet_close" to auto-dismiss. */
    public Dialog presentSheet(View sheet, boolean tall) {
        // Dismiss any previous sheet first so sheets never stack and the last one's listener can clear itself.
        if (activeSheet != null) {
            try { activeSheet.dismiss(); } catch (Exception ignored) { }
            activeSheet = null;
        }
        Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        sheet.setClickable(true);
        sheet.setElevation(Ui.dp(this, 18));
        int bottomMargin = Math.max(Ui.dp(this, 8), bottomInset + Ui.dp(this, 6));
        // Tall sheets fill the available dialog height minus margins, so they never overflow
        // small screens or 3-button navigation bars; the inner ScrollView handles the scrolling.
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                tall ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        lp.leftMargin = Ui.dp(this, 8);
        lp.rightMargin = Ui.dp(this, 8);
        lp.bottomMargin = bottomMargin;
        if (tall) lp.topMargin = Ui.dp(this, 52);
        root.addView(sheet, lp);
        root.setOnClickListener(v -> d.dismiss());
        d.setContentView(root);
        Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams attrs = win.getAttributes();
            attrs.dimAmount = 0.62f;
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setAttributes(attrs);
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            win.setWindowAnimations(R.style.SheetAnimation);
        }
        d.setOnDismissListener(dialog -> { if (activeSheet == dialog) activeSheet = null; });
        activeSheet = d;
        d.show();
        if (win != null) win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        View close = sheet.findViewWithTag("sheet_close");
        if (close != null) close.setOnClickListener(v -> d.dismiss());
        return d;
    }

    void addSheetHandle(LinearLayout sheet) {
        View handle = new View(this);
        handle.setBackground(Ui.round(pal.stroke, 3, this));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Ui.dp(this, 16);
        sheet.addView(handle, hlp);
    }

    FrameLayout sheetCloseButton() {
        FrameLayout close = new FrameLayout(this);
        close.setTag("sheet_close");
        close.setBackground(Ui.ripple(Ui.round(pal.surface2, 100, this), Ui.alpha(pal.accent, 50)));
        close.setClickable(true);
        ImageView x = Ui.icon(this, R.drawable.ic_close, 16, pal.muted);
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        xlp.gravity = Gravity.CENTER;
        close.addView(x, xlp);
        return close;
    }

    public void showInfoSheet(String title, String message) {
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Ui.round(pal.surface, 28, this));
        sheet.setPadding(Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 20));
        addSheetHandle(sheet);

        LinearLayout head = Ui.row(this);
        TextView t = Ui.tv(this, title, 20f, 800, pal.text);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(sheetCloseButton(), new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        sheet.addView(head);

        TextView body = Ui.body(this, message, 13.5f, pal.muted);
        body.setLineSpacing(Ui.dp(this, 4f), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 14);
        sheet.addView(body, blp);

        TextView ok = Ui.tv(this, "Got it", 13.5f, 700, pal.onAccent);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        ok.setBackground(Ui.ripple(Ui.round(pal.accent, 18, this), Ui.alpha(pal.onAccent, 60)));
        ok.setClickable(true);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = Ui.dp(this, 20);
        sheet.addView(ok, olp);

        Dialog d = presentSheet(sheet, false);
        ok.setOnClickListener(v -> d.dismiss());
    }

    public void showConfirm(String title, String message, String confirmLabel, boolean danger, Runnable onConfirm) {
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Ui.round(pal.surface, 28, this));
        sheet.setPadding(Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 20));
        addSheetHandle(sheet);

        sheet.addView(Ui.tv(this, title, 20f, 800, pal.text));
        TextView body = Ui.body(this, message, 13.5f, pal.muted);
        body.setLineSpacing(Ui.dp(this, 3.5f), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 10);
        sheet.addView(body, blp);

        LinearLayout buttons = Ui.row(this);
        TextView cancel = Ui.tv(this, "Cancel", 13.5f, 700, pal.text);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        cancel.setBackground(Ui.ripple(Ui.round(pal.surface2, 18, this), Ui.alpha(pal.accent, 50)));
        cancel.setClickable(true);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView confirm = Ui.tv(this, confirmLabel, 13.5f, 700, danger ? pal.onAccent : pal.onAccent);
        confirm.setGravity(Gravity.CENTER);
        confirm.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        confirm.setBackground(Ui.ripple(Ui.round(danger ? pal.danger : pal.accent, 18, this), Ui.alpha(pal.onAccent, 60)));
        confirm.setClickable(true);
        LinearLayout.LayoutParams cflp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cflp.leftMargin = Ui.dp(this, 10);
        buttons.addView(confirm, cflp);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = Ui.dp(this, 20);
        sheet.addView(buttons, btnLp);

        Dialog d = presentSheet(sheet, false);
        cancel.setOnClickListener(v -> d.dismiss());
        confirm.setOnClickListener(v -> { d.dismiss(); if (onConfirm != null) onConfirm.run(); });
    }

    public void showSpecsSheet() {
        if (snapshot == null) return;
        BatterySnapshot s = snapshot;
        boolean f = prefs.fahrenheit();

        ScrollView sv = new ScrollView(this);
        sv.setBackground(Ui.round(pal.surface, 28, this));
        sv.setClipToOutline(true);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 22));
        sv.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addSheetHandle(sheet);
        LinearLayout head = Ui.row(this);
        LinearLayout headCol = Ui.col(this);
        headCol.addView(Ui.tv(this, "Battery specs", 21f, 800, pal.text));
        TextView hs = Ui.tv(this, "Live readings from Android's battery sensors", 12f, 500, pal.muted);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hslp.topMargin = Ui.dp(this, 3);
        headCol.addView(hs, hslp);
        head.addView(headCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(sheetCloseButton(), new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        sheet.addView(head);

        LinearLayout list = Ui.col(this);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        listLp.topMargin = Ui.dp(this, 16);
        sheet.addView(list, listLp);

        boolean dual = s.cellCount > 1;
        String capacity = s.estimatedFullCapacityMah() > 0 ? Ui.fmtMah(s.estimatedFullCapacityMah()) : "Not reported";
        String counter = s.hasChargeCounter() ? String.format(Locale.US, "%,d mAh", Math.round(s.chargeCounterUah / 1000f)) : "Not reported";
        String energy = s.hasEnergyCounter() ? String.format(Locale.US, "%.2f Wh", s.energyCounterNwh / 1_000_000_000f) : "Not reported";
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[]{"Battery level", s.percent() + "%"});
        rows.add(new String[]{"Status", s.statusLabel()});
        rows.add(new String[]{"Power source", s.plugLabel()});
        rows.add(new String[]{"Charging speed", s.chargingSpeedLabel()});
        rows.add(new String[]{"Stated health", s.healthLabel()});
        rows.add(new String[]{"Technology", s.technology});
        rows.add(new String[]{"Cell configuration", s.cellLabel()});
        rows.add(new String[]{dual ? "Pack voltage" : "Voltage", Ui.fmtVoltage(s.voltageMv)});
        if (dual) rows.add(new String[]{"Cell voltage", Ui.fmtVoltage(s.cellVoltageMv())});
        rows.add(new String[]{"Temperature", Ui.fmtTemp(s.tempC, f)});
        rows.add(new String[]{"Current now", Ui.fmtCurrent(s.currentMa())});
        rows.add(new String[]{"Current average", Ui.fmtCurrent(s.avgCurrentMa())});
        rows.add(new String[]{"Power", Ui.fmtPower(s.powerW())});
        rows.add(new String[]{"Charge counter", counter});
        rows.add(new String[]{s.hasDesignCapacity() ? "Design capacity" : "Est. full capacity", capacity});
        rows.add(new String[]{"Energy counter", energy});
        rows.add(new String[]{"Charge cycles", s.cycleCount >= 0 ? String.valueOf(s.cycleCount) : "Not reported"});
        rows.add(new String[]{"Battery present", s.present ? "Yes" : "No"});
        rows.add(new String[]{"Last reading", Ui.fmtTime(s.timestamp)});
        for (int i = 0; i < rows.size(); i++) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
            TextView label = Ui.tv(this, rows.get(i)[0], 12.5f, 500, pal.muted);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView value = Ui.tv(this, rows.get(i)[1], 13f, 700, pal.text);
            value.setGravity(Gravity.END);
            row.addView(value);
            list.addView(row);
            if (i < rows.size() - 1) {
                View div = new View(this);
                div.setBackgroundColor(pal.strokeSoft);
                list.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
            }
        }
        TextView note = Ui.body(this, "Values come from Android's battery broadcast and BatteryManager. When the standard voltage extra is invalid, Voltly uses the vendor cell-voltage sensor; on dual-cell series packs, voltage, current and power describe the whole pack. Some sensors are device-dependent and may show “—”. Capacity is the rated value for known devices or your setting; otherwise it is estimated from the coulomb counter.", 11.5f, pal.faint);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 16);
        sheet.addView(note, nlp);

        presentSheet(sv, true);
    }
}