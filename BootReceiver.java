package com.antigem.voltly;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restores the background monitor after a reboot if the user left it enabled. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String a = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        Prefs prefs = new Prefs(context);
        if (prefs.monitor()) MonitorService.start(context);
    }
}