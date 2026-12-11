package com.simplephone.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/** All saved settings. Only changeable from the PIN-protected family screen. */
final class Prefs {
    static final int SLOTS = 6;

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("simplephone", Context.MODE_PRIVATE);
    }

    static String name(Context c, int i) { return sp(c).getString("name" + i, ""); }
    static String number(Context c, int i) { return sp(c).getString("number" + i, ""); }

    static void setContact(Context c, int i, String name, String number) {
        sp(c).edit().putString("name" + i, name.trim()).putString("number" + i, number.trim()).apply();
    }

    static String pin(Context c) { return sp(c).getString("pin", "1234"); }
    static void setPin(Context c, String pin) { sp(c).edit().putString("pin", pin).apply(); }

    static boolean use24h(Context c) { return sp(c).getBoolean("use24h", false); }
    static boolean loudspeaker(Context c) { return sp(c).getBoolean("loudspeaker", false); }
    static boolean lockVolume(Context c) { return sp(c).getBoolean("lockVolume", true); }
    static boolean kiosk(Context c) { return sp(c).getBoolean("kiosk", true); }
    /** Seconds of no use before the screen turns off and the phone locks. */
    static int screenTimeout(Context c) { return sp(c).getInt("screenTimeout", 30); }
    static void setScreenTimeout(Context c, int sec) { sp(c).edit().putInt("screenTimeout", sec).apply(); }
    static boolean blockApps(Context c) { return sp(c).getBoolean("blockApps", true); }
    static void setBlockApps(Context c, boolean on) { sp(c).edit().putBoolean("blockApps", on).apply(); }
    static boolean setupDone(Context c) { return sp(c).getBoolean("setupDone", false); }

    static void setOptions(Context c, boolean use24h, boolean loudspeaker, boolean lockVolume, boolean kiosk) {
        sp(c).edit()
                .putBoolean("use24h", use24h)
                .putBoolean("loudspeaker", loudspeaker)
                .putBoolean("lockVolume", lockVolume)
                .putBoolean("kiosk", kiosk)
                .putBoolean("setupDone", true)
                .apply();
    }

    // ---- colours ----
    static int clockColor(Context c) { return sp(c).getInt("clockColor", Ui.YELLOW); }
    static void setClockColor(Context c, int color) { sp(c).edit().putInt("clockColor", color).apply(); }

    static int slotColor(Context c, int i) {
        return sp(c).getInt("slotColor" + i, Ui.SLOT_COLORS[i % Ui.SLOT_COLORS.length]);
    }
    static void setSlotColor(Context c, int i, int color) { sp(c).edit().putInt("slotColor" + i, color).apply(); }

    // ---- volumes (percent of maximum); the call earpiece volume always stays at maximum ----
    static int ringVolume(Context c) { return sp(c).getInt("ringVolume", 100); }
    static int alarmVolume(Context c) { return sp(c).getInt("alarmVolume", 100); }
    static void setVolumes(Context c, int ring, int alarm) {
        sp(c).edit().putInt("ringVolume", ring).putInt("alarmVolume", alarm).apply();
    }

    // ---- alarms ----
    static final int ALARMS = 5;
    static boolean alarmOn(Context c, int i) { return sp(c).getBoolean("alarmOn" + i, false); }
    static int alarmHour(Context c, int i) { return sp(c).getInt("alarmHour" + i, 7); }
    static int alarmMinute(Context c, int i) { return sp(c).getInt("alarmMinute" + i, 0); }
    /** Bit 0 = Sunday … bit 6 = Saturday. 0 means "once". */
    static int alarmDays(Context c, int i) { return sp(c).getInt("alarmDays" + i, 0); }
    static String alarmLabel(Context c, int i) { return sp(c).getString("alarmLabel" + i, ""); }

    static void setAlarm(Context c, int i, boolean on, int hour, int minute, int days, String label) {
        sp(c).edit().putBoolean("alarmOn" + i, on).putInt("alarmHour" + i, hour)
                .putInt("alarmMinute" + i, minute).putInt("alarmDays" + i, days)
                .putString("alarmLabel" + i, label.trim()).apply();
    }

    static void setAlarmOn(Context c, int i, boolean on) { sp(c).edit().putBoolean("alarmOn" + i, on).apply(); }

    // ---- last missed call, shown as a big banner on the home screen ----
    static String missedName(Context c) { return sp(c).getString("missedName", ""); }
    static String missedNumber(Context c) { return sp(c).getString("missedNumber", ""); }
    static long missedTime(Context c) { return sp(c).getLong("missedTime", 0); }

    static void setMissed(Context c, String name, String number, long time) {
        sp(c).edit().putString("missedName", name).putString("missedNumber", number)
                .putLong("missedTime", time).apply();
    }

    static void clearMissed(Context c) {
        sp(c).edit().remove("missedName").remove("missedNumber").remove("missedTime").apply();
    }
}
