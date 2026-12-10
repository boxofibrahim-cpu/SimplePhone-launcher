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
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            l.onClick(x);
        });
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
