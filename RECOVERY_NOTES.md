# Voltly source recovery

This folder reconstructs the Voltly 1.0.4 Java source tree from complete source-file outputs preserved in the supplied OpenCode conversation export. The original 1.0.4 APK is included under `reference/` and its packaged resources are extracted there for inspection.

## Important limitations

- This is a recovery snapshot, not a verified clean Android Studio project. Resource files extracted from the APK are compiled Android resources, not all original editable resource sources.
- The original signing keystore/private key is not present in the conversation export or supplied files. A newly signed build would not update an already-installed Voltly build; it would require uninstalling the existing app first, which can erase app data.
- The Android SDK build tools and platform `android.jar` used on the original Termux/OpenCode device are not present in this workspace, so a rebuilt APK cannot currently be compiled or signature-verified here.
- The newer feature requests (Home chart time filters; Trends drain averages and weekly/monthly summaries; expandable charge sessions; Apps history reset/sorting/timing/data usage) were made after 1.0.4 and were not implemented in the recovered 1.0.4 sources. They must be applied and tested before calling this a release build.

Recovered package: `com.antigem.voltly`
Recovered base version: `1.0.4` / versionCode `15`
Original APK SHA-256: `3fbabca4314f5026adacf46f6bd49fe119ecbf434781585ced12c97179b63fdc`
