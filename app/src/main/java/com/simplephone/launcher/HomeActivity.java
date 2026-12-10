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
    private TextView battery, alarmLine, callBanner, missedText;
    private LinearLayout missedRow, panel;
    private AlertDialog pinDialog;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable askPinRunnable = this::askPin;
    /** After 30 seconds without a touch, the contacts list closes and the CALL button returns. */
    private final Runnable backToStart = this::showCallButton;
    private static final long IDLE_MS = 30_000;
    private static final int REQ_CONTACT = 300;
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

        date = smallClock(34, Ui.WHITE);
        date.setFormat12Hour("EEEE\nd MMMM yyyy");
        date.setFormat24Hour("EEEE\nd MMMM yyyy");
        root.addView(date, Ui.wrap());

        battery = new TextView(this);
        battery.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        battery.setGravity(Gravity.CENTER);
        battery.setTypeface(Typeface.DEFAULT_BOLD);
        battery.setPadding(m, m, m, m);
        root.addView(battery, Ui.wrap());

        alarmLine = new TextView(this);
        alarmLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        alarmLine.setTextColor(Ui.WHITE);
        alarmLine.setGravity(Gravity.CENTER);
        alarmLine.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(alarmLine, Ui.wrap());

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

        // --- Missed call banner ---
        missedRow = new LinearLayout(this);
        missedRow.setOrientation(LinearLayout.HORIZONTAL);
        missedText = Ui.bigButton(this, "", Ui.ORANGE, Ui.BLACK);
        missedText.setMaxLines(3);
        Ui.onClick(missedText, v -> {
            String who = Prefs.missedName(this);
            String n = Prefs.missedNumber(this);
            showConfirm(who.isEmpty() ? n : who, n, true);
        });
        TextView clear = Ui.bigButton(this, "✕", Ui.GREY, Ui.WHITE);
        Ui.onClick(clear, v -> {
            Prefs.clearMissed(this);
            refreshMissed();
        });
        missedRow.addView(missedText, Ui.weight(false, 4f, m));
        missedRow.addView(clear, Ui.weight(false, 1f, m));
        LinearLayout.LayoutParams mrl = Ui.wrap();
        mrl.height = Ui.dp(this, 120);
        root.addView(missedRow, mrl);

        // --- Bottom area: one big CALL button; the contacts only appear after tapping it ---
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        root.addView(panel, Ui.weight(true, 4.5f, 0));

        setContentView(root);
        VolumeGuard.start(this);
        ScreenWatcher.start(this);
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
            showConfirm(pendingName, pendingNumber, false);
            pendingName = null;
            pendingNumber = null;
        } else {
            showCallButton();
        }
        Alarms.scheduleAll(this);
        String next = Alarms.nextText(this);
        alarmLine.setText(next);
        alarmLine.setVisibility(next.isEmpty() ? View.GONE : View.VISIBLE);
        refreshMissed();
        onCallStateChanged();
        CallManager.addListener(this);
        Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) updateBattery(sticky);
        hideStatusBar();
        VolumeGuard.maxOut(this);
        Kiosk.apply(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(askPinRunnable);
        handler.removeCallbacks(backToStart);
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
        if (handler.hasCallbacks(backToStart)) {
            handler.removeCallbacks(backToStart);
            handler.postDelayed(backToStart, IDLE_MS);
        }
        return super.dispatchTouchEvent(ev);
    }

    /** The start state: CALL button showing, no dialogs open. */
    private void resetToStart() {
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
        Ui.onClick(call, v -> showContacts());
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
                    TextView b = Ui.bigButton(this, Prefs.name(this, slot),
                            Prefs.slotColor(this, slot), Ui.WHITE);
                    Ui.onClick(b, v -> {
                        showCallButton();
                        CallHelper.call(this, Prefs.number(this, slot));
                    });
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
        if (requestCode == REQ_CONTACT && resultCode == RESULT_OK && data != null) {
            pendingName = data.getStringExtra(ContactListActivity.EXTRA_NAME);
            pendingNumber = data.getStringExtra(ContactListActivity.EXTRA_NUMBER);
        }
    }

    /** Missed-call bar tapped: ask first, with one big button, instead of calling at once. */
    private void showConfirm(String who, String number, boolean clearMissed) {
        panel.removeAllViews();
        int m = Ui.dp(this, 6);
        TextView b = Ui.bigButton(this, "CALL " + who, Ui.GREEN, Ui.WHITE);
        Ui.onClick(b, v -> {
            showCallButton();
            if (CallHelper.call(this, number) && clearMissed) Prefs.clearMissed(this);
            refreshMissed();
        });
        panel.addView(b, Ui.weight(true, 2f, m));
        addBackButton();
        handler.postDelayed(backToStart, IDLE_MS);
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

    private void refreshMissed() {
        String number = Prefs.missedNumber(this);
        if (number.isEmpty()) {
            missedRow.setVisibility(View.GONE);
            return;
        }
        String who = Prefs.missedName(this);
        if (who.isEmpty()) who = number;
        String time = DateFormat.getTimeFormat(this).format(new java.util.Date(Prefs.missedTime(this)));
        missedText.setText("MISSED CALL: " + who + " (" + time + ")");
        missedRow.setVisibility(View.VISIBLE);
    }

    private void updateBattery(Intent i) {
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        if (level < 0 || scale <= 0) return;
        int pct = Math.round(level * 100f / scale);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        if (!charging && pct <= 20) {
            battery.setText("LOW BATTERY " + pct + "% – PLEASE CHARGE");
            battery.setTextColor(Ui.WHITE);
            battery.setBackgroundColor(Ui.RED);
        } else {
            battery.setText("Battery " + pct + "%" + (charging ? " (charging)" : ""));
            battery.setTextColor(0xFFBDBDBD);
            battery.setBackgroundColor(Color.TRANSPARENT);
        }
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
