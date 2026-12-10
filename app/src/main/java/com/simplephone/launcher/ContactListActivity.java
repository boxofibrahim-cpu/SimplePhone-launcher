package com.simplephone.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;

/**
 * All the phone's contacts in big letters, inside the app (so it also works with the full lock).
 * Tapping a person returns to the home screen, which then asks "CALL name?".
 */
public class ContactListActivity extends Activity {
    static final String EXTRA_NAME = "name";
    static final String EXTRA_NUMBER = "number";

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

        TextView back = Ui.bigButton(this, "BACK", Ui.GREY, Ui.WHITE);
        Ui.onClick(back, v -> finish());
        LinearLayout.LayoutParams bl = Ui.wrap();
        bl.height = Ui.dp(this, 80);
        bl.setMargins(m, m, m, m);
        root.addView(back, bl);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            list.addView(message("Contacts are not allowed yet.\nFamily: open settings and fix Permissions."));
        } else {
            fill(list);
        }

        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(screenOff, f);
    }

    private void fill(LinearLayout list) {
        String[] proj = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER};
        int m = Ui.dp(this, 6);
        Set<String> seen = new HashSet<>();
        int count = 0;
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                proj, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC")) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(0);
                String number = c.getString(1);
                if (number == null || number.trim().isEmpty()) continue;
                if (name == null || name.trim().isEmpty()) name = number;
                String key = name + "|" + Names.digits(number);
                if (!seen.add(key)) continue; // same person and number listed twice
                final String n = name, num = number;
                TextView row = Ui.bigButton(this, name + "\n" + num,
                        Ui.SLOT_COLORS[count % Ui.SLOT_COLORS.length], Ui.WHITE);
                row.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
                row.setMaxLines(3);
                Ui.onClick(row, v -> {
                    setResult(RESULT_OK, new Intent().putExtra(EXTRA_NAME, n).putExtra(EXTRA_NUMBER, num));
                    finish();
                });
                LinearLayout.LayoutParams lp = Ui.wrap();
                lp.setMargins(m, m, m, m);
                list.addView(row, lp);
                count++;
            }
        } catch (Exception ignored) {
        }
        if (count == 0) list.addView(message("No contacts on this phone."));
    }

    private TextView message(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Ui.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 40), 0, 0);
        return t;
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
