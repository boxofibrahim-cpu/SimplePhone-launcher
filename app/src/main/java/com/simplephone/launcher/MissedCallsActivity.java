package com.simplephone.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Date;
import java.util.List;

/**
 * All missed calls, newest first, in big letters. Tapping one goes back to the home screen,
 * which shows "CALL name" (press and hold) with the spoken countdown.
 */
public class MissedCallsActivity extends Activity {
    private LinearLayout list;

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { finish(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int m = Ui.dp(this, 6);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(m, m, m, m);
        root.setFitsSystemWindows(true);

        TextView title = new TextView(this);
        title.setText("MISSED CALLS");
        title.setTextColor(Ui.ORANGE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, m, 0, m);
        root.addView(title, Ui.wrap());

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        TextView back = Ui.bigButton(this, "BACK", Ui.GREY, Ui.WHITE);
        Ui.onClick(back, v -> finish());
        TextView clear = Ui.bigButton(this, "Clear all", Ui.RED, Ui.WHITE);
        clear.setMaxLines(1);
        // Clearing needs a hold too, so it is not done by accident.
        Ui.onHold(clear, true, () -> {
            Prefs.clearMissed(this);
            finish();
        });
        bottom.addView(back, Ui.weight(false, 1.4f, m));
        bottom.addView(clear, Ui.weight(false, 1f, m));
        LinearLayout.LayoutParams bl = Ui.wrap();
        bl.height = Ui.dp(this, 90);
        root.addView(bottom, bl);
        setContentView(root);

        fill();

        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(screenOff, f);
    }

    private void fill() {
        List<Prefs.Missed> items = Prefs.missedList(this);
        int m = Ui.dp(this, 6);
        for (Prefs.Missed item : items) {
            TextView row = Ui.bigButton(this, item.who() + "\n" + when(item.time), Ui.BLUE, Ui.WHITE);
            row.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
            row.setMaxLines(3);
            Ui.onClick(row, v -> {
                setResult(RESULT_OK, new Intent()
                        .putExtra(ContactListActivity.EXTRA_NAME, item.who())
                        .putExtra(ContactListActivity.EXTRA_NUMBER, item.number));
                finish();
            });
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.setMargins(m, m, m, m);
            list.addView(row, lp);
        }
        if (items.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("No missed calls.");
            t.setTextColor(Ui.WHITE);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 40), 0, 0);
            list.addView(t);
        }
    }

    /** "4:52 PM today", "9:10 AM yesterday" or "Mon 15 Dec, 9:10 AM". */
    private String when(long time) {
        String clock = DateFormat.getTimeFormat(this).format(new Date(time));
        if (DateUtils.isToday(time)) return clock + " today";
        if (DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS)) return clock + " yesterday";
        return DateFormat.format("EEE d MMM", time) + ", " + clock;
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(screenOff);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
