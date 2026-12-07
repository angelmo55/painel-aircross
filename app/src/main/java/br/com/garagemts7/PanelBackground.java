package br.com.garagemts7;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

final class PanelBackground extends Drawable {
    static final String[] NAMES = {
            "Original", "Noite urbana", "Estrada", "Aurora", "Pôr do sol", "Fibra de carbono",
            "Estrada neon · animado", "Aurora viva · animado", "Órbita · animado", "Garagem neon · animado", "Garagem azul · animado", "Garagem dia"
    };
    private static final int[] TOP = {
            0xff09111e, 0xff0b132a, 0xff172847, 0xff184337, 0xff663850, 0xff202632,
            0xff162240, 0xff101e2c, 0xff171b3a, 0xff251832, 0xff071c2b, 0xffc1dfeb
    };
    private static final int[] BASE = {
            0xff09111e, 0xff181336, 0xff0a1424, 0xff14182e, 0xff241829, 0xff11141a,
            0xff101021, 0xff10142a, 0xff080f23, 0xff10172a, 0xff030c15, 0xff86bacf
    };
    private static final int FIRST_ANIMATED = 6;
    private static final float LOOP_MS = 16000;
    private static final double TAU = 2 * Math.PI;

    private final int style;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon = new Path();
    private final Runnable frame = this::invalidateSelf;
    private final RadialGradient glow = new RadialGradient(0, 0, 1, 0x70455fe8, 0x00455fe8, Shader.TileMode.CLAMP);
    private LinearGradient gradient;
    private boolean running;
    private long startedAt;

    PanelBackground(int style) {
        this.style = style >= 0 && style < NAMES.length ? style : 0;
    }

    boolean isAnimatedStyle() {
        return style >= FIRST_ANIMATED && style != 11;
    }

    void setRunning(boolean enabled) {
        boolean next = enabled && isAnimatedStyle();
        if (running == next) return;
        running = next;
        startedAt = SystemClock.uptimeMillis();
        if (!running) unscheduleSelf(frame);
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect rect) {
        gradient = new LinearGradient(0, rect.top, rect.width() * 0.65f, rect.bottom + 1,
                TOP[style], BASE[style], Shader.TileMode.CLAMP);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect rect = getBounds();
        if (rect.isEmpty()) return;
        canvas.save();
        canvas.clipRect(rect);
        paint.setShader(gradient);
        canvas.drawRect(rect, paint);
        paint.setShader(null);
        canvas.translate(rect.left, rect.top);
        canvas.scale(rect.width() / 1000f, rect.height() / 500f);

        long now = SystemClock.uptimeMillis();
        float phase = running ? (now - startedAt) % (long) LOOP_MS / LOOP_MS : 0.25f;
        switch (style) {
            case 2: grid(canvas, 0, 0x354b80bd); break;
            case 5: carbon(canvas); break;
            case 6: grid(canvas, phase * 4 % 1, 0x7853a7f7); break;
            case 7: aurora(canvas, phase); break;
            case 8: orbit(canvas, phase); break;
            case 9: garage(canvas, phase); break;
            case 10:
            case 11: blueRibbon(canvas, phase); break;
            default: break;
        }
        canvas.restore();

        if (running) {
            unscheduleSelf(frame);
            scheduleSelf(frame, now + 50);
        }
    }

    private void grid(Canvas canvas, float shift, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.35f);
        paint.setColor(color);
        float horizon = 235;
        for (int i = -5; i <= 5; i++) {
            canvas.drawLine(500, horizon, 500 + i * 180, 500, paint);
        }
        for (int i = 0; i < 7; i++) {
            float distance = (i + shift) / 6f;
            float y = horizon + (500 - horizon) * distance * distance;
            canvas.drawLine(0, y, 1000, y, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void carbon(Canvas canvas) {
        paint.setColor(0x248da4bf);
        paint.setStrokeWidth(1.5f);
        for (int x = -500; x < 1000; x += 12) {
            canvas.drawLine(x, 0, x + 500, 500, paint);
        }
    }

    private void aurora(Canvas canvas, float phase) {
        float sway = (float) Math.sin(phase * TAU) * 50;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 4; i++) {
            float y = 140 + i * 34;
            ribbon.rewind();
            ribbon.moveTo(-15, y + 110);
            ribbon.cubicTo(250, y - 175 + sway, 630, y + 175 - sway, 1020, y - 50);
            paint.setColor(i % 2 == 0 ? 0x6042d5b5 : 0x604881f1);
            paint.setStrokeWidth(19);
            canvas.drawPath(ribbon, paint);
            paint.setColor(i % 2 == 0 ? 0x7067edce : 0x705faeff);
            paint.setStrokeWidth(2);
            canvas.drawPath(ribbon, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void orbit(Canvas canvas, float phase) {
        float x = 500 + (float) Math.cos(phase * TAU) * 270;
        float y = 230 + (float) Math.sin(phase * TAU) * 100;
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(340, 230);
        paint.setShader(glow);
        canvas.drawCircle(0, 0, 1, paint);
        paint.setShader(null);
        canvas.restore();
        for (int i = 0; i < 38; i++) {
            float dotX = (i * 137 % 1000 + phase * 1000) % 1000;
            float dotY = 18 + i * 71 % 462;
            paint.setColor(i % 5 == 0 ? 0x9085bcff : 0x45568fda);
            canvas.drawCircle(dotX, dotY, i % 5 == 0 ? 2 : 1.35f, paint);
        }
    }

    private void garage(Canvas canvas, float phase) {
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = -2; i <= 9; i++) {
            float x = i * 140 + (phase * 4 % 1) * 140;
            paint.setColor(i % 2 == 0 ? 0x38ef588d : 0x325589ff);
            paint.setStrokeWidth(19);
            canvas.drawLine(x + 210, 0, x, 500, paint);
            paint.setColor(i % 2 == 0 ? 0x86ef588d : 0x705589ff);
            paint.setStrokeWidth(2);
            canvas.drawLine(x + 210, 0, x, 500, paint);
        }
    }

    private void blueRibbon(Canvas canvas, float phase) {
        float drift = 18 * (float) Math.sin(phase * TAU);
        ribbon.rewind();
        ribbon.moveTo(-40, 240 + drift);
        ribbon.cubicTo(200, 106 + drift, 382, 166 - drift, 544, 86 + drift);
        ribbon.cubicTo(647, 37 + drift, 670, -18, 765, -42);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 16; i > 0; i--) {
            paint.setColor(style == 11 ? 0x0a1b91c6 : 0x0d009ae5);
            paint.setStrokeWidth(i * 7);
            canvas.drawPath(ribbon, paint);
        }
        paint.setColor(style == 11 ? 0x7461c9e9 : 0xaa15c6ff);
        paint.setStrokeWidth(1.6f);
        canvas.drawPath(ribbon, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
