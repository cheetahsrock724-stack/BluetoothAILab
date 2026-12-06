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
 * One visual language for every screen: a deep navy surface stack, one cyan accent, hairline
 * strokes, rounded cards, and letter-spaced micro-labels. Programmatic because the whole app is,
 * so the tokens live here instead of in XML styles the code never inflates.
 */
final class Ui {

    static final int BG = 0xff060a10;
    static final int BG_ALT = 0xff0a131b;
    static final int SURFACE = 0xff0d1721;
    static final int RAISED = 0xff122130;
    static final int STROKE = 0xff1e3142;
    static final int TEXT = 0xffe6f2f8;
    static final int MUTED = 0xff8ba3b4;
    static final int ACCENT = 0xff2ae2f2;
    static final int MAGENTA = 0xffff3d7f;
    static final int OK = 0xff3ee08c;

    static final Typeface TITLE = Typeface.create("sans-serif-medium", Typeface.BOLD);
    static final Typeface MONO = Typeface.MONOSPACE;

    private Ui() {
    }

    static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + .5f);
    }

    /** A hairline-tinted vertical gradient so the page has depth rather than a flat fill. */
    static GradientDrawable backdrop(Context context) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {BG, BG_ALT});
        return d;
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

    static GradientDrawable card(Context context) {
        return rounded(SURFACE, dp(context, 18), Math.max(1, dp(context, 1)), STROKE);
    }

    static RippleDrawable cardTappable(Context context) {
        return ripple(context, SURFACE, dp(context, 18), STROKE);
    }

    static RippleDrawable button(Context context) {
        return ripple(context, RAISED, dp(context, 14), STROKE);
    }

    /** The filled treatment for the one action a screen exists for, so it is not just another row. */
    static RippleDrawable filledButton(Context context) {
        return ripple(context, ACCENT, dp(context, 14), ACCENT);
    }

    static RippleDrawable ripple(Context context, int fill, int radiusPx, int strokeColor) {
        return new RippleDrawable(ColorStateList.valueOf((ACCENT & 0x00ffffff) | 0x33000000),
                rounded(fill, radiusPx, Math.max(1, dp(context, 1)), strokeColor), null);
    }

    /** A soft tinted chip: accent text on a 10% wash of the same colour with a 33% stroke. */
    static GradientDrawable chip(int color, int radiusPx) {
        int base = color & 0x00ffffff;
        return rounded(base | 0x1a000000, radiusPx, 1, base | 0x55000000);
    }

    /** A transparent-to-surface fade, marking the edge of a horizontally scrollable row. */
    static GradientDrawable edgeFade(int color) {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {color & 0x00ffffff, color});
    }

    static GradientDrawable outline(Context context, int strokeColor) {
        return rounded(SURFACE, dp(context, 20), Math.max(1, dp(context, 1)), strokeColor);
    }

    static TextView label(Context context, String text, int color, float size, float letterSpacing,
            boolean bold) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (letterSpacing != 0f) {
            t.setLetterSpacing(letterSpacing);
        }
        if (bold) {
            t.setTypeface(TITLE);
        }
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
