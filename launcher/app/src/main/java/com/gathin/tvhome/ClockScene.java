package com.gathin.tvhome;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The clock screensaver's scene (layout dream_clock): the thin clock and date on black over a slow ambient
 * glow. Every minute the clock drifts to a new spot and the glow shifts colour, so nothing burns in; a
 * ClockRefresh keeps its TextClocks current where Android would not.
 * Shared by ClockDream (the system screensaver) and ClockActivity (Home left idle).
 */
final class ClockScene {

    private static final long MOVE_MS = 60_000L;
    /** The glow's colour change: 16 steps over 8 s. Animated per frame it redrew the full-screen gradient ~480 times. */
    private static final int GLOW_STEPS = 16;
    private static final long GLOW_STEP_MS = 500L;
    /** Deep, low-brightness glow colours; the glow is drawn at partial alpha on black. */
    private static final int[] PALETTE = {0xFF2B5CFF, 0xFF00A39A, 0xFF8A3FFC, 0xFFE0661B, 0xFFD6336C};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final View content;
    private final TextView weather;
    private final View time, date, scrim;
    private int visibilityGeneration;
    private ModularWidgets modularSleep;
    private final LiveVideoLayer videoLayer;
    private final KenBurnsMotion motion = new KenBurnsMotion();
    private final ClockRefresh clockRefresh;
    private final ImageView ambient;
    private final GradientDrawable glow;
    private int colorIndex;
    private int glowColor;
    /** clock_wallpaper: a picture replaced the coloured glow. */
    private boolean wallpaperShown;
    /** clock_glow false: plain black behind the clock, whether or not a picture shows. */
    private boolean glowOff;
    /** clock_wallpaper: the picture start() decodes, its darkening, and the resources to draw it with. */
    private File wallpaperFile;
    private int wallpaperShade;
    private Resources wallpaperRes;
    /** One number per decode request: a result whose number is no longer the current one is dropped. Main thread only. */
    private int wallpaperGeneration;
    /** clock_wallpaper with a collection: the pictures, how long each lasts, and how the next one is picked. */
    private List<File> rotation;
    private long rotationMs;
    private SharedPreferences rotationPreferences;
    private long shownAt;
    private String order;
    private Map<String, Set<String>> moods;
    private String latitude, longitude;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            shiftGlow();
            advanceWallpaper();
            handler.postDelayed(this, MOVE_MS);
        }
    };

    /** root is the inflated dream_clock layout. */
    ClockScene(View root) {
        content = root.findViewById(R.id.dreamContent);
        weather = root.findViewById(R.id.dreamWeather);
        time = root.findViewById(R.id.dreamTime);
        date = root.findViewById(R.id.dreamDate);
        scrim = root.findViewById(R.id.dreamScrim);
        clockRefresh = new ClockRefresh(content);
        ambient = root.findViewById(R.id.dreamAmbient);
        ViewGroup ambientParent = (ambient != null && ambient.getParent() instanceof ViewGroup)
                ? (ViewGroup) ambient.getParent() : null;
        videoLayer = (ambientParent instanceof FrameLayout)
                ? new LiveVideoLayer(root.getContext(), (FrameLayout) ambientParent, 1) : null;
        glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        ambient.setBackground(glow);
        ambient.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                glow.setGradientRadius((r - l) * 0.55f));
        colorIndex = random.nextInt(PALETTE.length);
        setGlow(PALETTE[colorIndex]);
    }

    void start() {
        Context ctx = content.getContext();
        boolean showTime = WidgetVisibility.SLEEP_TIME.enabled(ctx, true);
        boolean showDate = WidgetVisibility.SLEEP_DATE.enabled(ctx, true);
        boolean showWeather = WidgetVisibility.SLEEP_WEATHER.enabled(ctx, !ctx.getResources().getBoolean(R.bool.rtl_menu_bar));
        int visibility = ++visibilityGeneration;
        content.setVisibility(showTime || showDate ? View.VISIBLE : View.GONE);
        time.setVisibility(showTime ? View.VISIBLE : View.GONE);
        date.setVisibility(showDate ? View.VISIBLE : View.GONE);
        if (scrim != null) scrim.setVisibility(showTime || showDate || showWeather ? View.VISIBLE : View.GONE);
        if (weather != null) weather.setVisibility(View.GONE);
        boolean custom = WidgetAppearance.customized(ctx, true);
        content.setAlpha(custom ? 0f : 1f);
        if (weather != null) weather.setAlpha(custom ? 0f : 1f);
        if (modularSleep != null) modularSleep.setVisibility(custom ? View.VISIBLE : View.GONE);
        if (custom && modularSleep == null) {
            modularSleep = new ModularWidgets(ctx, true, 1f);
            ((FrameLayout) content.getParent()).addView(modularSleep, new FrameLayout.LayoutParams(-1, -1));
            ViewGroup timeRow = (ViewGroup) time;
            modularSleep.bind(WidgetVisibility.SLEEP_TIME, (TextView) timeRow.getChildAt(0), (TextView) timeRow.getChildAt(1));
            modularSleep.bind(WidgetVisibility.SLEEP_DATE, (TextView) date);
        }
        if (custom) {
            modularSleep.refresh();
            modularSleep.set(WidgetVisibility.SLEEP_WEATHER, "");
            modularSleep.bringToFront();
        }
        content.bringToFront();
        if (weather != null) weather.bringToFront();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, MOVE_MS);
        if (showTime || showDate) clockRefresh.start();
        if (wallpaperFile != null && (!wallpaperShown || WallpaperPacks.isVideoFile(wallpaperFile))) loadWallpaper();
        if (wallpaperFile != null && !WallpaperPacks.isVideoFile(wallpaperFile)) motion.start(ambient);
        if (weather != null && showWeather) {
            WeatherWidget.fetchAsync(content.getContext(), (badge, widget) -> {
                if (visibilityGeneration == visibility && !widget.isEmpty()) {
                    weather.setText(widget);
                    weather.setVisibility(View.VISIBLE);
                    if (modularSleep != null) modularSleep.set(WidgetVisibility.SLEEP_WEATHER, widget);
                }
            });
        }
    }

    void stop() {
        visibilityGeneration++;
        handler.removeCallbacksAndMessages(null);   // the tick and any glow steps still queued
        clockRefresh.stop();
        content.animate().cancel();
        motion.stop(ambient);
        if (videoLayer != null) videoLayer.stop();
        wallpaperGeneration++;   // a decode still running must not attach its picture to a stopped scene
    }

    /**
     * clock_wallpaper: put the picture Home is showing behind the clock, darkened by clock_wallpaper_dim, in
     * place of the glow, and carry a collection's rotation on while the screensaver is up. Decoded off the main
     * thread at screen size in RGB_565 (4 MB at 1080p), like Home's own; until then, or if it cannot be read,
     * the glow stays, unless clock_glow is false.
     * Call before start(), which starts the decode (again after a stop() that dropped an unfinished one).
     */
    void useHomeWallpaper(Context ctx) {
        Config cfg;
        try {
            cfg = Config.load(ctx);
        } catch (RuntimeException e) {
            return;
        }
        // clock_glow false: plain black behind the clock (OLED); the clock itself still moves every minute.
        glowOff = !cfg.clockGlow;
        if (glowOff) ambient.setBackground(null);
        if (!cfg.clockWallpaper) return;
        // What Home plays, and Config puts the single wallpaper in it when a theme has no collection.
        // Reading cfg.wallpaper first held the screensaver on wallpaper.jpg while Home rotated.
        List<File> activeFiles = WallpaperPacks.getActiveFiles(ctx, cfg);
        if (activeFiles.isEmpty()) {
            wallpaperFile = null;
        } else {
            // Start on the picture Home is showing. WallpaperPlayer records it under the same
            // preferences and the screensaver runs in the same process, so this is just a read.
            rotation = new ArrayList<>(activeFiles);
            rotationPreferences = ctx.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
            File current = WallpaperRotation.find(rotation, rotationPreferences.getString("image", ""));
            wallpaperFile = current != null ? current : rotation.get(0);
            shownAt = current != null ? rotationPreferences.getLong("changed", System.currentTimeMillis())
                    : System.currentTimeMillis();
            if (current == null) rememberWallpaper();
            // Home only rotates while it is visible, so the screensaver carries the rotation on
            // itself; without this it holds one picture for as long as it is up.
            int rotMin = WallpaperPacks.getRotationMinutes(ctx, cfg.wallpaperRotationMinutes);
            rotationMs = rotMin > 0 ? rotMin * 60_000L : 0L;
            order = WallpaperPacks.getRotationOrder(ctx, cfg.wallpaperOrder);
            if (videoLayer != null) videoLayer.setVolume(WallpaperPacks.getVolume(ctx));
            moods = cfg.wallpaperMoods;
            latitude = moods.isEmpty() ? "" : ctx.getString(R.string.latitude);
            longitude = moods.isEmpty() ? "" : ctx.getString(R.string.longitude);
        }
        wallpaperShade = (cfg.clockWallpaperDim * 255 / 100) << 24;
        wallpaperRes = ctx.getResources();
    }

    private void loadWallpaper() {
        File file = wallpaperFile;
        if (file != null && WallpaperPacks.isVideoFile(file)) {
            wallpaperShown = true;
            ambient.setBackground(null);
            ambient.setImageDrawable(null);
            motion.stop(ambient);
            if (videoLayer != null) videoLayer.play(file);
            content.bringToFront();
            if (weather != null) weather.bringToFront();
            return;
        }
        if (videoLayer != null) videoLayer.stop();
        int shade = wallpaperShade;
        Resources res = wallpaperRes;
        DisplayMetrics dm = res.getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        int generation = ++wallpaperGeneration;
        new Thread(() -> {
            Bitmap bmp = decode(file, w, h);
            if (bmp == null) return;
            handler.post(() -> {
                if (generation != wallpaperGeneration || wallpaperShown) {
                    bmp.recycle();   // stopped meanwhile (or already shown): this picture was never attached
                    return;
                }
                wallpaperShown = true;
                // As the image, not the background: a background is stretched to the view, so a picture of
                // another shape than the screen would be distorted. centerCrop scales and crops it like Home.
                ambient.setBackground(null);
                ambient.setImageDrawable(new LayerDrawable(new Drawable[]{
                        new BitmapDrawable(res, bmp), new ColorDrawable(shade)}));
            });
        }, "clock-wallpaper").start();
    }

    /** WallpaperPlayer's decode: sampled and scaled down to cover the screen, never bigger than 4K. */
    private static Bitmap decode(File file, int screenW, int screenH) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) return null;
            int sample = WallpaperSize.sampleSize(width, height, screenW, screenH);
            if (!WallpaperSize.accepted(width / sample, height / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, screenW, screenH);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            // sRGB at decode time, as WallpaperPlayer: a colour-profiled photo would be converted every frame.
            options.inPreferredColorSpace = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB);
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** Step to the next picture once its turn is up; the tick already runs every minute. */
    private void advanceWallpaper() {
        if (rotation == null || rotationMs <= 0 || rotation.size() < 2) return;
        if (!WallpaperRotation.due(shownAt, System.currentTimeMillis(), rotationMs)) return;
        // The same pick as Home's, so a shuffled collection stays shuffled and wallpaper_moods still
        // decides what may show at this hour.
        File next = WallpaperRotation.pick(playable(), wallpaperFile.getName(), order, random);
        if (next == null) return;
        shownAt = System.currentTimeMillis();
        boolean same = next.equals(wallpaperFile);
        wallpaperFile = next;
        rememberWallpaper();
        if (same) return;
        wallpaperShown = false;
        loadWallpaper();
    }

    private void rememberWallpaper() {
        if (rotationPreferences != null && wallpaperFile != null) {
            rotationPreferences.edit().putString("image", wallpaperFile.getName())
                    .putLong("changed", shownAt).apply();
        }
    }

    /** WallpaperPlayer's filter: the pictures wallpaper_moods allows at this hour, or all of them. */
    private List<File> playable() {
        if (moods.isEmpty()) return rotation;
        LocalDateTime now = LocalDateTime.now();
        int[] sun = WallpaperMood.sun(now.toLocalDate(), latitude, longitude, ZoneId.systemDefault());
        return WallpaperMood.select(rotation, moods,
                WallpaperMood.timeOfDay(now.getHour() * 60 + now.getMinute(), sun[0], sun[1]));
    }

    private void moveClock() {
        content.animate().alpha(0f).setDuration(900).withLayer().withEndAction(() -> {
            placeClock();
            content.animate().alpha(1f).setDuration(1200).withLayer().start();
        }).start();
    }

    /** Fixed tvOS Aerial bottom-left placement so the clock stays steady and leaves the center open. */
    private void placeClock() {
        View parent = (View) content.getParent();
        int maxX = Math.max(0, parent.getWidth() - content.getWidth());
        int maxY = Math.max(0, parent.getHeight() - content.getHeight());
        float density = content.getResources().getDisplayMetrics().density;
        float x = Math.min(maxX, 56f * density);
        float y = Math.max(0f, maxY - 48f * density);
        content.setX(x);
        content.setY(y);
        if (parent.getWidth() > 0 && parent.getHeight() > 0) {
            glow.setGradientCenter((x + content.getWidth() / 2f) / parent.getWidth(),
                    (y + content.getHeight() / 2f) / parent.getHeight());
        }
    }

    private void shiftGlow() {
        if (wallpaperShown || glowOff) return;
        int from = glowColor;
        colorIndex = (colorIndex + 1) % PALETTE.length;
        int to = PALETTE[colorIndex];
        ArgbEvaluator mix = new ArgbEvaluator();
        for (int i = 1; i <= GLOW_STEPS; i++) {
            float f = (float) i / GLOW_STEPS;
            handler.postDelayed(() -> setGlow((int) mix.evaluate(f, from, to)), i * GLOW_STEP_MS);
        }
    }

    private void setGlow(int color) {
        glowColor = color;
        int c = color & 0x00FFFFFF;
        glow.setColors(new int[]{0x40000000 | c, 0x14000000 | c, 0x00000000 | c});
    }
}
