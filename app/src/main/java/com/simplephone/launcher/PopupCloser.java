package com.simplephone.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;
import java.util.Locale;

/**
 * Optional accessibility helper (turned on once in Android's Accessibility settings).
 * Android does not let normal apps close another app's pop-up, such as a USSD message.
 * This helper finds such a pop-up and taps its Cancel button: when the phone is locked,
 * as soon as it appears, when the phone is locked, and again right after it is unlocked.
 * Then it goes to the home screen.
 * It only touches pop-ups from the phone / SIM / USSD system apps.
 * It also sends any other app (a game, the browser…) straight back to the home screen.
 */
public class PopupCloser extends AccessibilityService {
    static volatile PopupCloser instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** A phone pop-up (for example the call cost message) is closed straight away
     *  (a short wait lets its buttons appear on screen first). */
    private static final long AUTO_CLOSE_MS = 400;
    private final Runnable autoClose = () -> {
        if (!ScreenWatcher.busy(this)) closePhonePopups();
    };

    /** Unlocked (or screen on): close pop-ups that were left open. */
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (ScreenWatcher.busy(c)) return;
            handler.postDelayed(() -> closeEverything(), 300);
            handler.postDelayed(() -> closePhonePopups(), 1200);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        ScreenWatcher.start(this);
        Speaker.start(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(unlockReceiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(unlockReceiver, f);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Another app opened (for example a game): go straight back to the home screen.
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null
                && Prefs.blockApps(this)
                && System.currentTimeMillis() > Kiosk.pauseUntil   // family settings open: allow all
                && !ScreenWatcher.busy(this)
                && !allowed(event.getPackageName().toString())) {
            performGlobalAction(GLOBAL_ACTION_HOME);
            return;
        }
        // A pop-up from the phone app appeared: cancel it at once (tried twice, in case it was slow).
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && isPhonePopup(event.getPackageName())) {
            handler.removeCallbacks(autoClose);
            handler.postDelayed(autoClose, AUTO_CLOSE_MS);
            handler.postDelayed(autoClose, AUTO_CLOSE_MS + 1500);
        }
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        try {
            unregisterReceiver(unlockReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    /** Close phone pop-ups and the notification panel, then show the home screen. */
    void closeEverything() {
        if (ScreenWatcher.busy(this)) return;
        boolean closed = closePhonePopups();
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        handler.postDelayed(() -> {
            if (!ScreenWatcher.busy(this)) performGlobalAction(GLOBAL_ACTION_HOME);
        }, closed ? 500 : 100);
    }

    /** Apps that may stay open: this app, calls, USSD, lock screen, power menu, keyboard, installer. */
    private boolean allowed(String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        if (p.equals(getPackageName()) || p.equals("android") || p.equals("com.android.systemui")) return true;
        if (p.contains("incallui") || p.contains("telecom") || p.contains("dialer")) return true;
        if (isPhonePopup(p)) return true;
        if (p.contains("permissioncontroller") || p.contains("packageinstaller")) return true;
        // The current home screen is always allowed (so Home can never loop).
        if (p.equals(homePackage())) return true;
        if (p.contains("inputmethod") || p.contains("keyboard") || p.contains("honeyboard")) return true;
        String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return ime != null && ime.toLowerCase(Locale.ROOT).startsWith(p + "/");
    }

    private String homePackage() {
        try {
            android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) return ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
        }
        return "";
    }

    /** Pop-ups from these apps may be closed. Others are never touched. */
    private static boolean isPhonePopup(CharSequence pkg) {
        if (pkg == null) return false;
        String p = pkg.toString().toLowerCase(Locale.ROOT);
        if (p.contains("incallui") || p.contains("telecom")) return false;
        return p.equals("com.android.phone")
                || p.contains("telephony")
                || p.contains("ussd")
                || p.contains("stk");           // SIM toolkit messages
        // The in-call screen is never touched (it would end or answer calls).
    }

    /** Finds pop-ups from the phone app and taps their Cancel (or OK) button. */
    boolean closePhonePopups() {
        boolean closed = false;
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            for (AccessibilityWindowInfo w : windows) {
                AccessibilityNodeInfo root = w.getRoot();
                if (root == null) continue;
                if (getPackageName().contentEquals(root.getPackageName() == null ? "" : root.getPackageName())) continue;
                if (!isPhonePopup(root.getPackageName())) continue;
                if (clickClose(root)) closed = true;
            }
            // Fallback: the window the user is looking at.
            if (!closed) {
                AccessibilityNodeInfo active = getRootInActiveWindow();
                if (active != null && isPhonePopup(active.getPackageName())) closed = clickClose(active);
            }
        } catch (Exception ignored) {
        }
        return closed;
    }

    /** Taps the dialog's negative button (Cancel), or else one labelled Cancel / Dismiss / OK. */
    private boolean clickClose(AccessibilityNodeInfo root) {
        String[] ids = {"android:id/button2", "android:id/button1"};
        for (String id : ids) {
            List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(id);
            if (found != null) {
                for (AccessibilityNodeInfo n : found) if (click(n)) return true;
            }
        }
        String[] labels = {"Cancel", "Dismiss", "Close", "OK", "Ok"};
        for (String label : labels) {
            List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(label);
            if (found == null) continue;
            for (AccessibilityNodeInfo n : found) {
                CharSequence t = n.getText();
                if (t != null && t.toString().trim().equalsIgnoreCase(label) && click(n)) return true;
            }
        }
        return false;
    }

    private boolean click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo node = n;
        for (int i = 0; i < 4 && node != null; i++) {
            if (node.isClickable() && node.isEnabled()) {
                return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
            node = node.getParent();
        }
        return false;
    }
}
