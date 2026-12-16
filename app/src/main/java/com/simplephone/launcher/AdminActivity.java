package com.simplephone.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Family settings (behind the PIN). Organised in sections:
 * Setup status, Contacts, Alarms, Sound and calls, Appearance, Security, Advanced.
 */
public class AdminActivity extends Activity {
    private static final int REQ_ROLE = 50, REQ_PERMS = 60, REQ_PICK = 100;

    // look
    private static final int BG = 0xFF0F0F10;
    private static final int CARD = 0xFF1C1C1E;
    private static final int FIELD = 0xFF2C2C2E;
    private static final int LINE = 0xFF3A3A3C;
    private static final int TEXT2 = 0xFFA1A1A6;
    private static final int OK = 0xFF34C759;
    private static final int BAD = 0xFFFF453A;
    private static final String[] DAY_NAMES = {"Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"};
    private static final String[] DAY_LONG = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    private LinearLayout col;
    private LinearLayout statusCard;

    // pages: a menu first, then one page per section
    private LinearLayout pageHost, menuPage;
    private ScrollView scroller;
    private TextView barTitle, backBtn;
    private String currentPage = "menu";
    private final java.util.Map<String, LinearLayout> pages = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, TextView> summaries = new java.util.HashMap<>();
    private boolean statusExpanded = false;

    // contacts
    private final EditText[] names = new EditText[Prefs.SLOTS];
    private final EditText[] numbers = new EditText[Prefs.SLOTS];
    private final int[] slotColorSel = new int[Prefs.SLOTS];
    private final TextView[] contactTitle = new TextView[Prefs.SLOTS];
    private final TextView[] contactSub = new TextView[Prefs.SLOTS];
    private final View[] contactDot = new View[Prefs.SLOTS];

    // alarms
    private final Switch[] alarmOn = new Switch[Prefs.ALARMS];
    private final int[] alarmHour = new int[Prefs.ALARMS];
    private final int[] alarmMinute = new int[Prefs.ALARMS];
    private final boolean[][] alarmDays = new boolean[Prefs.ALARMS][7];
    private final EditText[] alarmLabels = new EditText[Prefs.ALARMS];
    private final TextView[] alarmTitle = new TextView[Prefs.ALARMS];
    private final TextView[] alarmSub = new TextView[Prefs.ALARMS];
    private final TextView[] alarmTimeBtn = new TextView[Prefs.ALARMS];

    // options
    private Switch sw24, swSpeaker, swVolume, swKiosk, swBlock, swPocket, swHold, swCountdown, swSpeak;
    private SeekBar ringBar, alarmBar;
    private int clockColorSel;
    private int timeoutSel;
    private static final int[] TIMEOUTS = {15, 30, 60, 120};
    private static final String[] TIMEOUT_NAMES = {"15 sec", "30 sec", "1 min", "2 min"};
    private EditText pinField;
    private Ringtone testing;
    private String voiceSel;
    private TextView voiceSub;
    private android.speech.tts.TextToSpeech voiceTts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // While family settings are open, the full lock is paused (so setup dialogs can open).
        Kiosk.pause(this, 10 * 60 * 1000L);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        // ---- top bar ----
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(16), dp(12), dp(8));
        backBtn = text("‹", 40, Color.WHITE, true);
        backBtn.setPadding(0, 0, dp(14), dp(4));
        backBtn.setVisibility(View.GONE);
        Ui.onClick(backBtn, v -> showPage("menu"));
        bar.addView(backBtn);
        barTitle = text("Family settings", 26, Color.WHITE, true);
        bar.addView(barTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = pill("Cancel", FIELD);
        Ui.onClick(cancel, v -> confirmDiscard());
        bar.addView(cancel);
        root.addView(bar, Ui.wrap());

        // ---- scrolling content ----
        scroller = new ScrollView(this);
        pageHost = new LinearLayout(this);
        pageHost.setOrientation(LinearLayout.VERTICAL);
        pageHost.setPadding(dp(16), 0, dp(16), dp(24));
        scroller.addView(pageHost);
        root.addView(scroller, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        menuPage = newPage("menu", "Family settings", null);
        buildStatus();
        buildContacts();
        buildAlarms();
        buildSound();
        buildSafety();
        buildAppearance();
        buildSecurity();
        buildAdvanced();
        buildMenu();
        showPage("menu");

        // ---- save bar ----
        LinearLayout bottom = new LinearLayout(this);
        bottom.setPadding(dp(16), dp(10), dp(16), dp(14));
        bottom.setBackgroundColor(CARD);
        TextView save = Ui.bigButton(this, "SAVE", Ui.GREEN, Ui.WHITE);
        save.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
        save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        Ui.onClick(save, v -> {
            if (save()) {
                Kiosk.pauseUntil = 0;
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        bottom.addView(save, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)));
        root.addView(bottom, Ui.wrap());

        setContentView(root);
    }

    // =====================================================================
    // Sections
    // =====================================================================

    private void buildStatus() {
        col = menuPage;
        statusCard = card();
    }

    private int statusOk, statusTotal;

    private void updateStatus() {
        statusCard.removeAllViews();
        statusOk = 0;
        statusTotal = 0;
        RoleManager rm = getSystemService(RoleManager.class);
        boolean dialer = rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
        ResolveInfo ri = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        boolean home = ri != null && getPackageName().equals(ri.activityInfo.packageName);
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        boolean dnd = nm != null && nm.isNotificationPolicyAccessGranted();

        statusRow("Home screen", "Simple Phone shows when Home is pressed", home,
                v -> startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)));
        statusRow("Phone app", "Big answer screen and locked call volume", dialer,
                v -> requestDialerRole());
        statusRow("Permissions", "Calls, contacts and notifications", missingPerms().isEmpty(),
                v -> requestPerms());
        statusRow("Helper: close pop-ups, block other apps", "Accessibility › Simple Phone › On",
                PopupCloser.instance != null,
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        statusRow("Screen auto lock", "Allow \"Modify system settings\" for Simple Phone",
                Settings.System.canWrite(this),
                v -> startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName()))));
        statusRow("Volume in Do Not Disturb", "Lets the app keep the ringer on", dnd,
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        statusRow("Full lock (optional)", Kiosk.isOwner(this)
                        ? "Set up" : "Needs the one-time computer setup (README)",
                Kiosk.isOwner(this), null);
        // All green: fold the list into one line (tap to see it).
        if (statusOk == statusTotal && !statusExpanded) {
            statusCard.removeAllViews();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(14), 0, dp(14));
            TextView tick = text("✓", 20, Color.WHITE, true);
            tick.setGravity(Gravity.CENTER);
            tick.setBackground(rounded(OK, 10));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(40), dp(40));
            il.rightMargin = dp(14);
            row.addView(tick, il);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(text("Everything is set up", 18, Color.WHITE, true));
            texts.addView(text(statusOk + " of " + statusTotal + " checks are green · tap to see", 14, TEXT2, false));
            row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Ui.onClick(row, v -> {
                statusExpanded = true;
                updateStatus();
            });
            statusCard.addView(row, Ui.wrap());
        }
    }

    private void buildContacts() {
        newPage("contacts", "Contacts", "Shown after Dad holds CALL. Empty ones are hidden.");
        LinearLayout card = card();
        for (int i = 0; i < Prefs.SLOTS; i++) {
            final int slot = i;
            if (i > 0) divider(card);
            slotColorSel[i] = Prefs.slotColor(this, i);

            LinearLayout header = new LinearLayout(this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(0, dp(12), 0, dp(12));
            contactDot[i] = new View(this);
            contactDot[i].setBackground(circle(slotColorSel[i]));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(28), dp(28));
            dl.rightMargin = dp(14);
            header.addView(contactDot[i], dl);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            contactTitle[i] = text("", 18, Color.WHITE, true);
            contactSub[i] = text("", 14, TEXT2, false);
            texts.addView(contactTitle[i]);
            texts.addView(contactSub[i]);
            header.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView arrow = text("›", 26, TEXT2, false);
            header.addView(arrow);
            card.addView(header, Ui.wrap());

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0, 0, 0, dp(12));
            body.setVisibility(View.GONE);
            card.addView(body, Ui.wrap());
            Ui.onClick(header, v -> toggle(body, arrow));

            names[i] = field(body, "Name", Prefs.name(this, i),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            numbers[i] = field(body, "Phone number", Prefs.number(this, i), InputType.TYPE_CLASS_PHONE);
            TextWatcher w = watcher(() -> updateContactHeader(slot));
            names[i].addTextChangedListener(w);
            numbers[i].addTextChangedListener(w);

            LinearLayout actions = new LinearLayout(this);
            actions.setPadding(0, dp(8), 0, dp(4));
            TextView pick = pill("Pick from contacts", FIELD);
            Ui.onClick(pick, v -> startActivityForResult(
                    new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI),
                    REQ_PICK + slot));
            TextView clear = pill("Clear", FIELD);
            Ui.onClick(clear, v -> {
                names[slot].setText("");
                numbers[slot].setText("");
            });
            actions.addView(pick, spaced());
            actions.addView(clear, spaced());
            body.addView(actions, Ui.wrap());

            small(body, "Button colour");
            swatches(body, Ui.BUTTON_CHOICES, slotColorSel[i], color -> {
                slotColorSel[slot] = color;
                contactDot[slot].setBackground(circle(color));
            });
            updateContactHeader(i);
        }
    }

    private void updateContactHeader(int i) {
        String n = names[i].getText().toString().trim();
        String num = numbers[i].getText().toString().trim();
        contactTitle[i].setText(n.isEmpty() ? "Button " + (i + 1) + " (empty)" : n);
        contactTitle[i].setTextColor(n.isEmpty() ? TEXT2 : Color.WHITE);
        contactSub[i].setText(num.isEmpty() ? "Tap to add a person" : num);
    }

    private void buildAlarms() {
        newPage("alarms", "Alarms", "Rings with a giant STOP button. No days ticked = rings once.");
        LinearLayout card = card();
        for (int i = 0; i < Prefs.ALARMS; i++) {
            final int a = i;
            if (i > 0) divider(card);
            alarmHour[i] = Prefs.alarmHour(this, i);
            alarmMinute[i] = Prefs.alarmMinute(this, i);
            int mask = Prefs.alarmDays(this, i);
            for (int d = 0; d < 7; d++) alarmDays[i][d] = (mask & (1 << d)) != 0;

            LinearLayout header = new LinearLayout(this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(0, dp(12), 0, dp(12));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            alarmTitle[i] = text("", 26, Color.WHITE, true);
            alarmSub[i] = text("", 14, TEXT2, false);
            texts.addView(alarmTitle[i]);
            texts.addView(alarmSub[i]);
            header.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            alarmOn[i] = styledSwitch(Prefs.alarmOn(this, i));
            alarmOn[i].setOnCheckedChangeListener((b, on) -> updateAlarmHeader(a));
            header.addView(alarmOn[i]);
            card.addView(header, Ui.wrap());

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0, 0, 0, dp(12));
            body.setVisibility(View.GONE);
            card.addView(body, Ui.wrap());
            Ui.onClick(header, v -> body.setVisibility(
                    body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

            alarmTimeBtn[i] = pill("", FIELD);
            alarmTimeBtn[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            Ui.onClick(alarmTimeBtn[i], v -> new TimePickerDialog(this, (tp, h, m) -> {
                alarmHour[a] = h;
                alarmMinute[a] = m;
                alarmOn[a].setChecked(true);
                updateAlarmHeader(a);
            }, alarmHour[a], alarmMinute[a], sw24 != null ? sw24.isChecked() : Prefs.use24h(this)).show());
            small(body, "Time");
            body.addView(alarmTimeBtn[i], Ui.wrap());

            small(body, "Repeat on");
            LinearLayout days = new LinearLayout(this);
            int[] order = {1, 2, 3, 4, 5, 6, 0}; // Monday first
            for (int d : order) {
                TextView chip = text(DAY_NAMES[d], 15, Color.WHITE, true);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(chipBg(alarmDays[i][d]));
                Ui.onClick(chip, v -> {
                    alarmDays[a][d] = !alarmDays[a][d];
                    chip.setBackground(chipBg(alarmDays[a][d]));
                    updateAlarmHeader(a);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                days.addView(chip, lp);
            }
            body.addView(days, Ui.wrap());

            alarmLabels[i] = field(body, "Label (e.g. Take medicine)", Prefs.alarmLabel(this, i),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            alarmLabels[i].addTextChangedListener(watcher(() -> updateAlarmHeader(a)));
            updateAlarmHeader(i);
        }
    }

    private void updateAlarmHeader(int i) {
        String t = timeText(alarmHour[i], alarmMinute[i]);
        alarmTitle[i].setText(t);
        alarmTitle[i].setTextColor(alarmOn[i].isChecked() ? Color.WHITE : TEXT2);
        alarmTimeBtn[i].setText(t);
        StringBuilder days = new StringBuilder();
        int count = 0;
        for (int d = 0; d < 7; d++) if (alarmDays[i][d]) count++;
        if (count == 0) days.append("Once");
        else if (count == 7) days.append("Every day");
        else if (count == 5 && !alarmDays[i][0] && !alarmDays[i][6]) days.append("Mon–Fri");
        else {
            int[] order = {1, 2, 3, 4, 5, 6, 0};
            for (int d : order) {
                if (alarmDays[i][d]) {
                    if (days.length() > 0) days.append(", ");
                    days.append(DAY_LONG[d]);
                }
            }
        }
        String label = alarmLabels[i] == null ? "" : alarmLabels[i].getText().toString().trim();
        String state = alarmOn[i].isChecked() ? "" : "Off · ";
        alarmSub[i].setText(state + days + (label.isEmpty() ? "" : " · " + label));
    }

    private void buildSound() {
        newPage("sound", "Sound", "Volumes are locked at these levels.");
        LinearLayout card = card();
        ringBar = slider(card, "Ring volume", Prefs.ringVolume(this));
        TextView testRing = pill("Test ring (3 s)", FIELD);
        Ui.onClick(testRing, v -> testSound(RingtoneManager.TYPE_RINGTONE,
                AudioManager.STREAM_RING, ringBar.getProgress()));
        card.addView(testRing, leftWrap());
        divider(card);
        alarmBar = slider(card, "Alarm volume", Prefs.alarmVolume(this));
        TextView testAlarm = pill("Test alarm (3 s)", FIELD);
        Ui.onClick(testAlarm, v -> testSound(RingtoneManager.TYPE_ALARM,
                AudioManager.STREAM_ALARM, alarmBar.getProgress()));
        card.addView(testAlarm, leftWrap());
        divider(card);
        voiceSel = Prefs.voiceName(this);
        voiceSub = actionRow(card, "Voice", "", v -> pickVoice());
        showVoiceName();
        divider(card);
        swVolume = switchRow(card, "Lock volumes",
                "Call earpiece always at maximum; ring and alarm as set above", Prefs.lockVolume(this));
        divider(card);
        swSpeaker = switchRow(card, "Always use loudspeaker", "Every call starts on speaker",
                Prefs.loudspeaker(this));
    }

    private void buildSafety() {
        newPage("safety", "Call safety", "Stops calls being made by accident.");
        LinearLayout card = card();
        swPocket = switchRow(card, "Pocket protection",
                "Touches are ignored while the top of the phone is covered", Prefs.pocketGuard(this));
        divider(card);
        swHold = switchRow(card, "Press and hold to call",
                "CALL and names need a 1-second hold; the phone vibrates when accepted",
                Prefs.holdToCall(this));
        divider(card);
        swCountdown = switchRow(card, "Say name and wait 3 seconds",
                "\"Calling Abay\" is spoken; a touch anywhere cancels", Prefs.callCountdown(this));
        divider(card);
        swSpeak = switchRow(card, "Say the time when unlocked",
                "\"It is 9:52 in the morning\", plus missed calls", Prefs.speakTime(this));
    }

    private void buildAppearance() {
        newPage("appearance", "Appearance", null);
        LinearLayout card = card();
        small(card, "Clock colour");
        clockColorSel = Prefs.clockColor(this);
        swatches(card, Ui.CLOCK_CHOICES, clockColorSel, color -> clockColorSel = color);
        divider(card);
        small(card, "Screen turns off and locks after");
        timeoutSel = Prefs.screenTimeout(this);
        LinearLayout chips = new LinearLayout(this);
        List<TextView> chipViews = new ArrayList<>();
        for (int k = 0; k < TIMEOUTS.length; k++) {
            final int sec = TIMEOUTS[k];
            TextView chip = text(TIMEOUT_NAMES[k], 15, Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(chipBg(sec == timeoutSel));
            chipViews.add(chip);
            Ui.onClick(chip, v -> {
                timeoutSel = sec;
                for (int j = 0; j < chipViews.size(); j++) {
                    chipViews.get(j).setBackground(chipBg(TIMEOUTS[j] == sec));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            lp.setMargins(dp(2), 0, dp(2), dp(10));
            chips.addView(chip, lp);
        }
        card.addView(chips, Ui.wrap());
        divider(card);
        sw24 = switchRow(card, "24-hour clock", "Off shows 5:19 instead of 17:19", Prefs.use24h(this));
        sw24.setOnCheckedChangeListener((b, on) -> {
            for (int i = 0; i < Prefs.ALARMS; i++) updateAlarmHeader(i);
        });
    }

    private void buildSecurity() {
        newPage("security", "Security", "Hold the clock for 3 seconds to open family settings.");
        LinearLayout card = card();
        small(card, "Family PIN (at least 4 digits)");
        pinField = field(card, "PIN", Prefs.pin(this), InputType.TYPE_CLASS_NUMBER);
        divider(card);
        swBlock = switchRow(card, "Block other apps",
                "Games and other apps close at once (needs the helper in Setup)", Prefs.blockApps(this));
        divider(card);
        swKiosk = switchRow(card, "Full lock",
                "Blocks notifications, settings and other apps (needs the computer setup)",
                Prefs.kiosk(this));
    }

    private void buildAdvanced() {
        LinearLayout card = card();
        actionRow(card, "Open Android settings", "The lock pauses for 10 minutes", v -> {
            save();
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        });
        if (Kiosk.isOwner(this)) {
            divider(card);
            actionRow(card, "Remove full lock completely", "Needed before uninstalling the app",
                    v -> new AlertDialog.Builder(this)
                            .setTitle("Remove full lock?")
                            .setMessage("The phone will no longer be locked to this app. "
                                    + "You need the computer setup again to turn it back on.")
                            .setPositiveButton("Remove", (d, w) -> {
                                Kiosk.removeOwner(this);
                                updateStatus();
                            })
                            .setNegativeButton("Cancel", null)
                            .show());
        }
    }

    // =====================================================================
    // Voice choice
    // =====================================================================

    private static final String SAMPLE = "It is 9 52 in the morning. Calling Abay.";

    private void showVoiceName() {
        voiceSub.setText(voiceSel.isEmpty() ? "Phone's normal voice" : voiceLabel(voiceSel));
    }

    /** "English (United States) · voice iom", from a name like en-us-x-iom-local. */
    private String voiceLabel(String name) {
        String[] p = name.toLowerCase(Locale.ROOT).split("[-_#]");
        String id = p.length >= 4 ? p[3] : name;
        return "Voice " + id + (name.contains("network") ? " (needs internet)" : "");
    }

    /** Lists the installed voices in the phone's language; tapping one plays a sample. */
    private void pickVoice() {
        Toast.makeText(this, "Loading voices…", Toast.LENGTH_SHORT).show();
        if (voiceTts != null) voiceTts.shutdown();
        voiceTts = new android.speech.tts.TextToSpeech(this, status -> runOnUiThread(() -> {
            if (status != android.speech.tts.TextToSpeech.SUCCESS) {
                Toast.makeText(this, "No speech engine on this phone", Toast.LENGTH_LONG).show();
                return;
            }
            List<android.speech.tts.Voice> list = new ArrayList<>();
            String lang = Locale.getDefault().getLanguage();
            try {
                for (android.speech.tts.Voice v : voiceTts.getVoices()) {
                    if (!v.getLocale().getLanguage().equals(lang)) continue;
                    if (v.getFeatures() != null && v.getFeatures().contains("notInstalled")) continue;
                    list.add(v);
                }
            } catch (Exception ignored) {
            }
            // Voices on the phone first, then by country, then by name.
            list.sort((x, y) -> {
                int n = Boolean.compare(x.isNetworkConnectionRequired(), y.isNetworkConnectionRequired());
                if (n != 0) return n;
                int c = x.getLocale().getDisplayCountry().compareTo(y.getLocale().getDisplayCountry());
                return c != 0 ? c : x.getName().compareTo(y.getName());
            });
            String[] labels = new String[list.size() + 1];
            labels[0] = "Phone's normal voice";
            int checked = 0;
            for (int i = 0; i < list.size(); i++) {
                android.speech.tts.Voice v = list.get(i);
                String country = v.getLocale().getDisplayCountry();
                labels[i + 1] = (country.isEmpty() ? "" : country + " · ") + voiceLabel(v.getName());
                if (v.getName().equals(voiceSel)) checked = i + 1;
            }
            final String[] chosen = {voiceSel};
            new AlertDialog.Builder(this)
                    .setTitle("Pick a voice (tap to hear it)")
                    .setSingleChoiceItems(labels, checked, (d, which) -> {
                        voiceTts.setPitch(1f);
                        voiceTts.setSpeechRate(1f);
                        if (which == 0) {
                            chosen[0] = "";
                            if (voiceTts.getDefaultVoice() != null) voiceTts.setVoice(voiceTts.getDefaultVoice());
                        } else {
                            chosen[0] = list.get(which - 1).getName();
                            voiceTts.setVoice(list.get(which - 1));
                        }
                        voiceTts.speak(SAMPLE, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sample");
                    })
                    .setPositiveButton("Use this voice", (d, w) -> {
                        voiceSel = chosen[0];
                        showVoiceName();
                        voiceTts.stop();
                    })
                    .setNegativeButton("Cancel", (d, w) -> voiceTts.stop())
                    .show();
        }));
    }

    @Override
    protected void onDestroy() {
        if (voiceTts != null) voiceTts.shutdown();
        super.onDestroy();
    }

    // =====================================================================
    // Life cycle
    // =====================================================================

    @Override
    protected void onResume() {
        super.onResume();
        if (currentPage.equals("menu")) showPage("menu");
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (testing != null) testing.stop();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (!currentPage.equals("menu")) {
            showPage("menu");
            return;
        }
        if (save()) {
            Kiosk.pauseUntil = 0;
            finish();
        }
    }

    private void confirmDiscard() {
        new AlertDialog.Builder(this)
                .setTitle("Close without saving?")
                .setMessage("Changes made on this screen will be lost.")
                .setPositiveButton("Close", (d, w) -> {
                    Kiosk.pauseUntil = 0;
                    finish();
                })
                .setNegativeButton("Keep editing", null)
                .show();
    }

    private boolean save() {
        String pin = pinField.getText().toString().trim();
        if (pin.length() < 4) {
            Toast.makeText(this, "PIN must be at least 4 digits", Toast.LENGTH_LONG).show();
            return false;
        }
        for (int i = 0; i < Prefs.SLOTS; i++) {
            Prefs.setContact(this, i, names[i].getText().toString(), numbers[i].getText().toString());
            Prefs.setSlotColor(this, i, slotColorSel[i]);
        }
        Prefs.setPin(this, pin);
        Prefs.setOptions(this, sw24.isChecked(), swSpeaker.isChecked(), swVolume.isChecked(), swKiosk.isChecked());
        Prefs.setClockColor(this, clockColorSel);
        Prefs.setBlockApps(this, swBlock.isChecked());
        Prefs.setScreenTimeout(this, timeoutSel);
        Prefs.setSpeakTime(this, swSpeak.isChecked());
        Prefs.setVoiceName(this, voiceSel);
        Speaker.voiceChanged(this);
        Prefs.setCallSafety(this, swPocket.isChecked(), swHold.isChecked(), swCountdown.isChecked());
        Prefs.setVolumes(this, ringBar.getProgress(), alarmBar.getProgress());
        for (int i = 0; i < Prefs.ALARMS; i++) {
            int days = 0;
            for (int d = 0; d < 7; d++) if (alarmDays[i][d]) days |= 1 << d;
            Prefs.setAlarm(this, i, alarmOn[i].isChecked(), alarmHour[i], alarmMinute[i], days,
                    alarmLabels[i].getText().toString());
        }
        Alarms.scheduleAll(this);
        VolumeGuard.maxOut(this);
        return true;
    }

    // =====================================================================
    // Permissions and roles
    // =====================================================================

    private List<String> missingPerms() {
        List<String> want = new ArrayList<>();
        want.add(Manifest.permission.CALL_PHONE);
        want.add(Manifest.permission.READ_CONTACTS);
        if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS);
        List<String> missing = new ArrayList<>();
        for (String p : want) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        return missing;
    }

    private void requestPerms() {
        List<String> missing = missingPerms();
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), REQ_PERMS);
    }

    @SuppressWarnings("deprecation")
    private void requestDialerRole() {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            Toast.makeText(this, "This phone does not allow changing the phone app", Toast.LENGTH_LONG).show();
        } else if (!rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQ_ROLE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        updateStatus();
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        int slot = requestCode - REQ_PICK;
        if (slot >= 0 && slot < Prefs.SLOTS && resultCode == RESULT_OK && data != null && data.getData() != null) {
            String[] proj = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER};
            try (Cursor c = getContentResolver().query(data.getData(), proj, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    names[slot].setText(c.getString(0));
                    numbers[slot].setText(c.getString(1));
                }
            } catch (Exception e) {
                Toast.makeText(this, "Could not read that contact", Toast.LENGTH_SHORT).show();
            }
        }
        updateStatus();
    }

    // =====================================================================
    // Sound test
    // =====================================================================

    private void testSound(int type, int stream, int percent) {
        if (testing != null) testing.stop();
        AudioManager am = getSystemService(AudioManager.class);
        try {
            am.setStreamVolume(stream, VolumeGuard.levelFor(am, stream, percent), 0);
        } catch (Exception ignored) {
        }
        testing = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(type));
        if (testing == null) return;
        testing.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(stream == AudioManager.STREAM_ALARM
                        ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build());
        testing.play();
        final Ringtone r = testing;
        col.postDelayed(r::stop, 3000);
    }

    private String timeText(int h, int m) {
        boolean h24 = sw24 != null ? sw24.isChecked() : Prefs.use24h(this);
        if (h24) return String.format(Locale.US, "%02d:%02d", h, m);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(Locale.US, "%d:%02d %s", h12, m, h < 12 ? "AM" : "PM");
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    // =====================================================================
    // Building blocks
    // =====================================================================

    private int dp(float v) { return Ui.dp(this, v); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(2), Color.WHITE);
        return d;
    }

    /** Starts a new page; everything built next goes on it. */
    private LinearLayout newPage(String key, String title, String subtitle) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setTag(title);
        if (subtitle != null) {
            TextView s = text(subtitle, 15, TEXT2, false);
            s.setPadding(dp(4), dp(4), 0, dp(6));
            page.addView(s, Ui.wrap());
        }
        page.setVisibility(View.GONE);
        pageHost.addView(page, Ui.wrap());
        pages.put(key, page);
        col = page;
        return page;
    }

    /** A rounded card on the current page. */
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(CARD, 16));
        card.setPadding(dp(16), dp(4), dp(16), dp(4));
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = dp(12);
        col.addView(card, lp);
        return card;
    }

    private void showPage(String key) {
        currentPage = key;
        for (java.util.Map.Entry<String, LinearLayout> e : pages.entrySet()) {
            e.getValue().setVisibility(e.getKey().equals(key) ? View.VISIBLE : View.GONE);
        }
        boolean menu = key.equals("menu");
        barTitle.setText((String) pages.get(key).getTag());
        backBtn.setVisibility(menu ? View.GONE : View.VISIBLE);
        if (menu) {
            updateSummaries();
            updateStatus();
        }
        scroller.scrollTo(0, 0);
    }

    /** The menu: one row per section, each with a short summary of its settings. */
    private void buildMenu() {
        col = menuPage;
        LinearLayout card = card();
        menuRow(card, "contacts", "C", 0xFF1565C0, "Contacts");
        menuRow(card, "alarms", "A", 0xFFE65100, "Alarms");
        menuRow(card, "sound", "S", 0xFF6A1B9A, "Sound");
        menuRow(card, "safety", "P", 0xFF00695C, "Call safety");
        menuRow(card, "appearance", "L", 0xFFAD1457, "Appearance");
        menuRow(card, "security", "K", 0xFF424242, "Security");
        TextView version = text("Simple Phone " + versionName(), 13, TEXT2, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(16), 0, 0);
        col.addView(version, Ui.wrap());
    }

    private void menuRow(LinearLayout card, String key, String letter, int color, String title) {
        if (card.getChildCount() > 0) divider(card);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(14));
        TextView icon = text(letter, 18, Color.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(color, 10));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(40), dp(40));
        il.rightMargin = dp(14);
        row.addView(icon, il);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 18, Color.WHITE, true));
        TextView sum = text("", 14, TEXT2, false);
        texts.addView(sum);
        summaries.put(key, sum);
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 28, TEXT2, false));
        Ui.onClick(row, v -> showPage(key));
        card.addView(row, Ui.wrap());
    }

    private void updateSummaries() {
        int people = 0;
        for (int i = 0; i < Prefs.SLOTS; i++) {
            if (!names[i].getText().toString().trim().isEmpty()
                    && !numbers[i].getText().toString().trim().isEmpty()) people++;
        }
        summaries.get("contacts").setText(people == 0 ? "Nobody added yet"
                : people + (people == 1 ? " person" : " people") + " on the call screen");
        int on = 0;
        for (int i = 0; i < Prefs.ALARMS; i++) if (alarmOn[i].isChecked()) on++;
        summaries.get("alarms").setText(on == 0 ? "None on" : on + " on");
        summaries.get("sound").setText("Ring " + ringBar.getProgress() + "% · alarm " + alarmBar.getProgress()
                + "%" + (swVolume.isChecked() ? " · locked" : ""));
        List<String> safe = new ArrayList<>();
        if (swPocket.isChecked()) safe.add("pocket");
        if (swHold.isChecked()) safe.add("hold");
        if (swCountdown.isChecked()) safe.add("countdown");
        if (swSpeak.isChecked()) safe.add("time");
        summaries.get("safety").setText(safe.isEmpty() ? "All off" : "On: " + String.join(", ", safe));
        String to = timeoutSel < 60 ? timeoutSel + " sec" : (timeoutSel / 60) + " min";
        summaries.get("appearance").setText("Locks after " + to + " · " + (sw24.isChecked() ? "24-hour" : "12-hour") + " clock");
        summaries.get("security").setText("PIN set · other apps " + (swBlock.isChecked() ? "blocked" : "allowed"));
    }

    /** A section heading with a rounded card under it; returns the card. */
    private LinearLayout section(String title, String subtitle) {
        TextView h = text(title.toUpperCase(Locale.ROOT), 14, Ui.YELLOW, true);
        h.setLetterSpacing(0.08f);
        h.setPadding(dp(4), dp(22), 0, dp(4));
        col.addView(h, Ui.wrap());
        if (subtitle != null) {
            TextView s = text(subtitle, 14, TEXT2, false);
            s.setPadding(dp(4), 0, 0, dp(8));
            col.addView(s, Ui.wrap());
        }
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(CARD, 16));
        card.setPadding(dp(16), dp(4), dp(16), dp(4));
        col.addView(card, Ui.wrap());
        return card;
    }

    private void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(LINE);
        parent.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
    }

    private void small(LinearLayout parent, String s) {
        TextView t = text(s, 14, TEXT2, false);
        t.setPadding(0, dp(12), 0, dp(6));
        parent.addView(t, Ui.wrap());
    }

    private TextView pill(String s, int color) {
        TextView t = text(s, 15, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), rounded(color, 22), null));
        t.setClickable(true);
        return t;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(0, 0, dp(8), 0);
        return lp;
    }

    private LinearLayout.LayoutParams leftWrap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(12));
        return lp;
    }

    private EditText field(LinearLayout parent, String hint, String value, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(inputType);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF7C7C80);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setBackground(rounded(FIELD, 10));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.setMargins(0, dp(6), 0, dp(2));
        parent.addView(e, lp);
        return e;
    }

    private Switch styledSwitch(boolean checked) {
        Switch s = new Switch(this);
        s.setChecked(checked);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{Color.WHITE, 0xFFBDBDBD}));
        s.setTrackTintList(new ColorStateList(states, new int[]{OK, 0xFF48484A}));
        Ui.onClick(s, x -> { });  // vibrate when the switch itself is tapped
        return s;
    }

    private Switch switchRow(LinearLayout card, String title, String sub, boolean checked) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 17, Color.WHITE, true));
        if (sub != null) texts.addView(text(sub, 14, TEXT2, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch s = styledSwitch(checked);
        row.addView(s);
        Ui.onClick(row, v -> s.toggle());
        card.addView(row, Ui.wrap());
        return s;
    }

    private TextView actionRow(LinearLayout card, String title, String sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 17, Color.WHITE, true));
        TextView subView = text(sub == null ? "" : sub, 14, TEXT2, false);
        if (sub != null) texts.addView(subView);
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 26, TEXT2, false));
        Ui.onClick(row, l);
        card.addView(row, Ui.wrap());
        return subView;
    }

    private void statusRow(String title, String sub, boolean ok, View.OnClickListener fix) {
        if (fix != null) {   // optional items (no Fix button) are not counted
            statusTotal++;
            if (ok) statusOk++;
        }
        if (statusCard.getChildCount() > 0) divider(statusCard);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        View dot = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(ok ? OK : BAD);
        dot.setBackground(d);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(14), dp(14));
        dl.rightMargin = dp(14);
        row.addView(dot, dl);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 17, Color.WHITE, true));
        texts.addView(text(sub, 14, TEXT2, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (!ok && fix != null) {
            TextView fixBtn = pill("Fix", Ui.BLUE);
            Ui.onClick(fixBtn, fix);
            row.addView(fixBtn);
        }
        statusCard.addView(row, Ui.wrap());
    }

    private SeekBar slider(LinearLayout card, String title, int value) {
        LinearLayout top = new LinearLayout(this);
        top.setPadding(0, dp(12), 0, 0);
        top.addView(text(title, 17, Color.WHITE, true),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView pct = text(value + "%", 17, Ui.YELLOW, true);
        top.addView(pct);
        card.addView(top, Ui.wrap());
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(value);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.YELLOW));
        bar.setThumbTintList(ColorStateList.valueOf(Ui.YELLOW));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) { pct.setText(p + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.height = dp(44);
        card.addView(bar, lp);
        return bar;
    }

    private GradientDrawable chipBg(boolean on) {
        GradientDrawable d = rounded(on ? Ui.BLUE : FIELD, 21);
        if (!on) d.setStroke(dp(1), LINE);
        return d;
    }

    private void toggle(View body, TextView arrow) {
        boolean open = body.getVisibility() != View.VISIBLE;
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        arrow.setRotation(open ? 90 : 0);
    }

    private interface Action { void run(); }

    private TextWatcher watcher(Action a) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { a.run(); }
        };
    }

    private interface ColorPicked { void picked(int color); }

    /** A row of colour squares; the chosen one gets a thick white frame. */
    private void swatches(LinearLayout parent, int[] colors, int selected, ColorPicked onPick) {
        LinearLayout row = new LinearLayout(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        int size = dp(40), m = dp(4);
        List<View> views = new ArrayList<>();
        for (int color : colors) {
            View v = new View(this);
            v.setBackground(swatchShape(color, color == selected));
            Ui.onClick(v, x -> {
                for (int k = 0; k < views.size(); k++) {
                    views.get(k).setBackground(swatchShape(colors[k], views.get(k) == x));
                }
                onPick.picked(color);
            });
            views.add(v);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(m, m, m, m);
            row.addView(v, lp);
        }
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.bottomMargin = dp(10);
        parent.addView(hs, lp);
    }

    private GradientDrawable swatchShape(int color, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(selected ? 4 : 1), selected ? Color.WHITE : 0xFF555555);
        return d;
    }
}
