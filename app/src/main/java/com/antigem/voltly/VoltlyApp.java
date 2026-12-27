package com.antigem.voltly;

import android.app.Application;
import android.content.Context;

/** Application entry point. Installs local crash capture before any Activity is created. */
public final class VoltlyApp extends Application {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        CrashGuard.install(base);
    }
}
