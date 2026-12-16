package com.simplephone.launcher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.speech.tts.TextToSpeech;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * The home screen: a huge high-contrast clock, the date, battery,
 * and big speed-dial buttons. Hold the clock for 3 seconds for the family settings.
 */
public class HomeActivity extends Activity implements CallManager.Listener {
    private TextClock clock, date;
    private TextView batteryText, statusStrip, callBanner;
    private View batteryFill, batteryEmpty, rule;
    private LinearLayout batteryRow, panel;
    private AlertDialog pinDialog;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable askPinRunnable = this::askPin;
    /** After 30 seconds without a touch, the contacts list closes and the CALL button returns. */
    private final Runnable backToStart = this::showCallButton;
    private static final long IDLE_MS = 30_000;
    private static final int REQ_CONTACT = 300;
    private static final int REQ_MISSED = 301;
    private boolean pendingFromMissed = false;

    // ---- pocket-dial protection ----
    private SensorManager sensors;
    private Sensor proximity;
    /** True while the top of the phone is covered (in a pocket, against a leg…). */
    private boolean covered = false;
    private final SensorEventListener proximityListener = new SensorEventListener() {
        @Override public void onSensorChanged(SensorEvent e) {
            float max = proximity.getMaximumRange();
            covered = e.values[0] < Math.min(max, 3f);
            if (covered && countingDown) cancelCountdown();
        }
        @Override public void onAccuracyChanged(Sensor s, int a) { }
    };

    // ---- spoken countdown before a call ----
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean countingDown = false;
    private Runnable countdownTick;
    private static final int COUNTDOWN_SECONDS = 3;
    /** A person picked from the full contact list, waiting to be confirmed. */
    private String pendingName, pendingNumber;

    /** Screen turned off: go back to the starting screen. */
    private final BroadcastReceiver screenOffReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { resetToStart(); }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateBattery(i); }
    };

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int m = Ui.dp(this, 6);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(m, m, m, m);

        // --- Clock: fills its area, yellow on black ---
        clock = new TextClock(this);
        clock.setTextColor(Prefs.clockColor(this));
        clock.setGravity(Gravity.CENTER);
        clock.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        clock.setMaxLines(1);
        clock.setIncludeFontPadding(false);
        clock.setAutoSizeTextTypeUniformWithConfiguration(40, 400, 2, TypedValue.COMPLEX_UNIT_SP);
        root.addView(clock, Ui.weight(true, 3.2f, 0));

        // Date on one line: "Thursday, 10 December"
        date = smallClock(30, Ui.WHITE);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setMaxLines(1);
        date.setAutoSizeTextTypeUniformWithConfiguration(16, 30, 1, TypedValue.COMPLEX_UNIT_SP);
        root.addView(date, Ui.wrap());

        // A short line in the clock colour separates the time from the rest.
        rule = new View(this);
        android.graphics.drawable.GradientDrawable ruleShape = new android.graphics.drawable.GradientDrawable();
        ruleShape.setColor(Prefs.clockColor(this));
        ruleShape.setCornerRadius(Ui.dp(this, 2));
        rule.setBackground(ruleShape);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 4));
        rl.setMargins(Ui.dp(this, 60), Ui.dp(this, 8), Ui.dp(this, 60), Ui.dp(this, 8));
        root.addView(rule, rl);

        // Battery as a bar that fills up, with the percentage next to it.
        batteryRow = new LinearLayout(this);
        batteryRow.setGravity(Gravity.CENTER);
        LinearLayout frame = new LinearLayout(this);
        android.graphics.drawable.GradientDrawable frameShape = new android.graphics.drawable.GradientDrawable();
        frameShape.setStroke(Ui.dp(this, 3), Ui.WHITE);
        frameShape.setCornerRadius(Ui.dp(this, 7));
        frame.setBackground(frameShape);
        int fp = Ui.dp(this, 4);
        frame.setPadding(fp, fp, fp, fp);
        batteryFill = new View(this);
        batteryEmpty = new View(this);
        frame.addView(batteryFill, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50));
        frame.addView(batteryEmpty, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50));
        batteryRow.addView(frame, new LinearLayout.LayoutParams(Ui.dp(this, 120), Ui.dp(this, 32)));
        batteryText = new TextView(this);
        batteryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        batteryText.setTypeface(Typeface.DEFAULT_BOLD);
        batteryText.setTextColor(Ui.WHITE);
        batteryText.setPadding(Ui.dp(this, 12), 0, 0, 0);
        batteryRow.addView(batteryText);
        LinearLayout.LayoutParams brl = Ui.wrap();
        brl.bottomMargin = Ui.dp(this, 6);
        root.addView(batteryRow, brl);

        // Holding the clock or date for 3 seconds opens the PIN box (for family only).
        View.OnTouchListener hold = (v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) handler.postDelayed(askPinRunnable, 3000);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                handler.removeCallbacks(askPinRunnable);
            return true;
        };
        clock.setOnTouchListener(hold);
        date.setOnTouchListener(hold);

        // --- "You are on a call" banner ---
        callBanner = Ui.bigButton(this, "ON A CALL – TAP TO RETURN", Ui.GREEN, Ui.WHITE);
        Ui.onClick(callBanner, v -> startActivity(new Intent(this, InCallActivity.class)));
        LinearLayout.LayoutParams cbl = Ui.wrap();
        cbl.height = Ui.dp(this, 90);
        cbl.setMargins(m, m, m, m);
        root.addView(callBanner, cbl);

        // --- One status strip: missed calls and the next alarm ---
        statusStrip = new TextView(this);
        statusStrip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        statusStrip.setTypeface(Typeface.DEFAULT_BOLD);
        statusStrip.setGravity(Gravity.CENTER);
        statusStrip.setMaxLines(2);
        int sp = Ui.dp(this, 12);
        statusStrip.setPadding(sp, sp, sp, sp);
        Ui.onClick(statusStrip, v -> {
            if (!Prefs.missedList(this).isEmpty()) {
                handler.removeCallbacks(backToStart);
                startActivityForResult(new Intent(this, MissedCallsActivity.class), REQ_MISSED);
            }
        });
        LinearLayout.LayoutParams ssl = Ui.wrap();
        ssl.setMargins(m, m, m, m);
        root.addView(statusStrip, ssl);

        // --- Bottom area: one big CALL button; the contacts only appear after tapping it ---
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        root.addView(panel, Ui.weight(true, 4.5f, 0));

        setContentView(root);
        sensors = getSystemService(SensorManager.class);
        proximity = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) Speaker.applyVoice(this, tts);
        });
        VolumeGuard.start(this);
        ScreenWatcher.start(this);
        Speaker.start(this);
        IntentFilter off = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOffReceiver, off, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(screenOffReceiver, off);
        }

        if (!Prefs.setupDone(this)) {
            startActivity(new Intent(this, AdminActivity.class));
        }
    }

    private TextClock smallClock(int sp, int color) {
        TextClock t = new TextClock(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyClockFormat();
        if (pendingNumber != null) {
            showConfirm(pendingName, pendingNumber, pendingFromMissed);
            pendingFromMissed = false;
            pendingName = null;
            pendingNumber = null;
        } else {
            showCallButton();
        }
        Alarms.scheduleAll(this);
        refreshMissed();
        onCallStateChanged();
        CallManager.addListener(this);
        Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) updateBattery(sticky);
        hideStatusBar();
        VolumeGuard.maxOut(this);
        Kiosk.apply(this);
        covered = false;
        if (proximity != null && Prefs.pocketGuard(this)) {
            sensors.registerListener(proximityListener, proximity, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(askPinRunnable);
        handler.removeCallbacks(backToStart);
        if (countingDown) cancelCountdown();
        if (sensors != null) sensors.unregisterListener(proximityListener);
        CallManager.removeListener(this);
        try {
            unregisterReceiver(batteryReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideStatusBar();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(screenOffReceiver);
        } catch (Exception ignored) {
        }
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    /** Pressing Home while on this screen also goes back to the start. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        resetToStart();
    }

    /** Back closes the contacts list; on the start screen it does nothing. */
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() { showCallButton(); }

    /** Any touch restarts the 30-second timer while the contacts list is open. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // In a pocket: ignore every touch.
        if (covered && Prefs.pocketGuard(this)) return true;
        // During the countdown, a touch anywhere cancels the call.
        if (countingDown) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) cancelCountdown();
            return true;
        }
        if (handler.hasCallbacks(backToStart)) {
            handler.removeCallbacks(backToStart);
            handler.postDelayed(backToStart, IDLE_MS);
        }
        return super.dispatchTouchEvent(ev);
    }

    /** The start state: CALL button showing, no dialogs open. */
    private void resetToStart() {
        if (countingDown) cancelCountdown();
        if (pinDialog != null && pinDialog.isShowing()) pinDialog.dismiss();
        handler.removeCallbacks(askPinRunnable);
        showCallButton();
    }

    @Override
    public void onCallStateChanged() {
        callBanner.setVisibility(CallManager.hasCalls() ? View.VISIBLE : View.GONE);
        refreshMissed();
    }

    private void applyClockFormat() {
        String fmt = Prefs.use24h(this) ? "HH:mm" : "h:mm";
        clock.setFormat12Hour(fmt);
        clock.setFormat24Hour(fmt);
        clock.setTextColor(Prefs.clockColor(this));
        if (rule.getBackground() instanceof android.graphics.drawable.GradientDrawable) {
            ((android.graphics.drawable.GradientDrawable) rule.getBackground()).setColor(Prefs.clockColor(this));
        }
    }

    /** Start state: one huge CALL button under the clock. */
    private void showCallButton() {
        handler.removeCallbacks(backToStart);
        panel.removeAllViews();
        int m = Ui.dp(this, 6);
        if (filledSlots().isEmpty()) {
            TextView t = new TextView(this);
            t.setText("No contacts yet.\nFamily: hold the clock for 3 seconds to set up.");
            t.setTextColor(Ui.WHITE);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            t.setGravity(Gravity.CENTER);
            panel.addView(t, Ui.weight(true, 1f, m));
            return;
        }
        TextView call = Ui.bigButton(this, "CALL", Ui.GREEN, Ui.WHITE);
        Ui.onHold(call, Prefs.holdToCall(this), this::showContacts);
        // The button takes one third of the area, in the middle.
        panel.addView(new View(this), Ui.weight(true, 1f, 0));
        panel.addView(call, Ui.weight(true, 1f, m));
        panel.addView(new View(this), Ui.weight(true, 1f, 0));
    }

    /** Second step: the contacts. Tapping one calls; BACK (or 30 s idle) returns. */
    private void showContacts() {
        panel.removeAllViews();
        List<Integer> filled = filledSlots();
        int m = Ui.dp(this, 6);
        int n = filled.size();
        int cols = n <= 3 ? 1 : 2;
        int rows = (n + cols - 1) / cols;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                int k = r * cols + c;
                if (k < n) {
                    final int slot = filled.get(k);
                    TextView b = Ui.contactButton(this, Prefs.name(this, slot), Prefs.slotColor(this, slot));
                    Ui.onHold(b, Prefs.holdToCall(this), () ->
                            startCall(Prefs.name(this, slot), Prefs.number(this, slot), false));
                    row.addView(b, Ui.weight(false, 1f, m));
                } else {
                    row.addView(new View(this), Ui.weight(false, 1f, m));
                }
            }
            panel.addView(row, Ui.weight(true, 1f, 0));
        }
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        TextView back = Ui.bigButton(this, "BACK", Ui.GREY, Ui.WHITE);
        Ui.onClick(back, v -> showCallButton());
        TextView more = Ui.bigButton(this, "More people", Ui.BLUE, Ui.WHITE);
        more.setMaxLines(1);
        Ui.onClick(more, v -> {
            handler.removeCallbacks(backToStart);
            startActivityForResult(new Intent(this, ContactListActivity.class), REQ_CONTACT);
        });
        bottom.addView(back, Ui.weight(false, 1.4f, m));
        bottom.addView(more, Ui.weight(false, 1f, m));
        panel.addView(bottom, Ui.weight(true, 0.6f, 0));
        handler.postDelayed(backToStart, IDLE_MS);
    }

    /** A person was picked from the full contact list: ask before calling. */
    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == REQ_CONTACT || requestCode == REQ_MISSED)
                && resultCode == RESULT_OK && data != null) {
            pendingFromMissed = requestCode == REQ_MISSED;
            pendingName = data.getStringExtra(ContactListActivity.EXTRA_NAME);
            pendingNumber = data.getStringExtra(ContactListActivity.EXTRA_NUMBER);
        }
    }

    /** Missed-call bar tapped: ask first, with one big button, instead of calling at once. */
    private void showConfirm(String who, String number, boolean clearMissed) {
        panel.removeAllViews();
        int m = Ui.dp(this, 6);
        TextView b = Ui.bigButton(this, "CALL " + who, Ui.GREEN, Ui.WHITE);
        Ui.onHold(b, Prefs.holdToCall(this), () -> startCall(who, number, clearMissed));
        panel.addView(b, Ui.weight(true, 2f, m));
        addBackButton();
        handler.postDelayed(backToStart, IDLE_MS);
    }

    /** Says "Calling Abay", waits 3 seconds (a touch anywhere cancels), then dials. */
    private void startCall(String who, String number, boolean clearMissed) {
        handler.removeCallbacks(backToStart);
        if (!Prefs.callCountdown(this)) {
            dial(number, clearMissed);
            return;
        }
        countingDown = true;
        panel.removeAllViews();
        TextView cancel = Ui.bigButton(this, "", Ui.RED, Ui.WHITE);
        cancel.setMaxLines(3);
        panel.addView(cancel, Ui.weight(true, 1f, Ui.dp(this, 6)));
        if (ttsReady) Speaker.applyVoice(this, tts);
        if (ttsReady) tts.speak("Calling " + who, TextToSpeech.QUEUE_FLUSH, null, "call");
        final int[] left = {COUNTDOWN_SECONDS};
        countdownTick = new Runnable() {
            @Override public void run() {
                if (!countingDown) return;
                if (left[0] <= 0) {
                    countingDown = false;
                    dial(number, clearMissed);
                    return;
                }
                cancel.setText("Calling " + who + "  " + left[0] + "\nTOUCH TO CANCEL");
                left[0]--;
                handler.postDelayed(this, 1000);
            }
        };
        countdownTick.run();
    }

    private void cancelCountdown() {
        countingDown = false;
        if (countdownTick != null) handler.removeCallbacks(countdownTick);
        if (tts != null) {
            tts.stop();
            if (ttsReady) tts.speak("Cancelled", TextToSpeech.QUEUE_FLUSH, null, "cancel");
        }
        Ui.buzz(this, 80);
        showCallButton();
    }

    private void dial(String number, boolean clearMissed) {
        showCallButton();
        if (CallHelper.call(this, number) && clearMissed) Prefs.removeMissed(this, number);
        refreshMissed();
    }

    private void addBackButton() {
        TextView back = Ui.bigButton(this, "BACK", Ui.GREY, Ui.WHITE);
        Ui.onClick(back, v -> showCallButton());
        panel.addView(back, Ui.weight(true, 0.6f, Ui.dp(this, 6)));
    }

    private List<Integer> filledSlots() {
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < Prefs.SLOTS; i++) {
            if (!Prefs.name(this, i).isEmpty() && !Prefs.number(this, i).isEmpty()) filled.add(i);
        }
        return filled;
    }

    /** The status strip: missed calls (orange, tap for the list) and the next alarm. */
    private void refreshMissed() {
        List<Prefs.Missed> list = Prefs.missedList(this);
        String alarm = Alarms.nextText(this);
        String missed = "";
        if (list.size() == 1) {
            String time = DateFormat.getTimeFormat(this).format(new java.util.Date(list.get(0).time));
            missed = "Missed call: " + list.get(0).who() + " (" + time + ")";
        } else if (list.size() > 1) {
            missed = list.size() + " missed calls · latest " + list.get(0).who();
        }
        if (missed.isEmpty() && alarm.isEmpty()) {
            statusStrip.setVisibility(View.GONE);
            return;
        }
        String text = missed.isEmpty() ? alarm : (alarm.isEmpty() ? missed : missed + "\n" + alarm);
        statusStrip.setText(text);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 16));
        if (missed.isEmpty()) {
            bg.setColor(0xFF1C1C1E);
            statusStrip.setTextColor(Ui.WHITE);
            statusStrip.setClickable(false);
        } else {
            bg.setColor(Ui.ORANGE);
            statusStrip.setTextColor(Ui.BLACK);
            statusStrip.setClickable(true);
        }
        statusStrip.setBackground(bg);
        statusStrip.setVisibility(View.VISIBLE);
    }

    private void updateBattery(Intent i) {
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        if (level < 0 || scale <= 0) return;
        int pct = Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        boolean low = !charging && pct <= 20;
        LinearLayout.LayoutParams f = (LinearLayout.LayoutParams) batteryFill.getLayoutParams();
        LinearLayout.LayoutParams e = (LinearLayout.LayoutParams) batteryEmpty.getLayoutParams();
        f.weight = Math.max(pct, 3);
        e.weight = 100 - Math.max(pct, 3);
        batteryFill.setLayoutParams(f);
        batteryEmpty.setLayoutParams(e);
        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
        fill.setColor(low ? Ui.RED : (charging ? 0xFF4CAF50 : Ui.WHITE));
        fill.setCornerRadius(Ui.dp(this, 3));
        batteryFill.setBackground(fill);
        batteryText.setText(low ? pct + "% CHARGE ME" : pct + "%" + (charging ? " charging" : ""));
        batteryText.setTextColor(low ? 0xFFFF5252 : Ui.WHITE);
    }

    @SuppressWarnings("deprecation")
    private void hideStatusBar() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void askPin() {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        in.setGravity(Gravity.CENTER);
        pinDialog = new AlertDialog.Builder(this)
                .setTitle("Family PIN")
                .setView(in)
                .setPositiveButton("OK", (d, w) -> {
                    if (Prefs.pin(this).equals(in.getText().toString())) {
                        startActivity(new Intent(this, AdminActivity.class));
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();
        pinDialog.show();
    }
}
