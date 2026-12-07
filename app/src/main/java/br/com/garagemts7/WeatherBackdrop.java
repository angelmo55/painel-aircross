package br.com.garagemts7;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

final class WeatherBackdrop extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int symbol;
    private boolean day;
    private LinearGradient sky;

    WeatherBackdrop(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void update(int icon, boolean daytime) {
        if (symbol == icon && day == daytime) return;
        symbol = icon;
        day = daytime;
        prepareSky();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        prepareSky();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) invalidate();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) invalidate();
    }

    private void prepareSky() {
        int tint;
        if (symbol == R.drawable.ic_weather_sun) tint = day ? 0x55ffc575 : 0x48397eb8;
        else if (symbol == R.drawable.ic_weather_rain) tint = 0x6973a6c9;
        else if (symbol == R.drawable.ic_weather_thunder) tint = 0x736c6bb0;
        else if (symbol == R.drawable.ic_weather_snow) tint = 0x577ed2ff;
        else if (symbol == R.drawable.ic_weather_fog) tint = 0x63b2bed3;
        else tint = 0x548394af;
        sky = new LinearGradient(0, 0, 0, Math.max(1, getHeight()), tint, 0, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w == 0 || h == 0 || sky == null || symbol == 0) return;
        float t = (SystemClock.uptimeMillis() % 120000) / 1000f;
        paint.setColor(0xffffffff);
        paint.setShader(sky);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        if (symbol == R.drawable.ic_weather_rain || symbol == R.drawable.ic_weather_thunder) {
            paint.setStrokeWidth(Math.max(1, h * .003f));
            paint.setColor(0x779bd6ff);
            for (int i = 0; i < 44; i++) {
                float x = w * ((i * .618f + t * .04f) % 1);
                float y = h * ((i * .387f + t * (.55f + i % 3 * .09f)) % 1);
                canvas.drawLine(x, y, x - h * .023f, y + h * .061f, paint);
            }
        } else if (symbol == R.drawable.ic_weather_snow) {
            paint.setColor(0x88e1f7ff);
            for (int i = 0; i < 28; i++) {
                float x = w * ((i * .618f + .03f * (1 + (float) Math.sin(t + i))) % 1);
                float y = h * ((i * .387f + t * .13f) % 1);
                canvas.drawCircle(x, y, h * (.003f + .001f * (i % 3)), paint);
            }
        } else {
            for (int i = 0; i < 4; i++) {
                float x = w * ((i * .31f + t * .028f) % 1);
                float y = h * (.16f + i * (symbol == R.drawable.ic_weather_fog ? .13f : .062f));
                paint.setColor(symbol == R.drawable.ic_weather_sun && day ? 0x19ffca89 : 0x18b5d4ef);
                canvas.drawOval(x - w * .31f, y, x + w * .31f, y + h * .16f, paint);
            }
        }
        if (isShown() && hasWindowFocus()) postInvalidateDelayed(50);
    }
}
