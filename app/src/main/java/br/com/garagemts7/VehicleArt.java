package br.com.garagemts7;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

final class VehicleArt extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int accent;
    private final int bodyStyle;

    VehicleArt(Context context, int accent, int bodyStyle) {
        super(context);
        this.accent = accent;
        this.bodyStyle = bodyStyle;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 310f, getHeight() / 125f);
        canvas.save();
        canvas.translate((getWidth() - 310 * scale) / 2, (getHeight() - 125 * scale) / 2);
        canvas.scale(scale, scale);

        paint.setStrokeWidth(1);
        paint.setColor(0xff293b56);
        for (int i = 0; i < 4; i++) canvas.drawLine(8 + i * 8, 92 + 8 * i, 302 - i * 8, 92 + 8 * i, paint);
        paint.setColor(0xff0b1321);
        canvas.drawOval(21, 91, 291, 113, paint);

        int roof = bodyStyle == 2 ? 26 : 34;
        int rear = bodyStyle == 0 ? 220 : 244;
        wheel(canvas, 79);
        wheel(canvas, 235);

        Path body = new Path();
        body.moveTo(28, 86);
        body.quadTo(26, 69, 44, 63);
        body.lineTo(94, 56);
        body.quadTo(123, roof, 153, roof);
        body.lineTo(192, roof);
        body.quadTo(213, roof, rear, 56);
        body.lineTo(267, 63);
        body.quadTo(283, 67, 283, 82);
        body.lineTo(279, 93);
        body.lineTo(257, 93);
        body.cubicTo(256, 65, 215, 64, 213, 93);
        body.lineTo(101, 93);
        body.cubicTo(100, 65, 59, 64, 57, 93);
        body.lineTo(37, 93);
        body.close();
        paint.setShader(new LinearGradient(0, roof, 0, 94, 0xff66809e, 0xff24344b, Shader.TileMode.CLAMP));
        canvas.drawPath(body, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f);
        paint.setColor(0xff8096b1);
        canvas.drawPath(body, paint);
        paint.setStyle(Paint.Style.FILL);

        polygon(canvas, 0xff142438, 105, 57, 130, roof + 8, 155, roof + 5, 162, 57);
        polygon(canvas, 0xff172a41, 168, 57, 164, roof + 5, 192, roof + 5, 204, roof + 11, rear - 7, 57);
        polygon(canvas, accent, 33, 73, 44, 66, 63, 64, 57, 70);
        polygon(canvas, 0xffef6472, 259, 64, 272, 67, 279, 73, 262, 71);
        paint.setColor(0xff95aac5);
        canvas.drawLine(165, 62, 165, 85, paint);
        canvas.drawLine(175, 65, 186, 65, paint);
        canvas.drawLine(114, 65, 125, 65, paint);
        canvas.restore();
    }

    private void wheel(Canvas canvas, int x) {
        paint.setColor(0xff101827);
        canvas.drawCircle(x, 92, 19, paint);
        paint.setColor(0xff7289a4);
        canvas.drawCircle(x, 92, 11, paint);
        paint.setColor(0xff25354b);
        for (int i = 0; i < 5; i++) {
            canvas.drawLine(x, 92, x + (float) Math.cos(i * 1.2566) * 10,
                    92 + (float) Math.sin(i * 1.2566) * 10, paint);
        }
        canvas.drawCircle(x, 92, 3, paint);
    }

    private void polygon(Canvas canvas, int color, float... coords) {
        Path path = new Path();
        path.moveTo(coords[0], coords[1]);
        for (int i = 2; i < coords.length; i += 2) path.lineTo(coords[i], coords[i + 1]);
        path.close();
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }
}
