package com.antigem.voltly;

/**
 * Device battery metadata. Unknown models deliberately fall back to Android's live charge-counter
 * estimate instead of guessing a rated capacity or series-cell configuration.
 */
public final class DeviceProfile {
    private DeviceProfile() {}

    public static int designCapacityMah() {
        return 0;
    }

    public static int seriesCells() {
        return 1;
    }
}
