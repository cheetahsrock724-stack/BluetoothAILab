package com.bluetoothailab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.Button;

import java.util.ArrayList;
import java.util.List;

/**
 * A flat instrument button. It paints its own background and label, centred over up to two lines.
 * The explicit draw keeps previews and devices identical and avoids a platform text-draw quirk in
 * the JVM renderer; touch, focus and ripple state still come from the normal View implementation.
 */
final class LabButton extends Button {

    private final TextPaint labelPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);

    LabButton(Context context) {
        super(context);
        setAllCaps(false);
        setGravity(android.view.Gravity.CENTER);
        setWillNotDraw(false);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postInvalidateOnAnimation();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        Drawable background = getBackground();
        if (background != null) {
            background.setBounds(0, 0, getWidth(), getHeight());
            canvas.save();
            background.draw(canvas);
            canvas.restore();
        }
        String text = getText() == null ? "" : getText().toString();
        if (text.isEmpty()) return;
        TextPaint paint = labelPaint;
        paint.setColor(getCurrentTextColor());
        paint.setAlpha(Color.alpha(getCurrentTextColor()));
        paint.setTextSize(getTextSize());
        paint.setTypeface(getTypeface());
        paint.setLetterSpacing(getLetterSpacing());
        float available = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (available <= 0) return;
        List<String> lines = wrap(text, paint, available);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float lineHeight = metrics.descent - metrics.ascent;
        float y = (getHeight() - lineHeight * lines.size()) / 2f - metrics.ascent;
        for (String line : lines) {
            float x = (getWidth() - paint.measureText(line)) / 2f;
            canvas.drawText(line, x, y, paint);
            y += lineHeight;
        }
    }

    private List<String> wrap(String text, Paint paint, float maxWidth) {
        List<String> lines = new ArrayList<>();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && paint.measureText(candidate) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(word);
                if (lines.size() == 1) break;
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (lines.size() < 2 && line.length() > 0) lines.add(line.toString());
        if (lines.isEmpty()) lines.add(text);
        List<String> fitted = new ArrayList<>();
        for (String value : lines) {
            CharSequence ellipsized = TextUtils.ellipsize(value, new TextPaint(paint), maxWidth,
                    TextUtils.TruncateAt.END);
            fitted.add(ellipsized.toString());
        }
        return fitted;
    }
}
