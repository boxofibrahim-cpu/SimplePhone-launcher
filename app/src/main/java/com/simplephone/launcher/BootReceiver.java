package com.simplephone.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android forgets alarms when the phone restarts or the clock changes: set them again. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Alarms.scheduleAll(context);
        Speaker.start(context);
        VolumeGuard.maxOut(context);
    }
}
