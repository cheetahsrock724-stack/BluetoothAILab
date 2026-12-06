package com.bluetoothailab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TypefaceSpan;
import android.widget.TextView;

/**
 * Shared visual language for the lab: near-black canvas, charcoal instrument panels, cyan and
 * electric-blue accents, restrained corners and thin strokes. Programmatic like the rest of the app.
 */
final class Ui {

    static final int BG = 0xff080b10;
    static final int BG_ALT = 0xff0a0f15;
    static final int SURFACE = 0xff0e141b;
    static final int RAISED = 0xff131c25;
    static final int STROKE = 0xff1d2a36;
    static final int TEXT = 0xffe9f2f6;
    static final int MUTED = 0xff7f93a3;
    static final int ACCENT = 0xff22d3ee;
    static final int BLUE = 0xff3b82f6;
    static final int MAGENTA = 0xfffb7185;
    static final int OK = 0xff34d399;
    static final int WARN = 0xfffbbf24;

    static final Typeface TITLE = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface MONO = Typeface.MONOSPACE;

    private Ui() {
    }

    static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + .5f);
    }

    /** Flat near-black canvas; no decorative gradient behind the instruments. */
    static GradientDrawable backdrop(Context context) {
        return rounded(BG, 0, 0, 0);
    }

    static GradientDrawable rounded(int fill, int radiusPx, int strokePx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            d.setStroke(strokePx, strokeColor);
        }
        return d;
    }

    /** Instrument panel with a thin machined edge. */
    static GradientDrawable card(Context context) {
        return rounded(SURFACE, dp(context, 10), Math.max(1, dp(context, 1)), STROKE);
    }

    static GradientDrawable raised(Context context) {
        return rounded(RAISED, dp(context, 10), Math.max(1, dp(context, 1)), STROKE);
    }

    static RippleDrawable cardTappable(Context context) {
        return ripple(context, SURFACE, dp(context, 10), STROKE);
    }

    /** A cyan edge for the selected instrument, not a filled block. */
    static GradientDrawable selectedCard(Context context) {
        return rounded(SURFACE, dp(context, 10), Math.max(1, dp(context, 1)), ACCENT & 0x99ffffff);
    }

    static GradientDrawable iconTile(Context context, int color) {
        return rounded(RAISED, dp(context, 8), Math.max(1, dp(context, 1)),
                (color & 0x00ffffff) | 0x55000000);
    }

    static RippleDrawable button(Context context) {
        return ripple(context, RAISED, dp(context, 8), STROKE);
    }

    /** One filled action per surface, in electric cyan. */
    static RippleDrawable filledButton(Context context) {
        return ripple(context, ACCENT, dp(context, 8), 0x00000000);
    }

    static RippleDrawable blueButton(Context context) {
        return ripple(context, BLUE, dp(context, 8), 0x00000000);
    }

    static RippleDrawable ripple(Context context, int fill, int radiusPx, int strokeColor) {
        return new RippleDrawable(ColorStateList.valueOf((ACCENT & 0x00ffffff) | 0x33000000),
                rounded(fill, radiusPx, strokeColor == 0 ? 0 : Math.max(1, dp(context, 1)), strokeColor), null);
    }

    /** Compact status chip: 10% wash and a 40% edge of the same hue. */
    static GradientDrawable chip(int color, int radiusPx) {
        int base = color & 0x00ffffff;
        return rounded(base | 0x1a000000, radiusPx, 1, base | 0x66000000);
    }

    /** A transparent-to-surface fade, marking the edge of a horizontally scrollable row. */
    static GradientDrawable edgeFade(int color) {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {color & 0x00ffffff, color});
    }

    static GradientDrawable outline(Context context, int strokeColor) {
        return rounded(SURFACE, dp(context, 10), Math.max(1, dp(context, 1)), strokeColor);
    }

    static TextView label(Context context, String text, int color, float size, float letterSpacing,
            boolean medium) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(Math.max(10f, size));
        t.setTextColor(color);
        t.setLetterSpacing(letterSpacing);
        t.setTypeface(medium ? TITLE : Typeface.create("sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** The same text with every address, UUID and hex run switched to the monospace face. */
    static CharSequence mono(String text) {
        SpannableString styled = new SpannableString(text);
        int[] ranges = MonoText.ranges(text);
        for (int i = 0; i < ranges.length; i += 2) {
            styled.setSpan(new TypefaceSpan("monospace"), ranges[i], ranges[i + 1],
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return styled;
    }
}
