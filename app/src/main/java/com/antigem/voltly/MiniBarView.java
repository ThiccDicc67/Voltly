package com.antigem.voltly;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Tiny rounded progress bar used for health factors and habit meters. */
public class MiniBarView extends View {
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress = 0f;
    private int fillColor;

    public MiniBarView(Context c, Palette p) {
        super(c);
        this.p = p;
        this.fillColor = p.arcStart;
    }

    public void setProgress(float value, int color) {
        this.progress = Math.max(0f, Math.min(1f, value));
        this.fillColor = color;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight(), cy = h / 2f;
        float r = h / 2f;
        paint.setColor(p.dark ? 0xFF1D2A3A : 0xFFE6EDF5);
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, r, r, paint);
        if (progress > 0.005f) {
            paint.setColor(fillColor);
            rect.set(0, 0, Math.max(h, w * progress), h);
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}