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
import java.util.Locale;

/** Battery level history with a charging-band overlay, gradient fill and axis labels. */
public class HistoryChartView extends View {
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private List<HistoryStore.Sample> samples = new ArrayList<>();
    private long startMs = 0, endMs = 1;
    private String[] labels = {"", "", ""};

    public HistoryChartView(Context c, Palette p) {
        super(c);
        this.p = p;
        text.setTypeface(Ui.font(c, 600));
        text.setTextSize(Ui.dp(c, 9.5f));
    }

    public void setData(List<HistoryStore.Sample> data, long start, long end, String[] xLabels) {
        samples = data == null ? new ArrayList<>() : new ArrayList<>(data);
        startMs = start;
        endMs = Math.max(start + 1, end);
        if (xLabels != null && xLabels.length >= 3) labels = xLabels;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float left = Ui.dp(getContext(), 36f), right = w - Ui.dp(getContext(), 8f);
        float top = Ui.dp(getContext(), 14f), bottom = h - Ui.dp(getContext(), 26f);
        float plotW = right - left, plotH = bottom - top;

        // Y range from data, padded and snapped to 5%.
        int yMin = 0, yMax = 100;
        if (!samples.isEmpty()) {
            int lo = 100, hi = 0;
            for (HistoryStore.Sample s : samples) { lo = Math.min(lo, s.level); hi = Math.max(hi, s.level); }
            yMin = Math.max(0, (int) Math.floor((lo - 7) / 5.0) * 5);
            yMax = Math.min(100, (int) Math.ceil((hi + 7) / 5.0) * 5);
            if (yMax - yMin < 15) {
                yMax = Math.min(100, yMin + 15);
                if (yMax - yMin < 15) yMin = Math.max(0, yMax - 15);
            }
        }

        // Horizontal grid + y labels.
        for (int i = 0; i < 4; i++) {
            float y = top + plotH * i / 3f;
            int val = Math.round(yMax - (yMax - yMin) * i / 3f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1f));
            paint.setColor(i == 3 ? (p.dark ? p.stroke : 0xFFDCE5EF) : (p.dark ? p.strokeSoft : 0xFFEAF0F6));
            canvas.drawLine(left, y, right, y, paint);
            text.setColor(p.faint);
            text.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(val + "%", left - Ui.dp(getContext(), 7f), y + Ui.dp(getContext(), 3.4f), text);
        }

        // X labels.
        text.setColor(p.faint);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(labels[0], left, h - Ui.dp(getContext(), 4f), text);
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(labels[1], left + plotW / 2f, h - Ui.dp(getContext(), 4f), text);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(labels[2], right, h - Ui.dp(getContext(), 4f), text);

        if (samples.isEmpty()) return;

        // Charging bands behind the line.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.alpha(p.arcEnd, p.dark ? 26 : 30));
        int n = samples.size();
        int i = 0;
        while (i < n) {
            if (!samples.get(i).charging()) { i++; continue; }
            int j = i;
            while (j + 1 < n && samples.get(j + 1).charging()) j++;
            float x1 = xOf(samples.get(i).ts, left, plotW);
            float step = (plotW / Math.max(1, n - 1));
            float x2 = j + 1 < n ? xOf(samples.get(j + 1).ts, left, plotW) : Math.min(right, xOf(samples.get(j).ts, left, plotW) + step);
            if (x2 - x1 < Ui.dp(getContext(), 4f)) x2 = Math.min(right, x1 + Ui.dp(getContext(), 6f));
            rect.set(Math.max(left, x1), top + plotH * 0.04f, Math.min(right, x2), bottom);
            canvas.drawRoundRect(rect, Ui.dp(getContext(), 5f), Ui.dp(getContext(), 5f), paint);
            i = j + 1;
        }

        // Build the smooth line path.
        Path line = new Path();
        float firstX = xOf(samples.get(0).ts, left, plotW), firstY = yOf(samples.get(0).level, top, plotH, yMin, yMax);
        line.moveTo(firstX, firstY);
        for (int k = 0; k < n - 1; k++) {
            float x0 = xOf(samples.get(k).ts, left, plotW), y0 = yOf(samples.get(k).level, top, plotH, yMin, yMax);
            float x1 = xOf(samples.get(k + 1).ts, left, plotW), y1 = yOf(samples.get(k + 1).level, top, plotH, yMin, yMax);
            float mid = (x0 + x1) / 2f;
            line.cubicTo(mid, y0, mid, y1, x1, y1);
        }
        float lastX = xOf(samples.get(n - 1).ts, left, plotW), lastY = yOf(samples.get(n - 1).level, top, plotH, yMin, yMax);

        Path fill = new Path(line);
        fill.lineTo(lastX, bottom);
        fill.lineTo(firstX, bottom);
        fill.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, bottom,
                Ui.alpha(p.arcStart, p.dark ? 86 : 70), Ui.alpha(p.arcStart, 0), Shader.TileMode.CLAMP));
        canvas.drawPath(fill, paint);

        paint.setShader(new LinearGradient(left, top, right, top, p.arcStart, p.arcEnd, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 2.5f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(line, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.alpha(p.arcEnd, 60));
        canvas.drawCircle(lastX, lastY, Ui.dp(getContext(), 7f), paint);
        paint.setColor(p.arcEnd);
        canvas.drawCircle(lastX, lastY, Ui.dp(getContext(), 3.3f), paint);
    }

    private float xOf(long ts, float left, float plotW) {
        float f = (ts - startMs) / (float) (endMs - startMs);
        return left + Math.max(0f, Math.min(1f, f)) * plotW;
    }

    private float yOf(int level, float top, float plotH, int yMin, int yMax) {
        return top + (1f - (level - yMin) / (float) (yMax - yMin)) * plotH;
    }
}