package br.com.garagemts7;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

final class ArtworkBackground extends Drawable {
    static final String[] NAMES = {"Cidade synthwave", "Sol retrô", "Avenida neon", "Chuva noturna"};
    static final int FIRST = 12;
    private static final int[] IMAGES = {R.drawable.wallpaper_0,R.drawable.wallpaper_1,
            R.drawable.wallpaper_2,R.drawable.wallpaper_3};
    private static final int[] TINT = {0xffff78dc,0xffffaf70,0xff42e6ff,0xff9bd1dd};

    private final Bitmap art;
    private final int style;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF target = new RectF();
    private final Runnable redraw = this::invalidateSelf;
    private final RadialGradient glow;
    private LinearGradient veil;
    private boolean running;
    private long started;

    ArtworkBackground(Context context, int style) {
        this.style = style;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 2;
        art = BitmapFactory.decodeResource(context.getResources(), IMAGES[style], options);
        glow = new RadialGradient(0, 0, 1, TINT[style], TINT[style] & 0xffffff, Shader.TileMode.CLAMP);
    }

    void setRunning(boolean enable) {
        if (running == enable) return;
        running = enable;
        started = SystemClock.uptimeMillis();
        if (!running) unscheduleSelf(redraw);
        invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect bounds) {
        veil = new LinearGradient(0,bounds.top,0,bounds.bottom+1,
                new int[]{0xa108101c,0x41050a16,0xa6050a16},null,Shader.TileMode.CLAMP);
    }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty() || art == null) return;
        long now = SystemClock.uptimeMillis();
        float phase = running ? (now - started) % 18000 / 18000f : .15f;
        float wave = (float) Math.sin(phase * Math.PI * 2);
        canvas.save();
        canvas.clipRect(b);
        canvas.translate(b.left,b.top);
        float w=b.width(), h=b.height();
        canvas.drawColor(0xff101023);
        // Wide soft background fills the sides, and the second layer retains the portrait subject.
        float cover = Math.max(w/art.getWidth(),h/art.getHeight()) * 1.05f;
        paint.setAlpha(111);
        image(canvas,w*.5f+wave*w*.016f,h*.52f,cover);
        float hero = h * (style == 0 ? 1.55f : 1.30f) / art.getHeight();
        paint.setAlpha(220);
        image(canvas,w*(style == 0 ? .54f : .60f)+wave*w*.023f,h*.45f,hero);

        paint.setAlpha(255);
        paint.setShader(veil);
        canvas.drawRect(0,0,w,h,paint);
        paint.setShader(null);
        particles(canvas,w,h,phase);
        canvas.restore();
        if (running) scheduleSelf(redraw,now+55);
    }

    private void image(Canvas canvas,float x,float y,float scale) {
        float width=art.getWidth()*scale/2, height=art.getHeight()*scale/2;
        target.set(x-width,y-height,x+width,y+height);
        canvas.drawBitmap(art,null,target,paint);
    }

    private void particles(Canvas c,float w,float h,float phase) {
        int count = style==3 ? 60 : 26;
        for(int i=0;i<count;i++) {
            float x=((i*163)%997)/997f*w;
            float y=(((i*173)%997)/997f+phase*(style==3 ? 7f : 1f))%1f*h;
            int alpha = 22+(int)(36*(.5+.5*Math.sin(phase*6*Math.PI+i)));
            paint.setColor((TINT[style]&0xffffff)|(alpha<<24));
            paint.setStrokeWidth(style==3 ? 1.3f : 1.7f);
            if(style==3) c.drawLine(x,y,x-w*.014f,y+h*(.04f+(i%4)*.014f),paint);
            else if(style==2) c.drawLine(x,y,x+w*(.03f+(i%4)*.015f),y,paint);
            else c.drawCircle(x,y,1.1f+i%3*.5f,paint);
        }
        c.save();
        c.translate(w*(.46f+.23f*phase),h*(style==3?.57f:.69f));
        c.scale(w*.48f,h*.29f);
        paint.setShader(glow);
        paint.setAlpha(31+(int)(18*(1+Math.sin(phase*2*Math.PI))));
        c.drawCircle(0,0,1,paint);
        paint.setShader(null);
        paint.setAlpha(255);
        c.restore();
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() {return PixelFormat.OPAQUE;}
}
