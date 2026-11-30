package com.deskaibuddy.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Best effort: open Desk AI Buddy when the phone finishes starting up. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(launch);
            } catch (Exception ignored) {
                // Newer Android versions block this; the home screen icon still works.
            }
        }
    }
}
