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

    /** A colour a little darker, for the bottom edge of a button. */
    static int darker(int color) {
        int r = (int) (((color >> 16) & 0xFF) * 0.6), g = (int) (((color >> 8) & 0xFF) * 0.6),
                bl = (int) ((color & 0xFF) * 0.6);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** A lighter tint of a colour, for the letter circles. */
    static int lighter(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, bl = color & 0xFF;
        r += (255 - r) * 0.55; g += (255 - g) * 0.55; bl += (255 - bl) * 0.55;
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Flat, round-cornered button face with a darker bottom edge, so it looks pressable. */
    static android.graphics.drawable.Drawable buttonShape(Context c, int bg) {
        float r = dp(c, 22);
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(darker(bg));
        edge.setCornerRadius(r);
        GradientDrawable face = new GradientDrawable();
        face.setColor(bg);
        face.setCornerRadius(r);
        android.graphics.drawable.LayerDrawable layers =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{edge, face});
        layers.setLayerInset(1, 0, 0, 0, dp(c, 6));
        return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), layers, null);
    }

    /** A contact button: a big circle with the first letter, then the name. */
    static TextView contactButton(Context c, String name, int bg) {
        TextView b = bigButton(c, name, bg, WHITE);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setPadding(dp(c, 16), dp(c, 8), dp(c, 12), dp(c, 14));
        b.setCompoundDrawablePadding(dp(c, 16));
        String letter = name.trim().isEmpty() ? "?" : name.trim().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        LetterCircle d = new LetterCircle(letter, lighter(bg), darker(bg));
        int size = dp(c, 56);
        d.setBounds(0, 0, size, size);
        b.setCompoundDrawables(d, null, null, null);
        return b;
    }

    /** A filled circle with one letter in the middle. */
    static final class LetterCircle extends android.graphics.drawable.Drawable {
        private final String letter;
        private final android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint text = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        LetterCircle(String letter, int bg, int fg) {
            this.letter = letter;
            fill.setColor(bg);
            text.setColor(fg);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextAlign(android.graphics.Paint.Align.CENTER);
        }

        @Override public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), rad = Math.min(b.width(), b.height()) / 2f;
            canvas.drawCircle(cx, cy, rad, fill);
            text.setTextSize(rad * 1.1f);
            android.graphics.Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, text);
        }
        @Override public void setAlpha(int a) { fill.setAlpha(a); text.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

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
        b.setBackground(buttonShape(c, bg));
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
