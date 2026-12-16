package com.simplephone.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look: black background, very large bold text, strong colours. */
final class Ui {
    static final int BLACK = 0xFF000000;
    static final int WHITE = 0xFFFFFFFF;
    static final int YELLOW = 0xFFFFD600;
    static final int GREEN = 0xFF00873C;
    static final int RED = 0xFFC62828;
    static final int BLUE = 0xFF1565C0;
    static final int ORANGE = 0xFFFFB300;
    static final int GREY = 0xFF424242;

    /** Speed-dial colours: all have strong contrast with white text; red is kept for "decline/end". */
    static final int[] SLOT_COLORS = {
            0xFF1565C0, 0xFF2E7D32, 0xFF6A1B9A, 0xFF00695C, 0xFF5D4037, 0xFF283593
    };

    /** Choices for the clock colour (all bright, for black background). */
    static final int[] CLOCK_CHOICES = {
            0xFFFFD600, 0xFFFFFFFF, 0xFF76FF03, 0xFF00E5FF, 0xFFFF9100, 0xFFFF80AB
    };

    /** Choices for speed-dial buttons (all dark enough for white text). */
    static final int[] BUTTON_CHOICES = {
            0xFF1565C0, 0xFF2E7D32, 0xFF6A1B9A, 0xFF00695C, 0xFF5D4037,
            0xFF283593, 0xFFAD1457, 0xFFE65100, 0xFF424242, 0xFFB71C1C
    };

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** A big rounded button whose text grows to fill it. */
    static TextView bigButton(Context c, String text, int bg, int fg) {
        TextView b = new TextView(c);
        b.setText(text);
        b.setTextColor(fg);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        // One word (ANSWER, CALL, a name) stays on one line so it is never split in the middle.
        boolean oneWord = !text.trim().contains(" ") && !text.contains("\n");
        b.setMaxLines(oneWord ? 1 : 2);
        int p = dp(c, 12);
        b.setPadding(p, p, p, p);
        b.setAutoSizeTextTypeUniformWithConfiguration(18, 80, 2, TypedValue.COMPLEX_UNIT_SP);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(bg);
        shape.setCornerRadius(dp(c, 20));
        shape.setStroke(dp(c, 3), WHITE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), shape, null));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Click that also gives a little vibration, so it is clear the press worked. */
    static void onClick(View v, View.OnClickListener l) {
        v.setOnClickListener(x -> {
            // A short, firm buzz on every button, even if the phone's touch vibration is off.
            buzz(x.getContext(), TAP_MS);
            l.onClick(x);
        });
    }

    static final long HOLD_MS = 1000;
    /** Vibration lengths: a short tick for a tap or the start of a hold, a long one when a hold is accepted. */
    static final long TAP_MS = 40, ACCEPT_MS = 150;

    /**
     * Press and hold for one second to act (when hold is on). The button dims while held,
     * and the phone vibrates when the action is accepted. A short touch does nothing.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static void onHold(View v, boolean hold, Runnable action) {
        if (!hold) {
            onClick(v, x -> action.run());
            return;
        }
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable fire = () -> {
            v.setAlpha(1f);
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            buzz(v.getContext(), ACCEPT_MS);
            action.run();
        };
        v.setOnClickListener(null);
        v.setOnTouchListener((x, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    x.setAlpha(0.6f);
                    buzz(x.getContext(), 20); // light tick: "keep holding"
                    h.postDelayed(fire, HOLD_MS);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (e.getX() < 0 || e.getY() < 0 || e.getX() > x.getWidth() || e.getY() > x.getHeight()) {
                        h.removeCallbacks(fire);
                        x.setAlpha(1f);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(fire);
                    x.setAlpha(1f);
                    return true;
            }
            return true;
        });
    }

    static void buzz(Context c, long ms) {
        try {
            android.os.Vibrator vib = c.getSystemService(android.os.Vibrator.class);
            if (vib != null && vib.hasVibrator()) {
                vib.vibrate(android.os.VibrationEffect.createOneShot(ms,
                        android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }

    static LinearLayout.LayoutParams weight(boolean vertical, float w, int marginPx) {
        LinearLayout.LayoutParams lp = vertical
                ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, w)
                : new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w);
        lp.setMargins(marginPx, marginPx, marginPx, marginPx);
        return lp;
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
