package com.antigem.voltly;

import android.content.Context;
import android.os.Build;

/** Hardware defaults for known battery topologies; user overrides take precedence. */
public final class DeviceProfile {
    private DeviceProfile() {}

    public static boolean isOplusFamily() {
        String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(java.util.Locale.ROOT);
        return m.contains("oppo") || m.contains("oneplus") || m.contains("realme");
    }

    private static boolean isRealmeGt7T() {
        String model = (Build.MODEL == null ? "" : Build.MODEL).toUpperCase(java.util.Locale.ROOT);
        String device = (Build.DEVICE == null ? "" : Build.DEVICE).toUpperCase(java.util.Locale.ROOT);
        return model.contains("RMX5085") || device.contains("RMX5085");
    }

    public static int seriesCells() { return isRealmeGt7T() ? 2 : 1; }
    public static int designCapacityMah() { return isRealmeGt7T() ? 7000 : 0; }

    public static int seriesCells(Context context) {
        if (context == null) return seriesCells();
        int override = new Prefs(context).cellsOverride();
        return override == 1 || override == 2 ? override : seriesCells();
    }

    public static int designCapacityMah(Context context) {
        if (context == null) return designCapacityMah();
        int override = new Prefs(context).designCapacityMah();
        return override > 0 ? override : designCapacityMah();
    }
}