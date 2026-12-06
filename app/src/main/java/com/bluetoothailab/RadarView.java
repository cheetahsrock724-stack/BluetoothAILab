package com.bluetoothailab;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** A live radar sweep: rings, crosshair, rotating gradient beam and deterministic contact blips. */
final class RadarView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final int[] sweepColors = {0x0022d3ee, 0x5522d3ee, 0x0022d3ee};
    private final float[] sweepPositions = {0f, .12f, .72f};
    private SweepGradient sweepShader;
    private ValueAnimator animator;
    private float angle;
    private boolean scanning;
    private int contacts;

    RadarView(Context context) {
        super(context);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Ui.dp(context, 1));
        ring.setColor(Ui.STROKE);
        sweep.setStyle(Paint.Style.FILL);
        blip.setStyle(Paint.Style.FILL);
        core.setStyle(Paint.Style.FILL);
        core.setColor(Ui.ACCENT);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    void setScanning(boolean scanning) {
        this.scanning = scanning;
        if (scanning && animator == null) start();
        if (!scanning && animator != null) {
            animator.cancel();
            animator = null;
            angle = 0;
            invalidate();
        }
    }

    void setContacts(int contacts) {
        this.contacts = Math.max(0, contacts);
        invalidate();
    }

    private void start() {
        animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(scanning ? 2600 : 5200);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            angle = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (scanning && animator == null) start();
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        sweepShader = new SweepGradient(w / 2f, h / 2f, sweepColors, sweepPositions);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float radius = Math.min(w, h) * .42f;
        bounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        ring.setColor(scanning ? (Ui.ACCENT & 0x33ffffff) : Ui.STROKE);
        for (int i = 1; i <= 4; i++) {
            canvas.drawCircle(cx, cy, radius * i / 4f, ring);
        }
        canvas.drawLine(cx - radius, cy, cx + radius, cy, ring);
        canvas.drawLine(cx, cy - radius, cx, cy + radius, ring);
        if (scanning) {
            sweep.setShader(sweepShader);
            canvas.save();
            canvas.rotate(angle, cx, cy);
            canvas.drawCircle(cx, cy, radius, sweep);
            canvas.restore();
            sweep.setShader(null);
        }
        int shown = Math.min(contacts, 7);
        for (int i = 0; i < shown; i++) {
            double a = Math.PI * 2 * i / Math.max(1, shown) + .7;
            float d = radius * (.3f + .13f * (i % 4));
            float x = cx + (float) Math.cos(a) * d;
            float y = cy + (float) Math.sin(a) * d;
            blip.setColor(i == 0 ? Ui.OK : Ui.ACCENT);
            blip.setAlpha(scanning ? 230 : 110);
            canvas.drawCircle(x, y, Ui.dp(getContext(), i == 0 ? 3f : 2f), blip);
            blip.setAlpha(scanning ? 60 : 30);
            canvas.drawCircle(x, y, Ui.dp(getContext(), 7), blip);
        }
        canvas.drawCircle(cx, cy, Ui.dp(getContext(), 3), core);
    }
}
