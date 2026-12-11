package com.simplephone.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

/**
 * Locks the volumes: the call (earpiece) volume always at maximum, and the ring and alarm
 * volumes at the levels chosen in family settings. Whenever anything changes them,
 * they are put straight back. The screen timeout (auto lock) is kept the same way.
 */
final class VolumeGuard {
    private static ContentObserver observer;
    private static BroadcastReceiver receiver;

    private VolumeGuard() {}

    /** Puts every locked volume back to its chosen level. */
    static void maxOut(Context c) {
        if (!Prefs.lockVolume(c)) return;
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null) return;
        setPercent(am, AudioManager.STREAM_VOICE_CALL, 100);
        int ring = Prefs.ringVolume(c);
        setPercent(am, AudioManager.STREAM_RING, ring);
        setPercent(am, AudioManager.STREAM_ALARM, Prefs.alarmVolume(c));
        lockScreenTimeout(c);
        try {
            int wanted = ring > 0 ? AudioManager.RINGER_MODE_NORMAL : AudioManager.RINGER_MODE_VIBRATE;
            if (am.getRingerMode() != wanted) am.setRingerMode(wanted);
        } catch (SecurityException ignored) {
            // Do Not Disturb is on and we were not given access to change it.
        }
    }

    /** Keeps Android's screen timeout at the chosen value (needs "Modify system settings"). */
    static void lockScreenTimeout(Context c) {
        try {
            if (!Settings.System.canWrite(c)) return;
            int wanted = Prefs.screenTimeout(c) * 1000;
            int now = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1);
            if (now != wanted) {
                Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, wanted);
            }
        } catch (Exception ignored) {
        }
    }

    static int levelFor(AudioManager am, int stream, int percent) {
        int max = am.getStreamMaxVolume(stream);
        if (percent <= 0) return 0;
        return Math.max(1, Math.round(max * percent / 100f));
    }

    private static void setPercent(AudioManager am, int stream, int percent) {
        try {
            int level = levelFor(am, stream, percent);
            if (am.getStreamVolume(stream) != level) am.setStreamVolume(stream, level, 0);
        } catch (Exception ignored) {
        }
    }

    /** Start watching for volume changes. Safe to call many times. */
    static synchronized void start(Context context) {
        final Context app = context.getApplicationContext();
        maxOut(app);
        if (observer != null) return;

        Handler main = new Handler(Looper.getMainLooper());
        observer = new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { maxOut(app); }
        };
        app.getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, observer);

        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { maxOut(app); }
        };
        IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, f);
        }
    }
}
