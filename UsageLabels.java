package com.antigem.voltly;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Friendly fallback names for packages Android's usage events mention even when the app
 * itself is not visible to PackageManager (system services, GMS, etc.).
 */
final class UsageLabels {
    private static final Map<String, String> KNOWN = new HashMap<>();
    static {
        KNOWN.put("android", "Android System");
        KNOWN.put("com.android.systemui", "System UI");
        KNOWN.put("com.android.bluetooth", "Bluetooth");
        KNOWN.put("com.android.phone", "Phone Services");
        KNOWN.put("com.android.server.telecom", "Phone");
        KNOWN.put("com.android.providers.telephony", "Phone & SMS Storage");
        KNOWN.put("com.android.mms", "Messages");
        KNOWN.put("com.android.dialer", "Phone");
        KNOWN.put("com.android.contacts", "Contacts");
        KNOWN.put("com.android.settings", "Settings");
        KNOWN.put("com.android.shell", "Shell");
        KNOWN.put("com.android.se", "Secure Element");
        KNOWN.put("com.android.networkstack", "Network Stack");
        KNOWN.put("com.android.networkstack.inprocess", "Network Stack");
        KNOWN.put("com.android.networkstack.tethering", "Tethering");
        KNOWN.put("com.android.cellbroadcastreceiver", "Emergency Alerts");
        KNOWN.put("com.android.providers.media.module", "Media Storage");
        KNOWN.put("com.android.providers.downloads", "Download Manager");
        KNOWN.put("com.android.externalstorage", "External Storage");
        KNOWN.put("com.android.keychain", "Key Chain");
        KNOWN.put("com.android.certinstaller", "Certificate Installer");
        KNOWN.put("com.android.pacprocessor", "PAC Processor");
        KNOWN.put("com.android.localtransport", "Local Transport");
        KNOWN.put("com.android.calllogbackup", "Call Log Backup");
        KNOWN.put("com.android.sharedstoragebackup", "Shared Storage Backup");
        KNOWN.put("com.android.storagemanager", "Storage Manager");
        KNOWN.put("com.android.documentsui", "Files");
        KNOWN.put("com.android.printspooler", "Print Spooler");
        KNOWN.put("com.android.launcher3", "Launcher");
        KNOWN.put("com.android.vending", "Google Play Store");
        KNOWN.put("com.google.android.gms", "Google Play services");
        KNOWN.put("com.google.android.gms.persistent", "Google Play services");
        KNOWN.put("com.google.android.gms.unstable", "Google Play services");
        KNOWN.put("com.google.android.gms.ui", "Google Play services");
        KNOWN.put("com.google.android.gsf", "Google Services Framework");
        KNOWN.put("com.google.android.ext.services", "Android Services Library");
        KNOWN.put("com.google.android.ext.shared", "Android Shared Library");
        KNOWN.put("com.google.android.inputmethod.latin", "Gboard");
        KNOWN.put("com.google.android.webview", "Android System WebView");
        KNOWN.put("com.google.android.googlequicksearchbox", "Google");
        KNOWN.put("com.google.android.packageinstaller", "Package Installer");
        KNOWN.put("com.google.android.permissioncontroller", "Permission Controller");
        KNOWN.put("com.coloros.safecenter", "Phone Manager");
        KNOWN.put("com.coloros.assistantscreen", "Smart Assistant");
        KNOWN.put("com.oplus.smartsidebar", "Smart Sidebar");
        KNOWN.put("com.heytap.mcs", "HeyTap Services");
        KNOWN.put("com.heytap.browser", "Browser");
        KNOWN.put("com.heytap.themestore", "Theme Store");
        KNOWN.put("com.oplus.appmarket", "App Market");
        KNOWN.put("com.oplus.healthservice", "Health");
        KNOWN.put("com.oplus.weather", "Weather");
    }

    private UsageLabels() {}

    static String labelFor(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "Unknown";
        String known = KNOWN.get(pkg);
        if (known != null) return known;
        if (pkg.startsWith("com.google.android.gms")) return "Google Play services";
        String[] parts = pkg.split("\\.");
        for (int i = parts.length - 1; i >= 0; i--) {
            String seg = parts[i];
            if (seg.length() <= 1) continue;
            if ("android".equals(seg) || "com".equals(seg) || "org".equals(seg) || "net".equals(seg)) continue;
            String cleaned = seg.replace('_', ' ').trim();
            if (!cleaned.isEmpty()) {
                return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
            }
        }
        return pkg;
    }

    static String upperInitial(String label) {
        if (label == null || label.trim().isEmpty()) return "?";
        return label.trim().substring(0, 1).toUpperCase(Locale.US);
    }
}