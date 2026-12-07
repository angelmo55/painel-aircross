package br.com.garagemts7;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import java.util.Locale;

final class SpeedometerView extends View {
    private static final int MAX = 220;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF(-46, -46, 46, 46);
    private final int accent;
    private final int ink;
    private final int muted;
    private final float displayScale;
    private int speed = -1;
    private String reading = "—";

    SpeedometerView(Context context, int accent, int ink, int muted, float displayScale) {
        super(context);
        this.accent = accent;
        this.ink = ink;
        this.muted = muted;
        this.displayScale = displayScale;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("Velocidade indisponível");
    }

    void update(Double kmh) {
        int next = kmh == null || !Double.isFinite(kmh) || kmh < 0 ? -1 : (int) Math.round(kmh);
        if (next == speed) return;
        speed = next;
        reading = next < 0 ? "—" : String.format(Locale.ROOT, "%d", next);
        setContentDescription(next < 0 ? "Velocidade indisponível" : reading + " km/h");
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 108f, getHeight() / 116f);
        if (scale <= 0) return;
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(scale, scale);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.5f);
        paint.setColor((accent & 0x00ffffff) | 0x47000000);
        canvas.drawArc(arc, 145, 250, false, paint);
        if (speed > 0) {
            paint.setColor(accent);
            canvas.drawArc(arc, 145, 250f * Math.min(speed, MAX) / MAX, false, paint);
        }
        for (int tick = 0; tick <= 22; tick++) {
            double angle = Math.toRadians(145 + 250f * tick / 22);
            float x = (float) Math.cos(angle);
            float y = (float) Math.sin(angle);
            boolean major = tick % 2 == 0;
            paint.setColor(major ? ink : muted);
            paint.setStrokeWidth(major ? 1.25f : .65f);
            float inner = major ? 35 : 38;
            canvas.drawLine(x * inner, y * inner, x * 41, y * 41, paint);
        }
        if (speed >= 0) {
            double angle = Math.toRadians(145 + 250f * Math.min(speed, MAX) / MAX);
            float x = (float) Math.cos(angle);
            float y = (float) Math.sin(angle);
            paint.setColor(accent);
            paint.setStrokeWidth(1.8f);
            canvas.drawLine(22 * x, 22 * y, 33 * x, 33 * y, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(Math.min(reading.length() <= 2 ? 39 : 32, (reading.length() <= 2 ? 29 : 23) * displayScale));
        paint.setColor(ink);
        canvas.drawText(reading, 0, 11, paint);
        paint.setTextSize(8 * displayScale);
        paint.setColor(muted);
        canvas.drawText("km/h", 0, 25, paint);
        canvas.restore();
    }
}

