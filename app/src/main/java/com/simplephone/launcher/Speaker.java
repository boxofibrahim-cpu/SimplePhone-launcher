package com.simplephone.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.speech.tts.TextToSpeech;

import java.util.Calendar;

/** Says the time (and missed calls) out loud when the phone is unlocked. */
final class Speaker {
    private static TextToSpeech tts;
    private static boolean ready;
    private static String pending;
    private static BroadcastReceiver receiver;
    private static long lastSpoken;

    private Speaker() {}

    static synchronized void start(Context context) {
        if (receiver != null) return;
        Context app = context.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { announce(app); }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else app.registerReceiver(receiver, f);
    }

    static void announce(Context c) {
        if (!Prefs.speakTime(c) || ScreenWatcher.busy(c)) return;
        long now = System.currentTimeMillis();
        if (now - lastSpoken < 5000) return; // not twice in a row
        lastSpoken = now;
        StringBuilder text = new StringBuilder("It is ").append(timeWords(c)).append(".");
        int missed = Prefs.missedList(c).size();
        if (missed == 1) text.append(" You have one missed call.");
        else if (missed > 1) text.append(" You have ").append(missed).append(" missed calls.");
        say(c, text.toString());
    }

    static String timeWords(Context c) {
        Calendar cal = Calendar.getInstance();
        int h = cal.get(Calendar.HOUR_OF_DAY), m = cal.get(Calendar.MINUTE);
        String mm = m == 0 ? "o'clock" : (m < 10 ? "oh " + m : String.valueOf(m));
        if (Prefs.use24h(c)) return h + " " + (m == 0 ? "hundred" : mm);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        String part = h < 12 ? "in the morning" : h < 17 ? "in the afternoon" : h < 21 ? "in the evening" : "at night";
        return h12 + " " + mm + " " + part;
    }

    /**
     * Uses the voice chosen in family settings, or the phone's normal voice
     * (normal pitch and speed) when none is chosen.
     */
    static void applyVoice(Context c, TextToSpeech t) {
        try {
            t.setPitch(1.0f);
            t.setSpeechRate(1.0f);
            String want = Prefs.voiceName(c);
            if (want.isEmpty()) {
                if (t.getDefaultVoice() != null) t.setVoice(t.getDefaultVoice());
                return;
            }
            for (android.speech.tts.Voice v : t.getVoices()) {
                if (v.getName().equals(want)) {
                    t.setVoice(v);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Called after the voice is changed in family settings. */
    static synchronized void voiceChanged(Context c) {
        if (tts != null && ready) applyVoice(c, tts);
    }

    static synchronized void say(Context c, String text) {
        if (tts == null) {
            pending = text;
            tts = new TextToSpeech(c.getApplicationContext(), status -> {
                synchronized (Speaker.class) {
                    ready = status == TextToSpeech.SUCCESS;
                    if (ready) applyVoice(c, tts);
                    if (ready && pending != null) tts.speak(pending, TextToSpeech.QUEUE_FLUSH, null, "time");
                    pending = null;
                }
            });
        } else if (ready) {
            applyVoice(c, tts);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "time");
        } else {
            pending = text;
        }
    }
}
