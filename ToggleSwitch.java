package com.antigem.voltly;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

/** A compact, fully custom pill switch so the UI looks identical on every OEM skin. */
public class ToggleSwitch extends View {
    public interface OnCheckedChangeListener { void onCheckedChanged(ToggleSwitch v, boolean isChecked); }

    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private boolean checked;
    private float anim = 0f;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;
    private CharSequence label;

    public ToggleSwitch(Context c, Palette p, boolean checked) {
        super(c);
        this.p = p;
        this.checked = checked;
        this.anim = checked ? 1f : 0f;
        setClickable(true);
        setFocusable(true);
        if (!p.dark) setLayerType(LAYER_TYPE_SOFTWARE, null);
        updateDescription();
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) { this.listener = l; }
    public boolean isChecked() { return checked; }

    public void setChecked(boolean value, boolean animate) {
        if (this.checked == value && (!animate || animator == null)) {
            this.checked = value;
            if (!animate) { anim = value ? 1f : 0f; invalidate(); }
            updateDescription();
            return;
        }
        this.checked = value;
        updateDescription();
        if (!animate) {
            if (animator != null) animator.cancel();
            anim = value ? 1f : 0f;
            invalidate();
            return;
        }
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(anim, value ? 1f : 0f);
        animator.setDuration(170);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> { anim = (float) a.getAnimatedValue(); invalidate(); });
        animator.start();
    }

    private String stateText() { return checked ? "On" : "Off"; }

    /** Callers can attach a persistent label; the spoken state is appended after it. */
    @Override public void setContentDescription(CharSequence contentDescription) {
        label = contentDescription;
        super.setContentDescription(buildDescription());
    }

    private CharSequence buildDescription() {
        if (label == null || label.length() == 0) return stateText();
        return label + ", " + stateText();
    }

    private void updateDescription() {
        super.setContentDescription(buildDescription());
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 50), widthMeasureSpec),
                resolveSize(Ui.dp(getContext(), 30), heightMeasureSpec));
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
        info.setClassName("android.widget.Switch");
    }

    @Override public boolean performClick() {
        if (!isEnabled()) return false;
        boolean next = !checked;
        setChecked(next, true);
        if (listener != null) listener.onCheckedChanged(this, next);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        track.set(0, 0, w, h);
        float r = h / 2f;
        float t = anim;
        int trackColor = Ui.blend(p.dark ? p.surface2 : 0xFFE3EAF2, p.accent, t);
        int strokeColor = Ui.blend(p.stroke, p.accent, t);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        canvas.drawRoundRect(track, r, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.2f));
        paint.setColor(strokeColor);
        canvas.drawRoundRect(track, r, r, paint);
        float pad = Ui.dp(getContext(), 3f);
        float thumbR = r - pad;
        float cx = r + t * (w - 2f * r);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.blend(p.dark ? 0xFFB8C5D5 : 0xFFFFFFFF, p.onAccent, t));
        if (!p.dark) {
            paint.setShadowLayer(Ui.dp(getContext(), 1.5f), 0, Ui.dp(getContext(), 0.5f), 0x33000000);
        }
        canvas.drawCircle(cx, h / 2f, thumbR, paint);
        paint.clearShadowLayer();
        if (t > 0.5f) {
            // tiny check mark on the thumb
            paint.setColor(Ui.alpha(p.accent, Math.round(255 * (t - 0.5f) * 2f)));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1.8f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            float s = thumbR * 0.48f;
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(cx - s, h / 2f + 0.5f);
            path.lineTo(cx - s * 0.15f, h / 2f + s * 0.72f);
            path.lineTo(cx + s, h / 2f - s * 0.62f);
            canvas.drawPath(path, paint);
        }
    }
}