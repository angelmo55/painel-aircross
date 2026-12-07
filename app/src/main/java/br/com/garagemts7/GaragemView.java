package br.com.garagemts7;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

final class GaragemView extends LinearLayout {
    private static final int MATCH = LayoutParams.MATCH_PARENT;
    private static final int WRAP = LayoutParams.WRAP_CONTENT;
    private final int accent;
    private final int ink;
    private final int muted;
    private final boolean light;
    private final boolean redLayout;
    private final boolean compact;
    private final TextView weather;
    private final TextView weatherCaption;
    private final WeatherBackdrop weatherBackdrop;
    private final float displayScale;
    private final ImageView weatherSymbol;
    private final LinearLayout forecastButton;
    private final SpeedometerView speed;
    private final FrameLayout scene;
    private final LinearLayout header;
    private final LinearLayout rail;
    private final LinearLayout dock;
    private final View[] railEntries;
    private final int preferredHeaderHeight;
    private final int preferredRailWidth;
    private final int preferredEntryHeight;
    private final int preferredDockHeight;
    private final AircrossView aircross;

    GaragemView(Context context, int accent, boolean light, boolean redLayout, int stageArtwork, int model, String modelName, float displayScale,
                Runnable forecast, Runnable settings, String[] sections, int[] sectionIcons,
                Runnable[] navigation, String[] shortcuts, int[] shortcutIcons, Runnable[] actions) {
        super(context);
        this.accent = accent;
        this.light = light;
        this.redLayout = redLayout;
        ink = light ? 0xff182940 : 0xffeff5fa;
        muted = light ? 0xff41546b : 0xffaebdca;
        this.displayScale = displayScale;
        android.content.res.Configuration bounds = getResources().getConfiguration();
        compact = bounds.screenHeightDp < 390 || bounds.screenWidthDp < 660;
        float extra = displayScale - 1f;
        int headerHeight = (compact ? 47 : 56) + Math.round(35 * extra);
        int railWidth = Math.min(Math.round((compact ? 126 : 157) * (1 + .70f * extra)),
                Math.max(100, bounds.screenWidthDp / 3));
        setOrientation(VERTICAL);
        setPadding(dp(6), dp(4), dp(8), dp(6));
        setBackground(gradient(GradientDrawable.Orientation.TL_BR, light
                ? new int[]{0xffe6f0fa, 0xffabc5db, 0xffedf4fa}
                : new int[]{0xff04090e, 0xff101923, 0xff05080b}));

        header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        forecastButton = new LinearLayout(context);
        forecastButton.setGravity(Gravity.CENTER_VERTICAL);
        forecastButton.setPadding(dp(12), 0, dp(10), 0);
        weatherSymbol = icon(R.drawable.ic_weather, ink);
        forecastButton.addView(weatherSymbol, size(scaled(26), scaled(26)));
        forecastButton.setContentDescription("Clima local");
        weather = label("— °C", 11, compact ? 17 : 22, ink, true);
        LinearLayout weatherCopy = column();
        weatherCopy.setGravity(Gravity.CENTER_VERTICAL);
        weatherCopy.setPadding(dp(7), 0, 0, 0);
        weatherCaption = label("Clima local", 7, compact ? 10 : 12, muted, false);
        weatherCopy.addView(weather, size(MATCH, scaled(compact ? 20 : 25)));
        weatherCopy.addView(weatherCaption, size(MATCH, scaled(compact ? 13 : 16)));
        forecastButton.addView(weatherCopy, new LayoutParams(0, MATCH, 1));
        button(forecastButton, forecast, panel(true));
        header.addView(forecastButton, size(Math.min(scaled(compact ? 153 : 185), Math.max(130, bounds.screenWidthDp / 2)), MATCH));

        View headerTrim = new HeaderTrim(context, accent, redLayout, light);
        header.addView(headerTrim, new LayoutParams(0, MATCH, 3));
        TextClock clock = new TextClock(context);
        clock.setFormat12Hour("HH:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(ink);
        clock.setTextSize(scaled(compact ? 16 : 21));
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clock.setGravity(Gravity.CENTER);
        header.addView(clock, size(scaled(compact ? 57 : 69), MATCH));
        ImageView gear = icon(R.drawable.ic_settings, ink);
        gear.setPadding(dp(9), dp(7), dp(9), dp(7));
        gear.setContentDescription("Configurações");
        button(gear, settings, null);
        if (redLayout) header.addView(gear, size(scaled(42), MATCH));
        preferredHeaderHeight = dp(headerHeight);
        addView(header, size(MATCH, headerHeight));
        addView(edge(), size(MATCH, 2));

        LinearLayout body = new LinearLayout(context);
        body.setPadding(0, dp(4), 0, 0);
        rail = column();
        railEntries = new View[sections.length];
        preferredEntryHeight = dp((compact ? 39 : 52) + Math.round(extra * 18));
        rail.setPadding(dp(2), dp(4), dp(4), dp(1));
        rail.setBackground(gradient(GradientDrawable.Orientation.TOP_BOTTOM, light
                ? new int[]{0xffe1ecf8, 0xffb2c8dc}
                : new int[]{0xff060b10, redLayout ? 0xff161014 : 0xff0c2030}));
        for (int i = 0; i < sections.length; i++) {
            boolean selected = i == 0;
            LinearLayout entry = new LinearLayout(context);
            entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.setPadding(dp(9), 0, dp(3), 0);
            entry.addView(icon(sectionIcons[i], selected ? 0xffffffff : ink), size(scaled(20), scaled(20)));
            TextView caption = label(sections[i], 8, compact ? 11 : 13,
                    selected ? 0xffffffff : ink, selected);
            caption.setPadding(dp(8), 0, 0, 0);
            entry.addView(caption, new LayoutParams(0, MATCH, 1));
            Runnable action = navigation[i];
            if (selected) entry.setBackground(gradient(GradientDrawable.Orientation.LEFT_RIGHT,
                    accent, alpha(accent, 0x18)));
            else button(entry, action, null);
            railEntries[i] = entry;
            rail.addView(entry, new LayoutParams(MATCH, preferredEntryHeight));
            View line = new View(context);
            line.setBackgroundColor(alpha(ink, 0x1d));
            LayoutParams lineSize = size(MATCH, 1);
            lineSize.leftMargin = dp(9);
            lineSize.rightMargin = dp(7);
            rail.addView(line, lineSize);
        }
        speed = new SpeedometerView(context, accent, ink, muted, displayScale);
        speed.setBackground(panel(false));
        LayoutParams gaugeSize = new LayoutParams(MATCH, 0, 1);
        gaugeSize.setMargins(dp(6), dp(7), dp(3), dp(6));
        rail.addView(speed, gaugeSize);
        preferredRailWidth = dp(railWidth);
        body.addView(rail, size(railWidth, MATCH));

        LinearLayout content = column();
        content.setPadding(dp(8), 0, 0, 0);
        scene = new FrameLayout(context);
        FrameLayout stage = new FrameLayout(context);
        if (stageArtwork != 0) {
            stage.setBackgroundResource(stageArtwork);
        } else stage.addView(new Stage(context, accent, redLayout), new FrameLayout.LayoutParams(MATCH, MATCH));
        scene.addView(stage, new FrameLayout.LayoutParams(MATCH, MATCH));
        weatherBackdrop = new WeatherBackdrop(context);
        scene.addView(weatherBackdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
        int art = VehicleCatalog.image(model);
        aircross = art == 0 ? null : new AircrossView(context, accent, light, art);
        View car = aircross != null ? aircross : new VehicleArt(context, accent, model);
        car.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams carSize = new FrameLayout.LayoutParams(MATCH, MATCH);
        carSize.topMargin = dp(compact ? 12 : 17);

        carSize.bottomMargin = dp(6);
        scene.addView(car, carSize);

        LinearLayout vehicle = new LinearLayout(context);
        vehicle.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        int vehicleInk = stageArtwork == 0 ? ink : 0xffeff5fa;
        if (model == 3) vehicle.addView(icon(R.drawable.ic_citroen, vehicleInk), size(scaled(28), scaled(28)));
        TextView name = label(modelName,
                10, compact ? 15 : 20, vehicleInk, true);
        name.setPadding(dp(6), 0, dp(7), 0);
        vehicle.addView(name, new LayoutParams(WRAP, MATCH));
        FrameLayout.LayoutParams vehicleSize = new FrameLayout.LayoutParams(WRAP,
                dp(scaled(compact ? 29 : 36)), Gravity.TOP | Gravity.END);
        vehicleSize.topMargin = dp(3);
        scene.addView(vehicle, vehicleSize);
        content.addView(scene, new LayoutParams(MATCH, 0, 1));

        dock = new LinearLayout(context);
        for (int i = 0; i < shortcuts.length; i++) {
            LinearLayout tile = new LinearLayout(context);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(4), 0, dp(4), 0);
            int iconSize = Math.min(scaled(compact ? 26 : 31), Math.max(20, (bounds.screenWidthDp - railWidth - 40) / shortcuts.length - 5));
            tile.addView(icon(shortcutIcons[i], i == 0 || i == shortcuts.length - 1 ? ink : 0), size(iconSize, iconSize));
            tile.setContentDescription(shortcuts[i]);
            button(tile, actions[i], panel(false));
            LayoutParams shortcutSize = new LayoutParams(0, MATCH, 1);
            if (i > 0) shortcutSize.setMarginStart(dp(5));
            dock.addView(tile, shortcutSize);
        }
        LayoutParams dockSize = size(MATCH, (compact ? 37 : 45) + Math.round(extra * 32));
        preferredDockHeight = dockSize.height;
        dockSize.topMargin = dp(5);
        content.addView(dock, dockSize);
        body.addView(content, new LayoutParams(0, MATCH, 1));
        addView(body, new LayoutParams(MATCH, 0, 1));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = View.MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int h = View.MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
        if (w > 0 && h > 0) {
            int headerHeight = Math.min(preferredHeaderHeight, Math.max(dp(32), h * 22 / 100));
            int bodyHeight = h - headerHeight - dp(7);
            int entryHeight = Math.min(preferredEntryHeight, Math.max(dp(29), bodyHeight * 69 / 100 / railEntries.length));
            header.getLayoutParams().height = headerHeight;
            rail.getLayoutParams().width = Math.min(preferredRailWidth, w * (w < h * 1.85f ? 34 : 31) / 100);
            dock.getLayoutParams().height = Math.min(preferredDockHeight, Math.max(dp(31), bodyHeight * 24 / 100));
            for (View entry : railEntries) entry.getLayoutParams().height = entryHeight;
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    void updateSpeed(Double value) {
        speed.update(value);
    }

    void updateWeather(int symbol, String temperature, String caption, String description, boolean valid, boolean day) {
        forecastButton.setContentDescription(description);
        if (!caption.contentEquals(weatherCaption.getText())) weatherCaption.setText(caption);
        if (weatherSymbol.getTag() == null || (int) weatherSymbol.getTag() != symbol) {
            weatherSymbol.setImageResource(symbol);
            weatherSymbol.setTag(symbol);
        }
        weatherBackdrop.update(valid ? symbol : 0, day);
        if (!temperature.contentEquals(weather.getText())) weather.setText(temperature);
    }

    void mountMap(View map) {
        for (int i = 0; i < scene.getChildCount(); i++) scene.getChildAt(i).setVisibility(GONE);
        scene.addView(map, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    void unmountMap(View map) {
        scene.removeView(map);
        for (int i = 0; i < scene.getChildCount(); i++) scene.getChildAt(i).setVisibility(VISIBLE);
    }

    void updateHeadlights(boolean active) {
        if (aircross != null) aircross.setHeadlights(active);
    }

    void updateMotion(boolean enabled, float kmh) {
        if (aircross != null) aircross.setMotion(enabled, kmh);
    }

    private View edge() {
        View edge = new View(getContext());
        edge.setBackground(gradient(GradientDrawable.Orientation.LEFT_RIGHT, accent,
                alpha(accent, 0x1b), alpha(accent, 0x65)));
        return edge;
    }

    private void button(View view, Runnable action, GradientDrawable background) {
        view.setFocusable(true);
        view.setOnClickListener(v -> action.run());
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(-1);
        mask.setCornerRadius(dp(8));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(accent, 0x56)), background, mask));
    }

    private GradientDrawable panel(boolean selected) {
        GradientDrawable background = gradient(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[]{0xfff1f8fd, 0xffcbdfec}
                        : new int[]{selected ? alpha(accent, 0x84) : redLayout ? 0xff1c232a : 0xff1b3042,
                                redLayout ? 0xff0a0e12 : 0xff0a1722});
        background.setCornerRadius(dp(selected ? 7 : 9));
        background.setStroke(dp(1), alpha(redLayout ? 0xffa2b6c2 : accent, selected ? 0xae : 0x58));
        return background;
    }

    private GradientDrawable gradient(GradientDrawable.Orientation orientation, int... colors) {
        return new GradientDrawable(orientation, colors);
    }

    private LinearLayout column() {
        LinearLayout result = new LinearLayout(getContext());
        result.setOrientation(VERTICAL);
        return result;
    }

    private TextView label(String text, int min, int max, int color, boolean bold) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextSize(scaled(max));
        label.setTextColor(color);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        label.setAutoSizeTextTypeUniformWithConfiguration(min, scaled(max), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return label;
    }

    private ImageView icon(int resource, int tint) {
        ImageView icon = new ImageView(getContext());
        icon.setImageResource(resource);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (tint != 0) icon.setImageTintList(ColorStateList.valueOf(tint));
        return icon;
    }

    private LayoutParams size(int width, int height) {
        return new LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height));
    }

    private int scaled(int value) { return Math.round(value * displayScale); }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int alpha(int color, int opacity) {
        return color & 0x00ffffff | opacity << 24;
    }

    private static final class HeaderTrim extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int accent;
        private final boolean angular;
        private final boolean light;

        HeaderTrim(Context context, int accent, boolean angular, boolean light) {
            super(context);
            this.accent = accent;
            this.angular = angular;
            this.light = light;
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            path.rewind();
            path.moveTo(0, 0);
            path.lineTo(w, 0);
            path.lineTo(w, h * .76f);
            if (angular) {
                path.lineTo(w * .20f, h * .76f);
                path.lineTo(w * .12f, h);
            } else path.cubicTo(w * .63f, h * .35f, w * .22f, h * .55f, w * .12f, h);
            path.lineTo(0, h);
            path.close();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    light ? 0xffe5f0fa : 0xff161e28, alpha(accent, 0x4c), Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
        }
    }

    private static final class Stage extends View {
        private final int accent;
        private final boolean red;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF floor = new RectF();
        private final Path path = new Path();
        private RadialGradient glow;
        private LinearGradient trim;

        Stage(Context context, int accent, boolean red) {
            super(context);
            this.accent = accent;
            this.red = red;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float center = red ? .45f : .43f;
            floor.set(w * (center - .31f), h * .83f, w * (center + .31f), h * .98f);
            glow = new RadialGradient(0, 0, 1f, new int[]{alpha(accent, 0x70), alpha(accent, 0x31),
                    alpha(accent, 0)}, new float[]{0, .57f, 1}, Shader.TileMode.CLAMP);
            trim = new LinearGradient(0, 0, Math.max(w, 1), Math.max(h, 1),
                    new int[]{alpha(accent, 0x04), alpha(accent, 0xd8), alpha(accent, 0x1e)},
                    new float[]{0, .62f, 1}, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(glow);
            canvas.save();
            canvas.translate(floor.centerX(), floor.centerY());
            canvas.scale(w * .46f, h * .26f);
            canvas.drawCircle(0, 0, 1, paint);
            canvas.restore();
            paint.setShader(null);
            paint.setColor(alpha(accent, red ? 0x10 : 0x20));
            path.rewind();
            path.moveTo(w * .09f, h * .18f);
            path.lineTo(w * .20f, h * .18f);
            path.lineTo(w * .02f, h * .83f);
            path.lineTo(0, h * .54f);
            path.close();
            canvas.drawPath(path, paint);
            path.rewind();
            path.moveTo(w, h * .35f);
            path.lineTo(w * .86f, h * .35f);
            path.lineTo(w * .65f, h);
            path.lineTo(w * .89f, h);
            path.close();
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(trim);
            float unit = getResources().getDisplayMetrics().density;
            paint.setStrokeWidth(unit);
            path.rewind();
            path.moveTo(0, h * .30f);
            path.cubicTo(w * .27f, h * .26f, w * .25f, h * .13f, w * .46f, h * .15f);
            path.lineTo(w, h * (red ? .19f : .10f));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            for (int i = 4; i >= 1; i--) {
                paint.setStrokeWidth(unit * i * (red ? 2.1f : 1.55f));
                paint.setColor(alpha(accent, i == 1 ? 0xe2 : 0x25));
                canvas.drawOval(floor, paint);
            }
        }
    }
}

