package com.bluetoothailab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Four-bar RSSI meter, green when strong, cyan when usable, coral when weak. */
final class SignalBars extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int rssi;

    SignalBars(Context context) {
        super(context);
        paint.setStyle(Paint.Style.FILL);
    }

    void setRssi(int rssi) {
        this.rssi = rssi;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int active = rssi == 0 ? 0 : rssi >= -55 ? 4 : rssi >= -67 ? 3 : rssi >= -79 ? 2 : 1;
        int tone = rssi == 0 ? Ui.MUTED : rssi >= -60 ? Ui.OK : rssi >= -80 ? Ui.ACCENT : Ui.MAGENTA;
        float w = getWidth(), h = getHeight();
        float barW = Math.max(2f, (w - Ui.dp(getContext(), 9)) / 4f);
        float gap = Ui.dp(getContext(), 3);
        for (int i = 0; i < 4; i++) {
            float left = i * (barW + gap);
            float barH = h * (0.34f + i * 0.22f);
            rect.set(left, h - barH, left + barW, h);
            paint.setColor(i < active ? tone : Ui.STROKE);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }
}
