package com.antigem.voltly;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Circular health score ring with the score painted in the middle. */
public class ScoreRingView extends View {
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float target = 0f, shown = 0f;
    private boolean hasValue = false;
    private ValueAnimator animator;

    public ScoreRingView(Context c, Palette p) {
        super(c);
        this.p = p;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        Typeface bold = Ui.font(c, 800);
        textPaint.setTypeface(bold);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 42f, getResources().getDisplayMetrics()));
        subPaint.setTypeface(Ui.font(c, 700));
        subPaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, getResources().getDisplayMetrics()));
        subPaint.setLetterSpacing(0.08f);
    }

    public void setScore(int score, boolean animate) {
        float v = Math.max(0f, Math.min(100f, score));
        target = v;
        if (!hasValue || !animate) {
            hasValue = true;
            shown = v;
            invalidate();
            return;
        }
        if (Math.abs(shown - v) < 0.5f) return;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(shown, v);
        animator.setDuration(750);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        animator.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;
        float stroke = Ui.dp(getContext(), 11f);
        float radius = size / 2f - stroke;
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        paint.setColor(p.dark ? 0xFF1B2838 : 0xFFE6EDF5);
        canvas.drawCircle(cx, cy, radius, paint);

        int c1 = p.arcStart, c2 = p.arcEnd;
        if (target < 60f) { c1 = p.danger; c2 = Ui.blend(p.danger, p.warning, 0.5f); }
        else if (target < 78f) { c1 = p.warning; c2 = Ui.blend(p.warning, p.arcStart, 0.35f); }

        if (shown > 0.2f) {
            Matrix m = new Matrix();
            m.setRotate(-90, cx, cy);
            SweepGradient glow = new SweepGradient(cx, cy,
                    new int[]{Ui.alpha(c1, 40), Ui.alpha(c2, 46), Ui.alpha(c1, 40)}, null);
            glow.setLocalMatrix(m);
            paint.setShader(glow);
            paint.setStrokeWidth(stroke * 2.1f);
            canvas.drawArc(oval, -90, 360f * shown / 100f, false, paint);

            SweepGradient sg = new SweepGradient(cx, cy, new int[]{c1, c2, c1}, new float[]{0f, 0.5f, 1f});
            sg.setLocalMatrix(m);
            paint.setShader(sg);
            paint.setStrokeWidth(stroke);
            canvas.drawArc(oval, -90, 360f * shown / 100f, false, paint);
            paint.setShader(null);
        }

        String score = String.valueOf(Math.round(shown));
        textPaint.setColor(p.text);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) / 2f - Ui.dp(getContext(), 4f);
        canvas.drawText(score, cx, baseline, textPaint);
        subPaint.setColor(p.muted);
        canvas.drawText("OUT OF 100", cx, baseline + Ui.dp(getContext(), 20f), subPaint);
    }
}