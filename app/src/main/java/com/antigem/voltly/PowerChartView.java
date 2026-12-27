package com.antigem.voltly;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Smooth real-time watts area chart for the dashboard. */
public class PowerChartView extends View {
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Float> values = new ArrayList<>();

    public PowerChartView(Context c, Palette p) {
        super(c);
        this.p = p;
    }

    public void setData(List<Float> data) {
        values.clear();
        if (data != null) values.addAll(data);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float left = Ui.dp(getContext(), 3f), right = w - Ui.dp(getContext(), 3f);
        float top = Ui.dp(getContext(), 14f), bottom = h - Ui.dp(getContext(), 8f);

        // Dashed grid lines
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 1f));
        paint.setColor(p.dark ? p.strokeSoft : 0xFFE8EEF5);
        for (int i = 0; i < 3; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(left, y, right, y, paint);
        }
        if (values.isEmpty()) return;

        float max = 0f;
        for (float v : values) max = Math.max(max, v);
        max = Math.max(max * 1.28f, 1f);
        int n = values.size();

        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? right : left + (right - left) * i / (n - 1f);
            ys[i] = bottom - Math.max(0f, values.get(i)) / max * (bottom - top);
        }

        Path line = new Path();
        if (n == 1) {
            line.moveTo(left, ys[0]);
            line.lineTo(xs[0], ys[0]);
        } else {
            line.moveTo(xs[0], ys[0]);
            for (int i = 0; i < n - 1; i++) {
                float mid = (xs[i] + xs[i + 1]) / 2f;
                line.cubicTo(mid, ys[i], mid, ys[i + 1], xs[i + 1], ys[i + 1]);
            }
        }

        Path fill = new Path(line);
        if (n == 1) fill.lineTo(left, bottom);
        else fill.lineTo(xs[n - 1], bottom);
        fill.lineTo(xs[0], bottom);
        fill.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, bottom,
                Ui.alpha(p.arcStart, p.dark ? 88 : 70), Ui.alpha(p.arcStart, 0), Shader.TileMode.CLAMP));
        canvas.drawPath(fill, paint);

        paint.setShader(new LinearGradient(left, 0, right, 0, p.arcStart, p.arcEnd, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 2.6f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(line, paint);

        // End marker
        float ex = xs[n - 1], ey = ys[n - 1];
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.alpha(p.arcEnd, 58));
        canvas.drawCircle(ex, ey, Ui.dp(getContext(), 7f), paint);
        paint.setColor(p.arcEnd);
        canvas.drawCircle(ex, ey, Ui.dp(getContext(), 3.2f), paint);
    }
}