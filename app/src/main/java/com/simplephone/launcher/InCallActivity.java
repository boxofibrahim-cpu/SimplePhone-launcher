package com.simplephone.launcher;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.VideoProfile;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen call screen with huge ANSWER / DECLINE / END CALL / LOUDSPEAKER buttons. */
public class InCallActivity extends Activity implements CallManager.Listener {
    private static final int MODE_NONE = 0, MODE_RINGING = 1, MODE_ACTIVE = 2;

    private TextView status, name, number, speakerBtn;
    private LinearLayout buttons;
    private int mode = -1;
    private boolean finishing = false;
    private PowerManager.WakeLock proximity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        int m = Ui.dp(this, 10);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(m, m * 3, m, m);
        root.setFitsSystemWindows(true);

        status = text(40, Ui.YELLOW);
        name = text(60, Ui.WHITE);
        name.setMaxLines(2);
        number = text(30, 0xFFBDBDBD);
        root.addView(status, Ui.wrap());
        root.addView(name, Ui.wrap());
        root.addView(number, Ui.wrap());

        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = Ui.weight(true, 1f, 0);
        lp.topMargin = m * 2;
        root.addView(buttons, lp);
        setContentView(root);

        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "simplephone:proximity");
        }
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        CallManager.addListener(this);
        VolumeGuard.maxOut(this);
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        CallManager.removeListener(this);
        handler.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        setProximity(false);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onCallStateChanged() { refresh(); }

    private void refresh() {
        Call call = CallManager.current();
        int st = call == null ? Call.STATE_DISCONNECTED : CallManager.state(call);
        if (call == null || st == Call.STATE_DISCONNECTED || st == Call.STATE_DISCONNECTING) {
            showEnded();
            return;
        }
        finishing = false;

        String num = CallManager.numberOf(call);
        String who = Names.lookup(this, num);
        name.setText(who != null ? who : (num.isEmpty() ? "Unknown caller" : num));
        number.setText(who != null ? num : "");

        switch (st) {
            case Call.STATE_RINGING:
                status.setText("INCOMING CALL");
                setMode(MODE_RINGING);
                break;
            case Call.STATE_ACTIVE:
                status.setText("ON CALL  " + duration(call));
                setMode(MODE_ACTIVE);
                break;
            case Call.STATE_HOLDING:
                status.setText("ON HOLD");
                setMode(MODE_ACTIVE);
                break;
            default:
                status.setText("CALLING…");
                setMode(MODE_ACTIVE);
                break;
        }
        boolean speaker = isSpeakerOn();
        if (speakerBtn != null) {
            speakerBtn.setText(speaker ? "LOUDSPEAKER\nis ON" : "LOUDSPEAKER\nis OFF");
        }
        setProximity(st == Call.STATE_ACTIVE && !speaker);
    }

    private String duration(Call call) {
        long start = call.getDetails().getConnectTimeMillis();
        if (start <= 0) return "";
        long s = Math.max(0, (System.currentTimeMillis() - start) / 1000);
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private void setMode(int newMode) {
        if (newMode == mode) return;
        mode = newMode;
        buttons.removeAllViews();
        speakerBtn = null;
        int m = Ui.dp(this, 8);
        if (newMode == MODE_RINGING) {
            TextView answer = Ui.bigButton(this, "ANSWER", Ui.GREEN, Ui.WHITE);
            Ui.onClick(answer, v -> {
                Call c = CallManager.current();
                if (c != null) c.answer(VideoProfile.STATE_AUDIO_ONLY);
            });
            TextView decline = Ui.bigButton(this, "DECLINE", Ui.RED, Ui.WHITE);
            Ui.onClick(decline, v -> {
                Call c = CallManager.current();
                if (c != null) c.reject(false, null);
            });
            buttons.addView(answer, Ui.weight(true, 2f, m));
            buttons.addView(decline, Ui.weight(true, 1f, m));
        } else if (newMode == MODE_ACTIVE) {
            speakerBtn = Ui.bigButton(this, "LOUDSPEAKER", Ui.BLUE, Ui.WHITE);
            speakerBtn.setMaxLines(2);
            Ui.onClick(speakerBtn, v -> toggleSpeaker());
            TextView end = Ui.bigButton(this, "END CALL", Ui.RED, Ui.WHITE);
            Ui.onClick(end, v -> {
                Call c = CallManager.current();
                if (c != null) c.disconnect();
            });
            buttons.addView(speakerBtn, Ui.weight(true, 1f, m));
            buttons.addView(end, Ui.weight(true, 1.5f, m));
        }
    }

    private void showEnded() {
        status.setText("CALL ENDED");
        setMode(MODE_NONE);
        setProximity(false);
        if (!finishing) {
            finishing = true;
            handler.postDelayed(() -> {
                if (CallManager.current() == null) finish();
                else finishing = false;
            }, 1500);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean isSpeakerOn() {
        InCallService s = CallManager.service;
        if (s == null || s.getCallAudioState() == null) return false;
        return s.getCallAudioState().getRoute() == CallAudioState.ROUTE_SPEAKER;
    }

    @SuppressWarnings("deprecation")
    private void toggleSpeaker() {
        InCallService s = CallManager.service;
        if (s == null) return;
        s.setAudioRoute(isSpeakerOn() ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
        VolumeGuard.maxOut(this);
    }

    private void setProximity(boolean on) {
        if (proximity == null) return;
        if (on && !proximity.isHeld()) proximity.acquire(4 * 60 * 60 * 1000L);
        else if (!on && proximity.isHeld()) proximity.release();
    }

    /** Volume buttons do nothing on this screen: volume stays at maximum. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            VolumeGuard.maxOut(this);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    /** Back does nothing during a call, so the call screen can't be lost by accident. */
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (CallManager.current() == null) super.onBackPressed();
    }
}
