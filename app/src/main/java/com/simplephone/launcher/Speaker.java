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

    /** Voices known to be male in Google's and Samsung's speech engines. */
    private static final String[] MALE_HINTS = {
            "#male", "_male", "-male", "iom", "iol", "tpd", "gbd", "rjs", "smtm", "jmn", "ahd"
    };

    /**
     * Picks a man's voice in the phone's language if one is installed. Android does not say
     * which voices are male, so known names are used; otherwise the voice is made deeper.
     */
    static void useMaleVoice(TextToSpeech t) {
        try {
            java.util.Locale want = t.getDefaultVoice() != null
                    ? t.getDefaultVoice().getLocale() : java.util.Locale.getDefault();
            android.speech.tts.Voice best = null;
            for (android.speech.tts.Voice v : t.getVoices()) {
                String n = v.getName().toLowerCase(java.util.Locale.ROOT);
                if (n.contains("female")) continue;
                if (!v.getLocale().getLanguage().equals(want.getLanguage())) continue;
                if (v.getFeatures() != null && v.getFeatures().contains("notInstalled")) continue;
                for (String h : MALE_HINTS) {
                    if (n.contains(h)) {
                        // Prefer a voice stored on the phone (works without internet).
                        if (best == null || (best.isNetworkConnectionRequired() && !v.isNetworkConnectionRequired())) {
                            best = v;
                        }
                        break;
                    }
                }
            }
            if (best != null) {
                t.setVoice(best);
                t.setPitch(0.95f);
            } else {
                t.setPitch(0.7f); // no male voice found: make the default voice deeper
            }
            t.setSpeechRate(0.9f); // a little slower, easier to follow
        } catch (Exception ignored) {
        }
    }

    static synchronized void say(Context c, String text) {
        if (tts == null) {
            pending = text;
            tts = new TextToSpeech(c.getApplicationContext(), status -> {
                synchronized (Speaker.class) {
                    ready = status == TextToSpeech.SUCCESS;
                    if (ready) useMaleVoice(tts);
                    if (ready && pending != null) tts.speak(pending, TextToSpeech.QUEUE_FLUSH, null, "time");
                    pending = null;
                }
            });
        } else if (ready) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "time");
        } else {
            pending = text;
        }
    }
}
