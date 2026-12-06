package com.bluetoothailab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small vector icons drawn with strokes, so the UI never depends on emoji glyphs. */
final class LabIcon extends View {

    static final int DASHBOARD = 0;
    static final int SCANNER = 1;
    static final int DEVICES = 2;
    static final int SETTINGS = 3;
    static final int SHIELD = 4;
    static final int TERMINAL = 5;
    static final int CHIP = 6;
    static final int BLUETOOTH = 7;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private int type;
    private int color;

    LabIcon(Context context) {
        this(context, DEVICES, Ui.MUTED);
    }

    LabIcon(Context context, int type, int color) {
        super(context);
        this.type = type;
        this.color = color;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    void setType(int type) {
        this.type = type;
        invalidate();
    }

    void setColor(int color) {
        this.color = color;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float s = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(1.5f, s * 0.085f));
        paint.setStyle(Paint.Style.STROKE);
        float r = s * 0.34f;
        switch (type) {
            case DASHBOARD: {
                float gap = s * 0.09f;
                float cell = (r * 2 - gap) / 2f;
                float left = cx - r, top = cy - r;
                rect.set(left, top, left + cell, top + cell);
                canvas.drawRoundRect(rect, s * .06f, s * .06f, paint);
                rect.set(left + cell + gap, top, left + r * 2, top + cell);
                canvas.drawRoundRect(rect, s * .06f, s * .06f, paint);
                rect.set(left, top + cell + gap, left + cell, top + r * 2);
                canvas.drawRoundRect(rect, s * .06f, s * .06f, paint);
                rect.set(left + cell + gap, top + cell + gap, left + r * 2, top + r * 2);
                canvas.drawRoundRect(rect, s * .06f, s * .06f, paint);
                break;
            }
            case SCANNER: {
                for (int i = 1; i <= 3; i++) {
                    canvas.drawCircle(cx, cy, r * i / 3f, paint);
                }
                path.reset();
                path.moveTo(cx, cy);
                path.lineTo(cx + r, cy);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
                canvas.drawCircle(cx, cy, s * .055f, paint);
                break;
            }
            case SETTINGS: {
                for (int i = -1; i <= 1; i++) {
                    float y = cy + i * r * .62f;
                    canvas.drawLine(cx - r, y, cx + r, y, paint);
                    float knob = cx + (i == 0 ? r * .34f : i < 0 ? -r * .38f : r * .02f);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(knob, y, s * .075f, paint);
                    paint.setStyle(Paint.Style.STROKE);
                }
                break;
            }
            case SHIELD: {
                path.reset();
                path.moveTo(cx, cy - r);
                path.lineTo(cx + r * .86f, cy - r * .52f);
                path.lineTo(cx + r * .7f, cy + r * .45f);
                path.lineTo(cx, cy + r);
                path.lineTo(cx - r * .7f, cy + r * .45f);
                path.lineTo(cx - r * .86f, cy - r * .52f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawLine(cx, cy - r * .18f, cx, cy + r * .42f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy - r * .45f, s * .045f, paint);
                break;
            }
            case TERMINAL: {
                rect.set(cx - r, cy - r * .78f, cx + r, cy + r * .78f);
                canvas.drawRoundRect(rect, s * .06f, s * .06f, paint);
                path.reset();
                path.moveTo(cx - r * .55f, cy - r * .25f);
                path.lineTo(cx - r * .2f, cy);
                path.lineTo(cx - r * .55f, cy + r * .25f);
                canvas.drawPath(path, paint);
                canvas.drawLine(cx + r * .02f, cy + r * .3f, cx + r * .5f, cy + r * .3f, paint);
                break;
            }
            case CHIP: {
                rect.set(cx - r * .72f, cy - r * .72f, cx + r * .72f, cy + r * .72f);
                canvas.drawRoundRect(rect, s * .05f, s * .05f, paint);
                rect.set(cx - r * .3f, cy - r * .3f, cx + r * .3f, cy + r * .3f);
                canvas.drawRoundRect(rect, s * .03f, s * .03f, paint);
                for (int i = -1; i <= 1; i++) {
                    float offset = i * r * .42f;
                    canvas.drawLine(cx + offset, cy - r, cx + offset, cy - r * .72f, paint);
                    canvas.drawLine(cx + offset, cy + r * .72f, cx + offset, cy + r, paint);
                    canvas.drawLine(cx - r, cy + offset, cx - r * .72f, cy + offset, paint);
                    canvas.drawLine(cx + r * .72f, cy + offset, cx + r, cy + offset, paint);
                }
                break;
            }
            case BLUETOOTH:
            case DEVICES:
            default: {
                canvas.drawLine(cx, cy - r, cx, cy + r, paint);
                path.reset();
                path.moveTo(cx, cy - r);
                path.lineTo(cx + r * .62f, cy - r * .44f);
                path.lineTo(cx - r * .5f, cy + r * .34f);
                path.moveTo(cx, cy + r);
                path.lineTo(cx + r * .62f, cy + r * .44f);
                path.lineTo(cx - r * .5f, cy - r * .34f);
                canvas.drawPath(path, paint);
                break;
            }
        }
        paint.setStyle(Paint.Style.STROKE);
    }
}
