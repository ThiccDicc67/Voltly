package com.antigem.voltly;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** The signature 270° gauge with gradient arc, tick halo and a live pulse while charging. */
public class BatteryGaugeView extends View {
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float target = 0f, shown = 0f;
    private boolean charging = false;
    private boolean hasValue = false;
    private ValueAnimator animator;
    private static final float START = 135f, SWEEP = 270f;

    public BatteryGaugeView(Context c, Palette p) {
        super(c);
        this.p = p;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setValue(int percent, boolean charging) {
        float v = Math.max(0f, Math.min(100f, percent));
        this.charging = charging;
        boolean valueChanged = Math.abs(v - target) > 0.01f;
        target = v;
        if (!hasValue) {
            hasValue = true;
            shown = v;
            invalidate();
            return;
        }
        if (valueChanged) {
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(shown, v);
            animator.setDuration(650);
            animator.setInterpolator(new DecelerateInterpolator(1.6f));
            animator.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            animator.start();
        } else {
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;
        float radius = size / 2f - Ui.dp(getContext(), 23f);
        float stroke = Ui.dp(getContext(), 13f);
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);

        // Arc track
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        paint.setColor(p.dark ? 0xFF1B2838 : 0xFFE6EDF5);
        canvas.drawArc(oval, START, SWEEP, false, paint);

        // Tick halo around the arc
        paint.setStyle(Paint.Style.FILL);
        float tickR = radius + stroke / 2f + Ui.dp(getContext(), 8f);
        int ticks = 45;
        float fraction = shown / 100f;
        for (int i = 0; i < ticks; i++) {
            float f = i / (float) (ticks - 1);
            double a = Math.toRadians(START + SWEEP * f);
            float x = cx + (float) Math.cos(a) * tickR;
            float y = cy + (float) Math.sin(a) * tickR;
            if (f <= fraction + 0.001f) {
                paint.setColor(Ui.blend(p.arcStart, p.arcEnd, f));
                paint.setAlpha(210);
                canvas.drawCircle(x, y, Ui.dp(getContext(), 1.6f), paint);
            } else {
                paint.setColor(p.stroke);
                paint.setAlpha(230);
                canvas.drawCircle(x, y, Ui.dp(getContext(), 1.35f), paint);
            }
        }

        if (shown > 0.05f) {
            float sweep = SWEEP * fraction;
            Matrix m = new Matrix();
            m.setRotate(START, cx, cy);

            // Soft glow behind the progress arc
            SweepGradient glow = new SweepGradient(cx, cy,
                    new int[]{Ui.alpha(p.arcStart, 42), Ui.alpha(p.arcEnd, 54), Ui.alpha(p.arcEnd, 54), Ui.alpha(p.arcStart, 0)},
                    new float[]{0f, 0.74f, 0.99f, 1f});
            glow.setLocalMatrix(m);
            paint.setShader(glow);
            paint.setStrokeWidth(stroke * 2.15f);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawArc(oval, START, sweep, false, paint);

            // Main gradient arc
            SweepGradient sg = new SweepGradient(cx, cy,
                    new int[]{p.arcStart, p.arcEnd, p.arcEnd, p.arcStart},
                    new float[]{0f, 0.74f, 0.99f, 1f});
            sg.setLocalMatrix(m);
            paint.setShader(sg);
            paint.setStrokeWidth(stroke);
            canvas.drawArc(oval, START, sweep, false, paint);
            paint.setShader(null);

            // Live charging pulse at the end of the arc
            if (charging) {
                double a = Math.toRadians(START + sweep);
                float ex = cx + (float) Math.cos(a) * radius;
                float ey = cy + (float) Math.sin(a) * radius;
                float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 420.0));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.alpha(p.arcEnd, Math.round(45 + 55 * pulse)));
                canvas.drawCircle(ex, ey, Ui.dp(getContext(), 8f + 3f * pulse), paint);
                paint.setColor(p.arcEnd);
                canvas.drawCircle(ex, ey, Ui.dp(getContext(), 3.4f), paint);
                postInvalidateDelayed(60L);
            }
        }
    }
}