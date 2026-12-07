package br.com.garagemts7;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.view.View;

final class AircrossView extends View {
    private static final int ART_WIDTH = 1050;
    private static final int ART_HEIGHT = 688;
    private static final int FRAME_MS = 33;

    private final Bitmap car;
    private final RectF artwork;
    private final boolean aircross;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint roadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Wheel rear;
    private final Wheel front;
    private final DrivingMotion motion = new DrivingMotion();
    private final Path stripe = new Path();
    private final Paint cabinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Door frontDoor;
    private final Door rearDoor;
    private float doorOpening;
    private ValueAnimator doorAnimator;
    private final boolean daylight;
    private final int glint;
    private final LinearGradient roadShade;
    private final RadialGradient shadow;

    private final Paint lampPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RadialGradient mainLamp = new RadialGradient(389, 382, 101,
            new int[]{0xfffffceb, 0xc4ffe19b, 0x42ffcb66, 0x00ffcb66},
            new float[]{0, .19f, .53f, 1}, Shader.TileMode.CLAMP);
    private final RadialGradient outerLamp = new RadialGradient(76, 380, 72,
            new int[]{0xfffffceb, 0xc4ffe19b, 0x42ffcb66, 0x00ffcb66},
            new float[]{0, .18f, .52f, 1}, Shader.TileMode.CLAMP);

    private boolean headlights;
    private boolean showRoad;
    private boolean addedToWindow;
    private long previousFrame;
    private float scale;
    private float left;
    private float top;

    AircrossView(Context context, int accent, boolean daylight, int art) {
        super(context);
        car = ((BitmapDrawable) context.getDrawable(art)).getBitmap();
        aircross = art == R.drawable.aircross_estudio;
        frontDoor = aircross ? new Door(636, 280,
                626, 306, 663, 238, 699, 164, 770, 157, 791, 174, 812, 294,
                827, 345, 826, 490, 649, 555, 644, 486) : null;
        rearDoor = aircross ? new Door(810, 285,
                794, 160, 882, 157, 908, 172, 944, 285, 958, 383,
                947, 419, 916, 505, 827, 526, 827, 345) : null;
        int[] wheels = aircross ? new int[]{982, 523, 38, 78, 5, 551, 572, 68, 96, 7}
                : VehicleCatalog.wheels(art);
        rear = wheels == null ? null : new Wheel(wheels[0], wheels[1], wheels[2], wheels[3], wheels[4]);
        front = wheels == null ? null : new Wheel(wheels[5], wheels[6], wheels[7], wheels[8], wheels[9]);
        float fit = Math.min(ART_WIDTH / (float) car.getWidth(), ART_HEIGHT / (float) car.getHeight());
        float width = car.getWidth() * fit;
        float height = car.getHeight() * fit;
        artwork = new RectF((ART_WIDTH - width) / 2, ART_HEIGHT - height,
                (ART_WIDTH + width) / 2, ART_HEIGHT);
        this.daylight = daylight;
        glint = (accent & 0x00ffffff) | (daylight ? 0x52000000 : 0x91000000);
        roadShade = new LinearGradient(0, 511, 0, 732, 0x00050c15,
                daylight ? 0x29123342 : 0x6b030a12, Shader.TileMode.CLAMP);
        shadow = new RadialGradient(0, 0, 1, daylight ? 0x5a0b1824 : 0xb5000000,
                0x00000000, Shader.TileMode.CLAMP);
    }

    void showDoors(boolean open, Runnable onFinished) {
        if (!aircross) return;
        if (doorAnimator != null) doorAnimator.cancel();
        doorAnimator = ValueAnimator.ofFloat(doorOpening, open ? 1f : 0f);
        doorAnimator.setDuration(430);
        doorAnimator.addUpdateListener(animation -> {
            doorOpening = (float) animation.getAnimatedValue();
            invalidate();
        });
        doorAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean canceled;

            @Override public void onAnimationCancel(android.animation.Animator animation) {
                canceled = true;
            }

            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (!canceled) onFinished.run();
            }
        });
        doorAnimator.start();
    }

    void setHeadlights(boolean active) {
        if (headlights == active) return;
        headlights = active;
        invalidate();
    }

    void setMotion(boolean enabled, float kmh) {
        boolean roadChanged = showRoad != enabled;
        showRoad = enabled;
        boolean wasRolling = motion.rolling();
        boolean speedChanged = motion.setSpeed(enabled ? kmh : 0);
        if (wasRolling != motion.rolling()) previousFrame = 0;
        if (roadChanged || speedChanged) invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        addedToWindow = true;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (doorAnimator != null) doorAnimator.cancel();
        addedToWindow = false;
        previousFrame = 0;
        super.onDetachedFromWindow();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        previousFrame = 0;
        if (visible && motion.rolling()) invalidate();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        previousFrame = 0;
        if (focused && motion.rolling()) invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        scale = Math.min(w / (float) ART_WIDTH, h / (float) ART_HEIGHT);
        left = (w - ART_WIDTH * scale) * 0.5f;
        top = (h - ART_HEIGHT * scale) * 0.5f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (scale <= 0f) return;
        boolean animate = addedToWindow && isShown() && hasWindowFocus() && motion.rolling();
        if (animate) {
            long now = SystemClock.uptimeMillis();
            if (previousFrame != 0) motion.advance(now - previousFrame);
            previousFrame = now;
        } else {
            previousFrame = 0;
        }

        canvas.save();
        canvas.translate(left, top);
        canvas.scale(scale, scale);
        if (showRoad && motion.rolling()) drawRoad(canvas);
        canvas.translate(0, showRoad ? motion.bodyOffset() : 0);
        canvas.drawBitmap(car, null, artwork, imagePaint);
        if (rear != null && showRoad && motion.rolling()) {
            rear.draw(canvas, car, artwork, motion.wheelAngle(aircross), imagePaint);
            front.draw(canvas, car, artwork, motion.wheelAngle(aircross), imagePaint);
        }
        if (aircross && doorOpening > 0.01f) {
            cabinPaint.setColor(0xff141b21);
            canvas.drawPath(rearDoor.outline, cabinPaint);
            canvas.drawPath(frontDoor.outline, cabinPaint);
            rearDoor.draw(canvas, doorOpening * .97f);
            frontDoor.draw(canvas, doorOpening);
        }
        if (aircross && headlights) {
            lampPaint.setShader(mainLamp);
            canvas.drawCircle(389, 382, 101, lampPaint);
            lampPaint.setShader(outerLamp);
            canvas.drawCircle(76, 380, 72, lampPaint);
        }
        canvas.restore();
        if (animate) postInvalidateDelayed(FRAME_MS);
    }

    private void drawRoad(Canvas canvas) {
        roadPaint.setColor(0xffffffff);
        roadPaint.setShader(roadShade);
        canvas.drawRect(-ART_WIDTH, 511, ART_WIDTH * 2f, ART_HEIGHT * 2f, roadPaint);
        roadPaint.setShader(null);

        float phase = motion.roadPhase();
        for (int index = 0; index < 7; index++) {
            float t = (index + phase) / 7f;
            float depth = t * t;
            roadMark(canvas, 1065 - 375 * depth, 526 + 190 * depth, 7 + 118 * depth,
                    1 + 9 * depth, daylight ? 0x8de4f6ff : 0xbadef6ff);
            roadMark(canvas, 994 - 1340 * depth, 513 + 188 * depth, 6 + 180 * depth,
                    1 + 5 * depth, glint);
        }

        canvas.save();
        canvas.translate(510, 636);
        canvas.scale(505, 52);
        roadPaint.setColor(0xffffffff);
        roadPaint.setShader(shadow);
        canvas.drawCircle(0, 0, 1, roadPaint);
        roadPaint.setShader(null);
        canvas.restore();
    }

    private void roadMark(Canvas canvas, float x, float y, float length, float width, int color) {
        stripe.rewind();
        stripe.moveTo(x, y);
        stripe.lineTo(x - length, y + width * 1.6f);
        stripe.lineTo(x - length, y + width * 2.6f);
        stripe.lineTo(x, y + width);
        stripe.close();
        roadPaint.setColor(color);
        canvas.drawPath(stripe, roadPaint);
    }

    private final class Door {
        private final float hingeX;
        private final float hingeY;
        private final Path outline = new Path();
        private final android.graphics.Matrix doorProjection = new android.graphics.Matrix();

        Door(float hingeX, float hingeY, float... points) {
            this.hingeX = hingeX;
            this.hingeY = hingeY;
            outline.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) outline.lineTo(points[i], points[i + 1]);
            outline.close();
        }

        void draw(Canvas canvas, float opening) {
            canvas.save();
            canvas.translate(hingeX, hingeY);
            // The free edge swings toward the viewer and down across the sill.
            double angle = opening * Math.toRadians(79);
            float swing = (float) Math.sin(angle);
            float[] projection = {
                    (float) Math.cos(angle) - .50f * swing, -.10f * swing, 0f,
                    .61f * swing, 1f + .13f * swing, 0f,
                    0f, 0f, 1f
            };
            doorProjection.setValues(projection);
            canvas.concat(doorProjection);
            canvas.translate(-hingeX, -hingeY);
            canvas.clipPath(outline);
            canvas.drawBitmap(car, null, artwork, imagePaint);
            canvas.restore();
        }
    }

    private static final class Wheel {
        private final float x;
        private final float y;
        private final float radiusX;
        private final float radiusY;
        private final float tilt;
        private final RectF rimLayer;
        private final Paint edgeBlend = new Paint(Paint.ANTI_ALIAS_FLAG);

        Wheel(float x, float y, float radiusX, float radiusY, float tilt) {
            this.x = x;
            this.y = y;
            this.radiusX = radiusX;
            this.radiusY = radiusY;
            this.tilt = tilt;
            // Feather the spinning center into the fixed outer rim and tire.
            float rimX = radiusX * .72f;
            float rimY = radiusY * .72f;
            rimLayer = new RectF(-rimX, -rimY, rimX, rimY);
            RadialGradient feather = new RadialGradient(0, 0, 1,
                    new int[]{0xffffffff, 0xffffffff, 0x00ffffff},
                    new float[]{0, .73f, 1}, Shader.TileMode.CLAMP);
            android.graphics.Matrix projection = new android.graphics.Matrix();
            projection.setScale(rimX, rimY);
            feather.setLocalMatrix(projection);
            edgeBlend.setShader(feather);
            edgeBlend.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }

        void draw(Canvas canvas, Bitmap bitmap, RectF artwork, float angle, Paint paint) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(tilt);
            int isolated = canvas.saveLayer(rimLayer, null);
            canvas.clipRect(rimLayer);
            int projected = canvas.save();
            canvas.scale(radiusX, radiusY);
            canvas.rotate(angle);
            canvas.scale(1f / radiusX, 1f / radiusY);
            canvas.rotate(-tilt);
            canvas.translate(-x, -y);
            canvas.drawBitmap(bitmap, null, artwork, paint);
            canvas.restoreToCount(projected);
            canvas.drawRect(rimLayer, edgeBlend);
            canvas.restoreToCount(isolated);
            canvas.restore();
        }
    }
}
