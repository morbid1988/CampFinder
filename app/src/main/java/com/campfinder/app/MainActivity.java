package com.campfinder.app;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends Activity implements SearchService.Screen {

    private static final String ALIBABA_APP = "com.alibaba.intl.android.apps.poseidon";
    private static final int INK = 0xFF0B1A24;
    private static final int NAVY_SUBTLE = 0xFF0F4C81;
    private static final int SPEC_BLUE = 0xFF0F4C81;
    private static final int ORANGE = 0xFFFF9A3D;
    private static final int NEON_RED = 0xFFFF2442;
    private static final int PRICE_GREEN = 0xFF0B7A4B;
    private static final int GOLD_COLOR = 0xFFB8860B;

    private static final int MAX_AUTO_RETRIES = 8;
    private static final long BASE_RETRY_DELAY_MS = 1800L;

    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد"};
    private final int[] orderMaxValues = {1, 2, 3, 5};
    private final String[] productClasses = {
        "لوکس",
        "نوآورانه",
        "کارامد"
    };
    private final int[] picked = {0, 0, 3, 0};
    private int[] priceTiers = {10, 25, 50, 100, 200};

    private int autoRetryCount;
    private final Runnable retrySearchRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || productLocked) return;
            if (autoRetryCount >= MAX_AUTO_RETRIES) {
                autoRetryCount = 0;
                setSearchButtonState(false);
                if (historyOverlay == null) setMelted(false, true);
                return;
            }
            autoRetryCount++;
            SearchService.start(MainActivity.this, picked);
            setSearchButtonState(true);
            setMelted(true, false);
        }
    };

    private Bitmap productPhoto;
    private boolean captchaShown;
    private View captchaHost;
    private SliderMaskView captchaMask;
    private WebView page;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Bitmap blurred, blurredNight;
    private LiveWallpaperBackdrop wallpaperBackdrop;
    private float nightLevel;
    private ValueAnimator dayNight;
    private FrameLayout root, overlay, historyOverlay, dropdownOverlay;
    private LinearLayout column;
    private TextView searchButton;
    private GradientDrawable searchGlass;
    private ValueAnimator glow;
    private float glowLevel;
    private boolean searchActiveRed;
    private ImageView title;
    private float floatX, floatY, aimX, aimY;
    private ValueAnimator hover;

    private float orbHomeCenterX, orbHomeCenterY;
    private int orbHomeWidth, orbHomeHeight;
    private boolean closingHistory;
    private boolean favoritesOnly;

    private boolean pouring;
    private View filters;
    private boolean melted;
    private boolean productLocked;
    private MeltView melting;

    private final Runnable forceHideCaptchaAfterPass = () -> {
        captchaShown = false;
        removeCaptchaHost();
        detachWebView(SearchService.engine != null ? SearchService.engine.web : null);
        if (!productLocked && overlay != null && page == null) {
            removeOverlay();
        }
    };

    private final SensorEventListener tilt = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length < 2) return;
            float limit = dp(9);
            aimX = Math.max(-limit, Math.min(limit, aimX * 0.97f - event.values[1] * dp(1)));
            aimY = Math.max(-limit, Math.min(limit, aimY * 0.97f - event.values[0] * dp(1)));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        SensorManager sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensors != null) {
            Sensor gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            if (gyro != null) sensors.registerListener(tilt, gyro, SensorManager.SENSOR_DELAY_GAME);
        }
        nightLevel = isDark(getResources().getConfiguration()) ? 1f : 0f;
        if (wallpaperBackdrop != null) {
            wallpaperBackdrop.setNightLevel(nightLevel);
            wallpaperBackdrop.onHostResume();
        }
        SearchService.screen = this;
        captchaShown = false;
        handler.removeCallbacks(forceHideCaptchaAfterPass);
        removeCaptchaHost();
        handler.post(this::refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(forceHideCaptchaAfterPass);
        handler.removeCallbacks(retrySearchRunnable);
        SearchService.screen = null;
        releaseBrowser();
        removeCaptchaHost();
        closeDropdownPopup(false);
        if (captchaShown && !productLocked) removeOverlay();
        if (wallpaperBackdrop != null) wallpaperBackdrop.onHostPause();
        SensorManager sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensors != null) sensors.unregisterListener(tilt);
        super.onPause();
    }

    private class NeonButton extends TextView {
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF clipRect = new RectF();
        private final Path clipPath = new Path();

        NeonButton(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (glowLevel > 0.01f && searchActiveRed) {
                int w = getWidth();
                int h = getHeight();
                float radius = h * 0.5f;
                clipRect.set(0, 0, w, h);
                clipPath.reset();
                clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW);

                canvas.save();
                canvas.clipPath(clipPath);
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                int alpha = Math.round(64 * glowLevel) << 24;
                light.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.55f,
                    alpha | (NEON_RED & 0xFFFFFF), 0x00FF2442, Shader.TileMode.CLAMP));
                canvas.drawRect(clipRect, light);
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }

    private int[] buildPriceTiers() {
        List<Integer> list = new ArrayList<>();
        try {
            int[] base = SearchEngine.PRICES;
            if (base != null) {
                for (int v : base) {
                    if (v > 0 && !list.contains(v)) list.add(v);
                }
            }
        } catch (Exception ignored) {
        }
        if (!list.contains(200)) list.add(200);
        java.util.Collections.sort(list);
        int[] out = new int[list.size()];
        for (int i = 0; i < list.size(); i++) out[i] = list.get(i);
        return out;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        productLocked = false;
        priceTiers = buildPriceTiers();

        if (SearchService.engine == null && !getIntent().getBooleanExtra("fromNotification", false)) {
            SearchService.saved(this).edit().clear().apply();
        }

        Bitmap photo = picture(R.drawable.forest_bg, 0xFF1E3A32);
        Bitmap nightPhoto = picture(R.drawable.forest_bg_night, 0xFF07121A);
        blurred = blur(photo);
        blurredNight = blur(nightPhoto);

        root = new FrameLayout(this);

        nightLevel = isDark(getResources().getConfiguration()) ? 1f : 0f;
        wallpaperBackdrop = new LiveWallpaperBackdrop(this, R.raw.camp_day, R.raw.camp_night);
        wallpaperBackdrop.setNightLevel(nightLevel);
        root.addView(wallpaperBackdrop, new FrameLayout.LayoutParams(-1, -1));

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        column.setPadding(dp(16), dp(28), dp(16), dp(20));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        ImageView orb = new ImageView(this);
        orb.setImageResource(R.drawable.camp_orb);
        title = orb;
        LinearLayout.LayoutParams orbSize = new LinearLayout.LayoutParams(dp(162), dp(162));
        orbSize.gravity = Gravity.CENTER_HORIZONTAL;
        title.setLayoutParams(orbSize);
        bouncy(title);
        title.setOnClickListener(v -> openOrbHistoryPopup());
        column.addView(title);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        root.setClipChildren(false);

        GlassLayout filters = new GlassLayout(this);
        this.filters = filters;
        String[] priceLabels = new String[priceTiers.length];
        for (int i = 0; i < priceTiers.length; i++) {
            priceLabels[i] = "تا " + priceTiers[i] + " دلار";
        }
        addDropdown(filters, 0, "دسته‌بندی", SearchEngine.CATEGORIES);
        addDropdown(filters, 1, "حداکثر قیمت یک عدد", priceLabels);
        addDropdown(filters, 2, "حداقل سفارش", orderLabels);
        addDropdown(filters, 3, "کلاس محصول", productClasses);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(0, dp(10), 0, 0);
        column.addView(filters, fp);

        column.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));

        searchButton = new NeonButton(this);
        searchButton.setText("جستجو");
        searchButton.setTextSize(16);
        searchButton.setTextColor(INK);
        searchButton.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(searchButton, false);
        searchButton.setGravity(Gravity.CENTER);
        searchGlass = searchGlassDrawable(false);
        searchButton.setBackground(searchGlass);
        searchButton.setElevation(dp(4));
        bouncy(searchButton);
        searchButton.setOnClickListener(v -> toggleSearch());
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(dp(176), dp(42));
        searchLp.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(searchButton, searchLp);

        setContentView(root);

        hover = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        hover.setDuration(7000);
        hover.setRepeatCount(ValueAnimator.INFINITE);
        hover.setInterpolator(new android.view.animation.LinearInterpolator());
        hover.addUpdateListener(animation -> {
            float phase = (Float) animation.getAnimatedValue();
            floatX += (aimX - floatX) * 0.035f;
            floatY += (aimY - floatY) * 0.035f;
            title.setTranslationX(floatX);
            title.setTranslationY(floatY + (float) Math.sin(phase) * dp(4));
        });
        hover.start();
    }

    /** Floating engraved 3D text depth adapted to each text color's luminance. */
    private void apply3dTextStyle(TextView view, boolean darkBg) {
        if (view == null) return;
        int color = view.getCurrentTextColor();
        double luminance = 0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color);
        boolean lightText = luminance > 155.0 || darkBg;

        float radius = Math.max(2.2f, dp(2.2f));
        float dy = Math.max(1.8f, dp(1.8f));
        int shadowColor = lightText ? 0xD9000000 : 0xB8FFFFFF;
        view.setShadowLayer(radius, 0f, dy, shadowColor);
    }

    private GradientDrawable searchGlassDrawable(boolean searching) {
        GradientDrawable d = searching
            ? glass(dp(22), 0x94FF5A70, 0x73D91E3A)
            : glass(dp(22), 0xB8FFFFFF, 0x8CF7FAFC);
        d.setStroke(dp(searching ? 1.5f : 1.2f), searching ? 0xC8FFD1D9 : 0xCCFFFFFF);
        return d;
    }

    private void setSearchButtonState(boolean searching) {
        if (searchActiveRed == searching && searchButton != null) {
            String expected = searching ? "در حال جستجو" : "جستجو";
            if (expected.equals(searchButton.getText().toString())) return;
        }
        searchActiveRed = searching;
        if (searchButton == null) return;

        final String nextLabel = searching ? "در حال جستجو" : "جستجو";
        searchButton.animate().cancel();
        searchButton.setVisibility(View.VISIBLE);
        searchButton.setTranslationY(0f);
        searchButton.setText(nextLabel);
        searchButton.setTextColor(searching ? 0xFFFFFFFF : INK);
        apply3dTextStyle(searchButton, searching);
        searchGlass = searchGlassDrawable(searching);
        searchButton.setBackground(searchGlass);
        setGlow(searching ? 1f : 0f);
    }

    private void toggleSearch() {
        SearchEngine engine = SearchService.engine;
        boolean currentlySearching = searchActiveRed || (engine != null && engine.running);
        if (currentlySearching) {
            vibrate(searchButton, 1);
            autoRetryCount = 0;
            handler.removeCallbacks(retrySearchRunnable);
            productLocked = false;
            handler.removeCallbacks(forceHideCaptchaAfterPass);
            captchaShown = false;
            removeCaptchaHost();
            SearchService.stop(this);
            setSearchButtonState(false);
            setMelted(false, true);
            return;
        }
        startSearch();
    }

    private void scheduleAutoRetry(boolean captchaOrRateLimited) {
        if (productLocked || isFinishing()) return;
        handler.removeCallbacks(retrySearchRunnable);
        if (autoRetryCount >= MAX_AUTO_RETRIES) {
            autoRetryCount = 0;
            setSearchButtonState(false);
            if (historyOverlay == null) setMelted(false, true);
            return;
        }
        long factor = Math.min(4L, 1L << Math.min(2, autoRetryCount));
        long delay = BASE_RETRY_DELAY_MS * factor + (captchaOrRateLimited ? 2500L : 0L);
        setSearchButtonState(true);
        handler.postDelayed(retrySearchRunnable, delay);
    }

    private void openOrbHistoryPopup() {
        if (historyOverlay != null || closingHistory) return;
        closeDropdownPopup(false);
        favoritesOnly = false;
        vibrate(title, 1);
        setMelted(true, true);

        int[] orbLoc = new int[2];
        int[] rootLoc = new int[2];
        title.getLocationInWindow(orbLoc);
        root.getLocationInWindow(rootLoc);
        orbHomeWidth = Math.max(1, title.getWidth());
        orbHomeHeight = Math.max(1, title.getHeight());
        orbHomeCenterX = orbLoc[0] - rootLoc[0] + orbHomeWidth / 2f;
        orbHomeCenterY = orbLoc[1] - rootLoc[1] + orbHomeHeight / 2f;

        final FrameLayout host = new FrameLayout(this);
        host.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        host.setElevation(dp(30));
        host.setOnClickListener(v -> closeOrbHistoryPopup());
        historyOverlay = host;

        int screenH = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int compactSheetHeight = Math.min(dp(490), Math.max(dp(360), (int) (screenH * 0.62f)));

        final FrameLayout glassSheet = new FrameLayout(this);
        glassSheet.setTag("glassSheet");
        glassSheet.setClickable(true);
        glassSheet.setClipChildren(true);
        glassSheet.setClipToOutline(true);
        GradientDrawable darkGlass = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] {0xE014232E, 0xD40F1B24, 0xE20A131A}
        );
        darkGlass.setCornerRadius(dp(28));
        darkGlass.setStroke(dp(1.2f), 0x55A7D8F0);
        glassSheet.setBackground(darkGlass);
        glassSheet.setElevation(dp(24));
        glassSheet.setAlpha(0f);
        glassSheet.setScaleX(0.3f);
        glassSheet.setScaleY(0.3f);
        glassSheet.setPivotX(orbHomeCenterX - dp(16));
        glassSheet.setPivotY(orbHomeCenterY - dp(100));

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, compactSheetHeight, Gravity.CENTER);
        sheetLp.setMargins(dp(18), dp(24), dp(18), dp(24));
        host.addView(glassSheet, sheetLp);

        final LinearLayout headerBar = new LinearLayout(this);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        headerBar.setPadding(dp(14), dp(10), dp(14), dp(6));

        final ImageView miniOrbClose = new ImageView(this);
        miniOrbClose.setTag("miniOrbClose");
        miniOrbClose.setImageResource(R.drawable.camp_orb);
        miniOrbClose.setScaleType(ImageView.ScaleType.CENTER_CROP);
        miniOrbClose.setElevation(dp(36));
        miniOrbClose.setAlpha(0f);
        bouncy(miniOrbClose);
        miniOrbClose.setOnClickListener(v -> closeOrbHistoryPopup());
        headerBar.addView(miniOrbClose, new LinearLayout.LayoutParams(dp(34), dp(34)));

        TextView header = text("آرشیو محصولات", 14.5f);
        header.setGravity(Gravity.CENTER);
        header.setTextColor(0xFFF4FAFF);
        apply3dTextStyle(header, true);
        headerBar.addView(header, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView favBtn = new TextView(this);
        favBtn.setText("☆");
        favBtn.setTextSize(17);
        favBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        favBtn.setTextColor(0xFFF4FAFF);
        apply3dTextStyle(favBtn, true);
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        favBtn.setBackground(glass(dp(14), 0x44FFFFFF, 0x22CFE6F5));
        bouncy(favBtn);
        headerBar.addView(favBtn, new LinearLayout.LayoutParams(dp(38), dp(32)));

        glassSheet.addView(headerBar, new FrameLayout.LayoutParams(-1, dp(50), Gravity.TOP));

        final WheelHistoryView wheel = new WheelHistoryView(this);
        wheel.setTag("historyWheel");
        wheel.setAlpha(0f);
        wheel.setPadding(dp(10), 0, dp(10), 0);

        favBtn.setOnClickListener(v -> {
            vibrate(favBtn, 0);
            favoritesOnly = !favoritesOnly;
            favBtn.setText(favoritesOnly ? "★" : "☆");
            favBtn.setTextColor(favoritesOnly ? INK : 0xFFF4FAFF);
            favBtn.setBackground(favoritesOnly
                ? glass(dp(14), 0xFFFFC089, 0xFFFF9A3D)
                : glass(dp(14), 0x44FFFFFF, 0x22CFE6F5));
            apply3dTextStyle(favBtn, !favoritesOnly);
            populateWheelHistory(wheel);
        });

        populateWheelHistory(wheel);

        FrameLayout.LayoutParams wheelLp = new FrameLayout.LayoutParams(-1, -1);
        wheelLp.topMargin = dp(52);
        wheelLp.bottomMargin = dp(10);
        glassSheet.addView(wheel, wheelLp);

        root.addView(host, new FrameLayout.LayoutParams(-1, -1));

        final ImageView expandingOrb = new ImageView(this);
        expandingOrb.setImageResource(R.drawable.camp_orb);
        expandingOrb.setPivotX(orbHomeWidth / 2f);
        expandingOrb.setPivotY(orbHomeHeight / 2f);
        expandingOrb.setTranslationX(orbHomeCenterX - orbHomeWidth / 2f);
        expandingOrb.setTranslationY(orbHomeCenterY - orbHomeHeight / 2f);
        host.addView(expandingOrb, new FrameLayout.LayoutParams(orbHomeWidth, orbHomeHeight));
        title.setAlpha(0f);

        float expandScale = Math.max(root.getWidth(), root.getHeight()) / (float) orbHomeWidth * 2.1f;
        ValueAnimator grow = ValueAnimator.ofFloat(0f, 1f);
        grow.setDuration(420);
        grow.setInterpolator(new AccelerateDecelerateInterpolator());
        grow.addUpdateListener(anim -> {
            float p = (Float) anim.getAnimatedValue();
            float s = 1f + (expandScale - 1f) * p;
            expandingOrb.setScaleX(s);
            expandingOrb.setScaleY(s);
            expandingOrb.setAlpha(Math.max(0f, 1f - p * 1.2f));

            float sheetP = Math.max(0f, (p - 0.15f) / 0.85f);
            glassSheet.setAlpha(Math.min(1f, sheetP * 1.4f));
            glassSheet.setScaleX(0.3f + 0.7f * sheetP);
            glassSheet.setScaleY(0.3f + 0.7f * sheetP);
        });
        grow.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                host.removeView(expandingOrb);
                glassSheet.setAlpha(1f);
                glassSheet.setScaleX(1f);
                glassSheet.setScaleY(1f);
                wheel.animate().alpha(1f).setDuration(200).start();
                miniOrbClose.animate().alpha(1f).setDuration(200).start();
            }
        });
        grow.start();
    }

    private void populateWheelHistory(final WheelHistoryView wheel) {
        wheel.clearCards();

        List<HistoryStore.Entry> all = HistoryStore.loadSorted(this, false);
        List<HistoryStore.Entry> entries = new ArrayList<>();
        for (HistoryStore.Entry e : all) {
            if (!favoritesOnly || e.starred) entries.add(e);
        }

        if (entries.isEmpty()) {
            TextView empty = text(favoritesOnly
                ? "هنوز محصولی به علاقه‌مندی‌ها اضافه نشده است."
                : "هنوز محصولی در بازهٔ ۷ روز اخیر ثبت نشده است.", 13);
            empty.setGravity(Gravity.CENTER);
            empty.setTextColor(0xFFD5E9F7);
            apply3dTextStyle(empty, true);
            empty.setPadding(dp(8), dp(24), dp(8), dp(12));
            wheel.setEmptyView(empty);
            return;
        }

        for (HistoryStore.Entry entry : entries) {
            wheel.addCard(historyCard(entry, wheel));
        }
        wheel.snapToIndex(0, false);
    }

    @SuppressLint("ClickableViewAccessibility")
    private View historyCard(final HistoryStore.Entry entry, final WheelHistoryView wheel) {
        final LinearLayout card = new LinearLayout(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(glass(dp(18), 0xF7FFFFFF, 0xE6EAF1F6));
        card.setPadding(dp(10), dp(9), dp(10), dp(9));

        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(glass(dp(12), 0xFFFFFFFF, 0xFFE6ECF2));
        thumb.setClipToOutline(true);
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(70), dp(70));
        thumbLp.setMarginEnd(dp(10));
        card.addView(thumb, thumbLp);

        if (entry.imageUrl != null && !entry.imageUrl.isEmpty()) {
            new Thread(() -> {
                final Bitmap bmp = Net.image(entry.imageUrl);
                handler.post(() -> {
                    if (!isFinishing() && bmp != null && !bmp.isRecycled()) {
                        thumb.setImageBitmap(bmp);
                    }
                });
            }).start();
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(this);
        name.setText(entry.title);
        name.setTextSize(12.5f);
        name.setTextColor(INK);
        name.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(name, false);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView starBtn = new TextView(this);
        starBtn.setText(entry.starred ? "★" : "☆");
        starBtn.setTextSize(18);
        starBtn.setTextColor(entry.starred ? ORANGE : 0xFF8A99A4);
        apply3dTextStyle(starBtn, false);
        starBtn.setPadding(dp(6), 0, dp(2), 0);
        bouncy(starBtn);
        starBtn.setOnClickListener(v -> {
            vibrate(starBtn, 0);
            HistoryStore.toggleStar(this, entry.id);
            populateWheelHistory(wheel);
        });
        topRow.addView(starBtn);
        info.addView(topRow);

        String priceLine = entry.priceText;
        if (!entry.moqText.isEmpty()) priceLine += "  •  حداقل: " + entry.moqText;
        TextView priceView = new TextView(this);
        priceView.setText(priceLine);
        priceView.setTextSize(13);
        priceView.setTextColor(PRICE_GREEN);
        priceView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(priceView, false);
        priceView.setPadding(0, dp(2), 0, 0);
        info.addView(priceView);

        StringBuilder meta = new StringBuilder();
        if (entry.supplierYears > 0) meta.append(entry.supplierYears).append(" سال");
        if (entry.goldSupplier) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append("Gold");
        }
        if (!entry.packageInfo.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(entry.packageInfo);
        }
        if (meta.length() > 0) {
            TextView metaView = new TextView(this);
            metaView.setText(meta.toString());
            metaView.setTextSize(10.5f);
            metaView.setTextColor(0xFF425461);
            metaView.setMaxLines(1);
            metaView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            apply3dTextStyle(metaView, false);
            metaView.setPadding(0, dp(1), 0, dp(4));
            info.addView(metaView);
        }

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView viewProdBtn = new TextView(this);
        viewProdBtn.setText("مشاهده محصول");
        viewProdBtn.setTextSize(11f);
        viewProdBtn.setTextColor(INK);
        viewProdBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(viewProdBtn, false);
        viewProdBtn.setGravity(Gravity.CENTER);
        viewProdBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        viewProdBtn.setBackground(glass(dp(12), 0xFFFFB26B, 0xFFFF9A3D));
        viewProdBtn.setOnClickListener(v -> openArchiveProductModal(entry));
        actionsRow.addView(viewProdBtn);

        TextView openBtn = new TextView(this);
        openBtn.setText("علی‌بابا");
        openBtn.setTextSize(11f);
        openBtn.setTextColor(INK);
        openBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(openBtn, false);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        openBtn.setBackground(glass(dp(12), 0xFFEFF4F8, 0xFFD9E3EC));
        openBtn.setOnClickListener(v -> openProduct(entry.productUrl));
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(-2, -2);
        openLp.setMarginStart(dp(6));
        actionsRow.addView(openBtn, openLp);

        info.addView(actionsRow);
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        final float[] downX = {0f};
        final float[] downY = {0f};
        final boolean[] swipingH = {false};
        card.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                downX[0] = e.getRawX();
                downY[0] = e.getRawY();
                swipingH[0] = false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - downX[0];
                float dy = e.getRawY() - downY[0];
                if (Math.abs(dx) > dp(28) && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                    swipingH[0] = true;
                    card.setTranslationX(dx);
                    card.setAlpha(Math.max(0.25f, 1f - Math.abs(dx) / dp(260)));
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                float dx = e.getRawX() - downX[0];
                if (swipingH[0] && Math.abs(dx) > dp(115)) {
                    vibrate(card, 1);
                    float targetX = dx > 0 ? dp(360) : -dp(360);
                    card.animate().translationX(targetX).alpha(0f).setDuration(200)
                        .withEndAction(() -> {
                            HistoryStore.remove(this, entry.id);
                            populateWheelHistory(wheel);
                        }).start();
                    return true;
                }
                card.animate().translationX(0f).alpha(1f).setDuration(160).start();
            }
            return false;
        });

        return card;
    }

    /** Combination-lock style vertical selector wheel with dark translucent edge fade and smooth snap. */
    private class WheelHistoryView extends ViewGroup {
        private final List<View> cards = new ArrayList<>();
        private View emptyView;
        private int itemHeight;
        private float scrollY;
        private float minScroll;
        private float maxScroll;
        private int lastSnappedIndex = -1;

        private float downY;
        private float lastY;
        private boolean dragging;
        private VelocityTracker velocity;
        private ValueAnimator settleAnim;

        private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tintEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerGuidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        WheelHistoryView(Context context) {
            super(context);
            itemHeight = dp(118);
            setClipChildren(true);
            setClipToPadding(true);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            centerGuidePaint.setStyle(Paint.Style.STROKE);
            centerGuidePaint.setStrokeWidth(dp(1.2f));
            centerGuidePaint.setColor(0x55FFB26B);
        }

        void clearCards() {
            stopSettle();
            removeAllViews();
            cards.clear();
            emptyView = null;
            scrollY = 0f;
            lastSnappedIndex = -1;
        }

        void setEmptyView(View view) {
            clearCards();
            emptyView = view;
            addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            requestLayout();
        }

        void addCard(View card) {
            cards.add(card);
            addView(card, new LayoutParams(LayoutParams.MATCH_PARENT, itemHeight));
        }

        void snapToIndex(int index, boolean animate) {
            if (cards.isEmpty()) return;
            int clamped = Math.max(0, Math.min(cards.size() - 1, index));
            float target = clamped * itemHeight;
            if (!animate) {
                stopSettle();
                scrollY = target;
                lastSnappedIndex = clamped;
                layoutCards();
                return;
            }
            animateScrollTo(target, 320);
        }

        private void stopSettle() {
            if (settleAnim != null) {
                settleAnim.cancel();
                settleAnim = null;
            }
        }

        private void animateScrollTo(float target, long duration) {
            stopSettle();
            float clampedTarget = Math.max(minScroll, Math.min(maxScroll, target));
            settleAnim = ValueAnimator.ofFloat(scrollY, clampedTarget);
            settleAnim.setDuration(duration);
            settleAnim.setInterpolator(new DecelerateInterpolator(1.75f));
            settleAnim.addUpdateListener(anim -> {
                scrollY = (Float) anim.getAnimatedValue();
                layoutCards();
                int nearest = Math.round(scrollY / itemHeight);
                if (nearest != lastSnappedIndex && nearest >= 0 && nearest < cards.size()) {
                    lastSnappedIndex = nearest;
                    vibrate(this, 0);
                }
            });
            settleAnim.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(w, h);

            int childW = Math.max(0, w - getPaddingLeft() - getPaddingRight());
            for (int i = 0; i < cards.size(); i++) {
                View c = cards.get(i);
                int cSpec = MeasureSpec.makeMeasureSpec(itemHeight - dp(8), MeasureSpec.EXACTLY);
                c.measure(MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY), cSpec);
            }
            if (emptyView != null) {
                emptyView.measure(
                    MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST)
                );
            }

            minScroll = 0f;
            maxScroll = Math.max(0f, (cards.size() - 1) * itemHeight);
            scrollY = Math.max(minScroll, Math.min(maxScroll, scrollY));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (emptyView != null) {
                int eh = emptyView.getMeasuredHeight();
                int top = (getHeight() - eh) / 2;
                emptyView.layout(getPaddingLeft(), top, getWidth() - getPaddingRight(), top + eh);
                return;
            }
            layoutCards();
        }

        private void layoutCards() {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0 || cards.isEmpty()) return;

            float centerY = h * 0.5f;
            int childW = Math.max(0, w - getPaddingLeft() - getPaddingRight());
            int cardH = itemHeight - dp(8);
            float halfBand = itemHeight * 1.55f;

            for (int i = 0; i < cards.size(); i++) {
                View c = cards.get(i);
                float cardCenter = centerY + (i * itemHeight - scrollY);
                float dist = Math.abs(cardCenter - centerY);
                float ratio = Math.min(1f, dist / Math.max(1f, halfBand));

                float scale = 1f - 0.12f * ratio;
                float alpha = Math.max(0.06f, 1f - 0.88f * ratio);
                float rotX = ((cardCenter - centerY) / Math.max(1f, halfBand)) * -14f;

                int left = getPaddingLeft();
                int top = Math.round(cardCenter - cardH * 0.5f);
                c.layout(left, top, left + childW, top + cardH);
                c.setPivotX(childW * 0.5f);
                c.setPivotY(cardH * 0.5f);
                c.setScaleX(scale);
                c.setScaleY(scale);
                c.setAlpha(alpha);
                c.setRotationX(rotX);
                c.setTranslationZ(dist < itemHeight * 0.55f ? dp(6) : 0f);
            }
            invalidate();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            int save = canvas.saveLayer(0, 0, w, h, null);
            super.dispatchDraw(canvas);

            float fadeH = Math.min(h * 0.30f, dp(78));
            fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            fadePaint.setShader(new LinearGradient(
                0f, 0f, 0f, h,
                new int[] {0x00FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF},
                new float[] {0f, fadeH / h, 1f - (fadeH / h), 1f},
                Shader.TileMode.CLAMP
            ));
            canvas.drawRect(0f, 0f, w, h, fadePaint);
            fadePaint.setXfermode(null);
            canvas.restoreToCount(save);

            if (!cards.isEmpty()) {
                tintEdgePaint.setShader(new LinearGradient(
                    0f, 0f, 0f, h,
                    new int[] {0xB80E1A23, 0x000E1A23, 0x000E1A23, 0xC80A131A},
                    new float[] {0f, fadeH / h, 1f - (fadeH / h), 1f},
                    Shader.TileMode.CLAMP
                ));
                canvas.drawRect(0f, 0f, w, h, tintEdgePaint);

                float top = (h - itemHeight) * 0.5f;
                RectF guide = new RectF(getPaddingLeft() + dp(2), top + dp(4), w - getPaddingRight() - dp(2), top + itemHeight - dp(4));
                canvas.drawRoundRect(guide, dp(18), dp(18), centerGuidePaint);
            }
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (cards.isEmpty()) return false;
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                stopSettle();
                downY = e.getRawY();
                lastY = downY;
                dragging = false;
                if (velocity == null) velocity = VelocityTracker.obtain();
                velocity.clear();
                velocity.addMovement(e);
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dy = Math.abs(e.getRawY() - downY);
                if (dy > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    dragging = true;
                    return true;
                }
            }
            return false;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (cards.isEmpty()) return false;
            if (velocity == null) velocity = VelocityTracker.obtain();
            velocity.addMovement(e);

            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                stopSettle();
                lastY = e.getRawY();
                dragging = true;
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float y = e.getRawY();
                float delta = lastY - y;
                lastY = y;
                float next = scrollY + delta;
                if (next < minScroll) next = minScroll + (next - minScroll) * 0.35f;
                if (next > maxScroll) next = maxScroll + (next - maxScroll) * 0.35f;
                scrollY = next;
                layoutCards();
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                velocity.computeCurrentVelocity(1000);
                float vy = velocity.getYVelocity();
                velocity.recycle();
                velocity = null;
                dragging = false;

                float projected = scrollY - (vy * 0.16f);
                int targetIndex = Math.round(projected / itemHeight);
                targetIndex = Math.max(0, Math.min(cards.size() - 1, targetIndex));
                long dur = (long) Math.max(240, Math.min(620, 260 + Math.abs(vy) * 0.09f));
                animateScrollTo(targetIndex * itemHeight, dur);
                return true;
            }
            return false;
        }
    }

    private void openArchiveProductModal(HistoryStore.Entry entry) {
        Product p = new Product();
        p.title = entry.title;
        p.url = entry.productUrl;
        p.image = entry.imageUrl;
        p.years = entry.supplierYears;
        p.pack = entry.packageInfo;
        try {
            String moqDigits = entry.moqText != null ? entry.moqText.replaceAll("[^0-9]", "") : "";
            if (!moqDigits.isEmpty()) p.moq = Integer.parseInt(moqDigits);
        } catch (Exception ignored) {
        }
        try {
            String digits = entry.priceText != null ? entry.priceText.replaceAll("[^0-9.]", "") : "";
            if (!digits.isEmpty()) p.price = Double.parseDouble(digits);
        } catch (Exception ignored) {
        }
        closeOrbHistoryPopup();
        productLocked = true;
        pouring = false;
        new Thread(() -> {
            final Bitmap bmp = entry.imageUrl != null ? Net.image(entry.imageUrl) : null;
            handler.post(() -> {
                if (!isFinishing()) {
                    productPhoto = bmp;
                    showProduct(p, false);
                }
            });
        }).start();
    }

    private void closeOrbHistoryPopup() {
        if (historyOverlay == null || closingHistory) return;
        closingHistory = true;
        vibrate(title, 0);

        final FrameLayout host = historyOverlay;
        View glassSheet = host.findViewWithTag("glassSheet");
        if (glassSheet != null) {
            glassSheet.animate()
                .alpha(0f)
                .scaleX(0.45f)
                .scaleY(0.45f)
                .setDuration(220)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    root.removeView(host);
                    historyOverlay = null;
                    closingHistory = false;
                    title.setTranslationX(floatX);
                    title.setTranslationY(floatY);
                    title.setAlpha(1f);

                    SearchEngine running = SearchService.engine;
                    if (!productLocked && (running == null || !running.running) && !searchActiveRed) {
                        setMelted(false, true);
                    }
                })
                .start();
        } else {
            root.removeView(host);
            historyOverlay = null;
            closingHistory = false;
            title.setAlpha(1f);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        fadeTo(isDark(config) ? 1f : 0f);
    }

    private static boolean isDark(Configuration config) {
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private void fadeTo(float target) {
        if (dayNight != null) dayNight.cancel();
        if (nightLevel == target) return;
        dayNight = ValueAnimator.ofFloat(nightLevel, target);
        dayNight.setDuration(900);
        dayNight.setInterpolator(new AccelerateDecelerateInterpolator());
        dayNight.addUpdateListener(animation -> {
            nightLevel = (Float) animation.getAnimatedValue();
            if (wallpaperBackdrop != null) wallpaperBackdrop.setNightLevel(nightLevel);
            if (captchaMask != null) captchaMask.invalidate();
            redraw(root);
        });
        dayNight.start();
    }

    private void redraw(View view) {
        if (view instanceof GlassLayout) view.invalidate();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) redraw(group.getChildAt(i));
        }
    }

    private Bitmap picture(int resource, int fallback) {
        Bitmap photo = BitmapFactory.decodeResource(getResources(), resource);
        if (photo == null) {
            photo = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888);
            photo.eraseColor(fallback);
        }
        return photo;
    }

    private static Bitmap blur(Bitmap photo) {
        Bitmap small = Bitmap.createScaledBitmap(photo, Math.max(1, photo.getWidth() / 24),
            Math.max(1, photo.getHeight() / 24), true);
        return Bitmap.createScaledBitmap(small, Math.max(1, photo.getWidth() / 2),
            Math.max(1, photo.getHeight() / 2), true);
    }

    private void vibrate(View target, int level) {
        if (target != null) {
            target.setHapticFeedbackEnabled(true);
            int fb = level >= 2
                ? HapticFeedbackConstants.LONG_PRESS
                : (level == 1 ? HapticFeedbackConstants.CONTEXT_CLICK : HapticFeedbackConstants.KEYBOARD_TAP);
            target.performHapticFeedback(fb);
        }
        try {
            Vibrator vib;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vib = vm != null ? vm.getDefaultVibrator() : null;
            } else {
                vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vib == null || !vib.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                long ms = level >= 2 ? 45L : (level == 1 ? 22L : 14L);
                int amp = level >= 2 ? 220 : (level == 1 ? 150 : 100);
                vib.vibrate(VibrationEffect.createOneShot(ms, amp));
            } else {
                vib.vibrate(level >= 2 ? 45L : 16L);
            }
        } catch (Exception ignored) {
        }
    }

    private void startSearch() {
        vibrate(searchButton, 1);
        closeDropdownPopup(false);
        autoRetryCount = 0;
        handler.removeCallbacks(retrySearchRunnable);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        productLocked = false;
        handler.removeCallbacks(forceHideCaptchaAfterPass);
        SearchService.saved(this).edit().remove("error").remove("result").apply();
        removeCaptchaHost();
        closeOverlay();
        captchaShown = false;
        if (SearchService.engine != null && SearchService.engine.waitingForHuman) {
            refresh();
            return;
        }
        SearchService.start(this, picked);
        setSearchButtonState(true);
        setMelted(true, true);
    }

    private boolean matchesOrderFilter(int moq) {
        if (moq <= 0) return false;
        int idx = Math.max(0, Math.min(orderMaxValues.length - 1, picked[2]));
        if (idx == 0) return moq == 1;
        return moq <= orderMaxValues[idx];
    }

    @Override
    public void refresh() {
        HistoryStore.loadAndPrune(this);
        SearchEngine engine = SearchService.engine;
        if (!productLocked && engine != null && engine.waitingForHuman) {
            handler.removeCallbacks(forceHideCaptchaAfterPass);
            if (!captchaShown) showCaptcha();
            captchaShown = true;
            return;
        }
        if (captchaShown) {
            captchaShown = false;
            handler.removeCallbacks(forceHideCaptchaAfterPass);
            removeCaptchaHost();
            if (!productLocked) removeOverlay();
            detachWebView(engine != null ? engine.web : null);
            handler.postDelayed(forceHideCaptchaAfterPass, 1500L);
        }

        String error = SearchService.saved(this).getString("error", null);
        if (error != null) {
            SearchService.saved(this).edit().remove("error").apply();
            if (productLocked && overlay != null) return;
            boolean limited = error.toLowerCase(Locale.ROOT).contains("captcha")
                || error.contains("کپچا") || error.contains("محدود");
            scheduleAutoRetry(limited);
            return;
        }

        boolean searching = !productLocked && (engine != null && engine.running);
        setSearchButtonState(searching);
        if (searching) setMelted(true, false);

        String json = SearchService.saved(this).getString("result", null);
        if (json == null) {
            if (!productLocked && overlay == null && captchaHost == null && historyOverlay == null && !searching && melted) {
                setMelted(false, false);
            }
            return;
        }
        SearchService.saved(this).edit().remove("result").remove("error").apply();
        try {
            final JSONObject o = new JSONObject(json);
            final Product p = Product.fromJson(o);
            final boolean closest = o.optBoolean("closest");

            if (!matchesOrderFilter(p.moq)) {
                scheduleAutoRetry(false);
                return;
            }

            int pIdx = Math.max(0, Math.min(priceTiers.length - 1, picked[1]));
            int oIdx = Math.max(0, Math.min(orderMaxValues.length - 1, picked[2]));
            double score = p.hybridScore(priceTiers[pIdx], orderMaxValues[oIdx], picked[3]);
            if (score < 45.0 && autoRetryCount < MAX_AUTO_RETRIES) {
                scheduleAutoRetry(false);
                return;
            }

            autoRetryCount = 0;
            handler.removeCallbacks(retrySearchRunnable);
            productLocked = true;
            SearchService.stopAfterFound(this);
            setSearchButtonState(false);
            new Thread(() -> {
                final Bitmap image = Net.image(p.image);
                handler.post(() -> {
                    if (isFinishing()) return;
                    productPhoto = image;
                    rain(p, closest);
                });
            }).start();
        } catch (Exception ignored) {
            scheduleAutoRetry(false);
        }
    }

    private void detachWebView(WebView web) {
        if (web == null) return;
        ViewGroup parent = (ViewGroup) web.getParent();
        if (parent != null) parent.removeView(web);
        web.setVisibility(View.GONE);
        web.setAlpha(0f);
        web.setLayerType(View.LAYER_TYPE_NONE, null);
    }

    private void showCaptcha() {
        SearchEngine engine = SearchService.engine;
        if (engine == null || engine.web == null) return;
        removeOverlay();
        removeCaptchaHost();

        detachWebView(engine.web);
        final WebView web = engine.web;
        web.setVisibility(View.VISIBLE);

        FrameLayout host = new FrameLayout(this);
        host.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        host.setClipChildren(true);
        host.setClipToOutline(true);
        host.setElevation(dp(24));
        host.setAlpha(0f);

        FrameLayout window = new FrameLayout(this);
        window.setClipChildren(true);
        window.setClipToOutline(true);
        window.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x00000000);
        bg.setCornerRadius(dp(18));
        window.setBackground(bg);

        web.setAlpha(0f);
        window.addView(web, new FrameLayout.LayoutParams(1280, 2400, Gravity.TOP | Gravity.LEFT));

        SliderMaskView mask = new SliderMaskView(this);
        mask.setClickable(false);
        mask.setFocusable(false);
        mask.setElevation(dp(14));
        window.addView(mask, new FrameLayout.LayoutParams(-1, -1));
        captchaMask = mask;

        TextView wait = text("در حال آماده‌سازی اسلایدر…", 13);
        wait.setGravity(Gravity.CENTER);
        wait.setElevation(dp(16));
        window.addView(wait, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(-1, dp(84), Gravity.CENTER);
        hostLp.topMargin = dp(170);
        hostLp.leftMargin = dp(24);
        hostLp.rightMargin = dp(24);

        host.addView(window, new FrameLayout.LayoutParams(-1, -1));
        root.addView(host, hostLp);
        captchaHost = host;

        vibrate(host, 1);
        host.animate().alpha(1f).setDuration(220).start();
        focusSlider(web, window, wait, host, 0);
    }

    private void removeCaptchaHost() {
        captchaMask = null;
        if (captchaHost == null) return;
        ViewGroup target = (captchaHost instanceof ViewGroup) ? (ViewGroup) captchaHost : null;
        captchaHost = null;
        if (target != null) {
            target.animate().cancel();
            SearchEngine engine = SearchService.engine;
            if (engine != null && engine.web != null) {
                detachWebView(engine.web);
            }
            root.removeView(target);
        }
    }

    private void dismiss() {
        SearchEngine engine = SearchService.engine;
        if (captchaShown && engine != null && engine.waitingForHuman) {
            captchaShown = false;
            handler.removeCallbacks(forceHideCaptchaAfterPass);
            removeCaptchaHost();
            closeOverlay();
            SearchService.stop(this);
            setSearchButtonState(false);
            return;
        }
        handler.removeCallbacks(forceHideCaptchaAfterPass);
        removeCaptchaHost();
        if (!productLocked) closeOverlay();
    }

    private void dismissLockedProductToHome() {
        productLocked = false;
        SearchService.unlockAndStop(this);
        setSearchButtonState(false);
        if (overlay == null) {
            melted = false;
            rainBackHomeViews();
            return;
        }
        final FrameLayout old = overlay;
        overlay = null;
        releaseBrowser();
        releasePage();
        View panel = old.getChildAt(0);
        if (panel != null && panel.getWidth() > 0 && panel.getHeight() > 0) {
            try {
                Bitmap shot = Bitmap.createBitmap(panel.getWidth(), panel.getHeight(), Bitmap.Config.ARGB_8888);
                panel.draw(new Canvas(shot));
                float x = panel.getLeft(), y = panel.getTop() + panel.getTranslationY();
                vibrate(panel, 2);
                panel.setVisibility(View.INVISIBLE);
                VaporView.play(root, shot, x, y);
            } catch (Exception ignored) {
            }
        }
        old.animate()
            .alpha(0f)
            .setDuration(260)
            .withEndAction(() -> {
                root.removeView(old);
                melted = false;
                rainBackHomeViews();
            })
            .start();
    }

    private void rainBackHomeViews() {
        final View[] views = {filters, searchButton};
        for (int i = 0; i < views.length; i++) {
            final View v = views[i];
            if (v == null) continue;
            v.animate().cancel();
            v.setVisibility(View.VISIBLE);
            v.setAlpha(0f);
            v.setTranslationY(-dp(200) - i * dp(40));
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(i * 70L)
                .setDuration(420L)
                .setInterpolator(new OvershootInterpolator(1.05f))
                .start();
        }
    }

    private void focusSlider(final WebView web, final FrameLayout window, final View wait,
            final View host, final int attempt) {
        handler.postDelayed(() -> {
            if (captchaHost != host || isFinishing()) return;
            web.evaluateJavascript(SearchEngine.ISOLATE_SLIDER_JS, value -> {
                if (captchaHost != host || isFinishing()) return;
                float w = window.getWidth(), h = window.getHeight();
                if (w <= 0 || h <= 0) {
                    focusSlider(web, window, wait, host, attempt + 1);
                    return;
                }
                try {
                    JSONArray r = new JSONArray(value);
                    float vw = (float) r.optDouble(4, 1280f);
                    float ratio = 1280f / Math.max(1f, vw);
                    float left = (float) r.getDouble(0) * ratio;
                    float top = (float) r.getDouble(1) * ratio;
                    float sw = Math.max(1f, (float) r.getDouble(2) * ratio);
                    float sh = Math.max(1f, (float) r.getDouble(3) * ratio);

                    float scale = Math.min((w * 0.96f) / sw, (h * 0.9f) / sh);
                    float cx = left + sw / 2f;
                    float cy = top + sh / 2f;
                    float tx = w / 2f - cx * scale;
                    float ty = h / 2f - cy * scale;
                    place(web, scale, tx, ty);
                    if (captchaMask != null) {
                        float sx = left * scale + tx;
                        float sy = top * scale + ty;
                        float holeW = Math.max(dp(180), sw * scale);
                        float holeH = Math.max(dp(54), sh * scale);
                        captchaMask.setHole(sx - dp(6), sy - dp(6), holeW + dp(12), holeH + dp(12), dp(16));
                    }
                    wait.setVisibility(View.GONE);
                } catch (Exception notYet) {
                    if (attempt > 8) {
                        float tx = 0f;
                        float ty = -dp(45);
                        place(web, w / 1280f, tx, ty);
                        if (captchaMask != null) {
                            captchaMask.setHole(dp(10), (h - dp(56)) / 2f, w - dp(20), dp(56), dp(16));
                        }
                        wait.setVisibility(View.GONE);
                    }
                }
                if (attempt < 12 || wait.getVisibility() == View.VISIBLE) {
                    focusSlider(web, window, wait, host, attempt + 1);
                }
            });
        }, 240);
    }

    private void place(View view, float scale, float x, float y) {
        view.setPivotX(0);
        view.setPivotY(0);
        view.setScaleX(scale);
        view.setScaleY(scale);
        view.setTranslationX(x);
        view.setTranslationY(y);
        view.setAlpha(1);
    }

    private void setMelted(final boolean away, boolean animate) {
        if (melting != null) {
            root.removeView(melting);
            melting = null;
        }
        melted = away;
        final View[] views = {filters};
        if (searchButton != null) {
            searchButton.setVisibility(View.VISIBLE);
            searchButton.setAlpha(1f);
            searchButton.setTranslationY(0f);
        }
        if (!animate || root.getWidth() == 0) {
            for (View v : views) {
                if (v == null) continue;
                v.animate().cancel();
                v.setTranslationY(0f);
                v.setAlpha(away ? 0f : 1f);
                v.setVisibility(away ? View.INVISIBLE : View.VISIBLE);
            }
            return;
        }
        if (!away) {
            if (filters != null) {
                filters.animate().cancel();
                filters.setVisibility(View.VISIBLE);
                filters.setAlpha(0f);
                filters.setTranslationY(-dp(180));
                filters.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(380L)
                    .setInterpolator(new OvershootInterpolator(1.05f))
                    .start();
            }
            return;
        }
        final MeltView water = new MeltView(this, root, views, false);
        melting = water;
        water.setElevation(dp(10));
        root.addView(water, new FrameLayout.LayoutParams(-1, -1));
        for (View v : views) {
            if (v != null) v.setVisibility(View.INVISIBLE);
        }
        water.start(() -> {
            if (melting != water) return;
            root.removeView(water);
            melting = null;
        });
    }

    private void rain(final Product p, final boolean closest) {
        productLocked = true;
        SearchService.stopAfterFound(this);
        setSearchButtonState(false);
        vibrate(root, 2);
        setMelted(true, false);
        pouring = true;
        showProduct(p, closest);
    }

    private boolean isProductUrl(String url) {
        return url != null && url.matches(".*[/]product(-detail)?[/].*[0-9]{6,}[.]html.*");
    }

    private void showProduct(final Product p, final boolean closest) {
        final Bitmap image = productPhoto;
        final LinearLayout box = vertical();
        box.setPadding(dp(2), dp(2), dp(2), dp(8));

        box.addView(gallery(p, image), new LinearLayout.LayoutParams(-1, dp(122)));

        String cleanTitle = (p.title == null || p.title.trim().isEmpty()
            || p.title.trim().matches("(?i)^(products?|product list|categories|alibaba)$"))
            ? "محصول انتخاب‌شده" : p.title.trim();
        TextView name = text(cleanTitle, 14.5f);
        name.setTextIsSelectable(true);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(6);
        nameLp.bottomMargin = dp(3);
        box.addView(name, nameLp);

        box.addView(compactBanner("قیمت هر عدد (خرید کم)", p.price > 0 ? "$" + p.price : "نامشخص"));
        box.addView(compactBanner("حداقل سفارش", p.moq > 0 ? p.moq + " عدد" : "نامشخص"));
        box.addView(compactBanner("سابقه تأمین‌کننده", p.years > 0 ? p.years + " سال" : "نامشخص"));

        String sizeText = (p.pack != null && !p.pack.isEmpty() ? "\u200E" + p.pack
            : (p.side > 0 ? "تا " + p.side + " cm" : "نامشخص"))
            + (p.weight > 0 ? " • " + p.weight + " kg" : "");
        box.addView(compactBanner("سایز و وزن بسته‌بندی", sizeText));

        final List<String[]> extraSpecs = collectExtraSpecs(p);
        final GlassLayout[] panelHolder = new GlassLayout[1];

        if (!extraSpecs.isEmpty()) {
            box.addView(moreDetailsSection(extraSpecs, panelHolder));
        }

        if (isProductUrl(p.url)) {
            TextView primaryBtn = pill("مشاهده صفحه محصول", () -> showPage(p, closest));
            primaryBtn.setBackground(glass(dp(18), 0xFFFFB26B, 0xFFFF9A3D));
            primaryBtn.setTextColor(INK);
            apply3dTextStyle(primaryBtn, false);
            LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) primaryBtn.getLayoutParams();
            pLp.topMargin = dp(10);
            box.addView(primaryBtn);

            TextView secondaryBtn = pill("باز کردن در اپ علی‌بابا", () -> openProduct(p.url));
            secondaryBtn.setBackground(glass(dp(18), 0xE6FFFFFF, 0xCCE6EBF0));
            secondaryBtn.setTextColor(INK);
            apply3dTextStyle(secondaryBtn, false);
            LinearLayout.LayoutParams sLp = (LinearLayout.LayoutParams) secondaryBtn.getLayoutParams();
            sLp.topMargin = dp(6);
            box.addView(secondaryBtn);
        } else {
            box.addView(text("لینک مستقیم محصول در دسترس نیست؛ جستجو را دوباره بزن.", 13));
        }

        final GlassLayout panel = showPanel(box, null, -2, true, false);
        panelHolder[0] = panel;
        panel.setBackground(glass(dp(26), 0xEEFFFFFF, 0xE2E6ECF2));
        FrameLayout.LayoutParams fitPanel = (FrameLayout.LayoutParams) panel.getLayoutParams();
        fitPanel.height = FrameLayout.LayoutParams.WRAP_CONTENT;
        fitPanel.setMargins(dp(20), dp(42), dp(20), dp(92));
        panel.setLayoutParams(fitPanel);

        if (!pouring) return;
        pouring = false;

        final FrameLayout layer = overlay;
        panel.setAlpha(0);
        panel.setVisibility(View.INVISIBLE);

        final int childCount = box.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = box.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(-dp(420) - i * dp(45));
        }

        panel.post(() -> {
            panel.animate().cancel();
            panel.setScaleX(1f);
            panel.setScaleY(1f);

            RectF vessel = new RectF(panel.getLeft(), panel.getTop(), panel.getRight(), panel.getBottom());
            final RainFillView water = new RainFillView(this, vessel);
            layer.addView(water, new FrameLayout.LayoutParams(-1, -1));

            water.start(() -> {
                panel.setAlpha(1f);
                panel.setVisibility(View.VISIBLE);
                rainInPopupParts(box);
                water.animate().alpha(0f).setDuration(360)
                    .withEndAction(() -> layer.removeView(water)).start();
            });
        });
    }

    private List<String[]> collectExtraSpecs(Product p) {
        List<String[]> list = new ArrayList<>();
        if (p.specs == null || p.specs.isEmpty()) return list;
        for (String line : p.specs.split("\n")) {
            int cut = line.indexOf(": ");
            if (cut <= 0) continue;
            String key = line.substring(0, cut).trim();
            String val = line.substring(cut + 2).trim();
            if (val.isEmpty() || key.matches("(?i).*(packag|gross|selling unit).*")) continue;
            list.add(new String[] {key, val});
        }
        return list;
    }

    private View moreDetailsSection(final List<String[]> specs, final GlassLayout[] panelHolder) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(-1, -2);
        wrapLp.topMargin = dp(8);
        wrap.setLayoutParams(wrapLp);

        final TextView toggle = new TextView(this);
        toggle.setText("جزئیات بیشتر  ▾");
        toggle.setTextSize(13.5f);
        toggle.setTextColor(INK);
        toggle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(toggle, false);
        toggle.setGravity(Gravity.CENTER);
        toggle.setPadding(dp(12), dp(7), dp(12), dp(7));
        toggle.setBackground(glass(dp(16), 0xE6FFFFFF, 0xCCE6EBF0));
        bouncy(toggle);
        wrap.addView(toggle, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout paper = new LinearLayout(this);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        paper.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable paperBg = new GradientDrawable();
        paperBg.setColor(0xF2FFFFFF);
        paperBg.setCornerRadius(dp(16));
        paperBg.setStroke(dp(1), 0xB8FFFFFF);
        paper.setBackground(paperBg);
        paper.setVisibility(View.GONE);

        for (String[] pair : specs) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            TextView k = new TextView(this);
            k.setText(pair[0] + ":");
            k.setTextSize(12);
            k.setTextColor(INK);
            k.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            apply3dTextStyle(k, false);

            TextView v = new TextView(this);
            v.setText(pair[1]);
            v.setTextSize(12);
            v.setTextColor(SPEC_BLUE);
            v.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            apply3dTextStyle(v, false);
            v.setGravity(Gravity.END);
            v.setPadding(dp(10), 0, 0, 0);

            row.addView(k, new LinearLayout.LayoutParams(-2, -2));
            row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
            paper.addView(row);
        }

        LinearLayout.LayoutParams paperLp = new LinearLayout.LayoutParams(-1, -2);
        paperLp.topMargin = dp(6);
        wrap.addView(paper, paperLp);

        toggle.setOnClickListener(v -> {
            vibrate(toggle, 0);
            if (paper.getVisibility() != View.VISIBLE) {
                paper.setVisibility(View.VISIBLE);
                toggle.setText("بستن جزئیات  ▴");
            } else {
                toggle.setText("جزئیات بیشتر  ▾");
                paper.setVisibility(View.GONE);
            }
        });

        return wrap;
    }

    private void rainInPopupParts(LinearLayout box) {
        int count = box.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = box.getChildAt(i);
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(i * 50L)
                .setDuration(420L)
                .setInterpolator(new OvershootInterpolator(1.04f))
                .start();
        }
    }

    private View gallery(Product p, Bitmap first) {
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToOutline(true);
        strip.setBackground(glass(dp(18), 0xCCFFFFFF, 0x99E6ECF2));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        strip.addView(row);

        List<String> sources = new ArrayList<>();
        if (p.images != null && !p.images.isEmpty()) {
            for (int i = 0; i < Math.min(p.images.size(), 4); i++) {
                sources.add(p.images.get(i));
            }
        }
        if (sources.isEmpty()) {
            if (first != null && !first.isRecycled()) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(first);
                iv.setClipToOutline(true);
                iv.setBackground(glass(dp(14), 0xFFFFFFFF, 0xFFFFFFFF));
                row.addView(iv, new LinearLayout.LayoutParams(dp(220), dp(110)));
            }
            return strip;
        }

        final ImageView[] views = new ImageView[sources.size()];
        for (int i = 0; i < sources.size(); i++) {
            ImageView view = new ImageView(this);
            view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.setBackground(glass(dp(14), 0xD8FFFFFF, 0xB8E6ECF2));
            view.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(160), dp(110));
            if (i > 0) lp.leftMargin = dp(8);
            row.addView(view, lp);
            views[i] = view;
        }

        new Thread(() -> {
            for (int i = 0; i < sources.size(); i++) {
                final ImageView view = views[i];
                final Bitmap picture = (i == 0 && first != null && !first.isRecycled())
                    ? first : Net.image(sources.get(i));
                handler.post(() -> {
                    if (isFinishing()) return;
                    if (picture != null && !picture.isRecycled()) view.setImageBitmap(picture);
                    else view.setVisibility(View.GONE);
                });
            }
        }).start();
        return strip;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void showPage(final Product p, final boolean closest) {
        if (!isProductUrl(p.url)) return;
        removeOverlay();
        final WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setUserAgentString(Net.PHONE_AGENT);
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://") && !url.startsWith("http://");
            }
        });
        LinearLayout box = vertical();
        box.setPadding(dp(8), 0, dp(8), dp(4));
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView backBtn = pill("بازگشت به مشخصات", () -> showProduct(p, closest));
        backBtn.setBackground(glass(dp(18), 0xFFFFB26B, 0xFFFF9A3D));
        apply3dTextStyle(backBtn, false);
        box.addView(backBtn);
        TextView appBtn = pill("باز کردن در اپ علی‌بابا", () -> openProduct(p.url));
        appBtn.setBackground(glass(dp(18), 0xE6FFFFFF, 0xCCE6EBF0));
        apply3dTextStyle(appBtn, false);
        box.addView(appBtn);
        GlassLayout panel = showPanel(box, null, -1, false, false);
        FrameLayout.LayoutParams fit = (FrameLayout.LayoutParams) panel.getLayoutParams();
        fit.setMargins(dp(18), dp(36), dp(18), dp(92));
        panel.setLayoutParams(fit);
        if (panel instanceof SwipeSheet) {
            SwipeSheet sheet = (SwipeSheet) panel;
            sheet.webView = web;
            sheet.edgeOnlySwipe = true;
        }
        box.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        page = web;
        web.loadUrl(p.url);
        closeSheets(web, 0);
    }

    private void closeSheets(final WebView web, final int attempt) {
        handler.postDelayed(() -> {
            if (page != web || attempt > 60) return;
            web.evaluateJavascript("(function(){"
                + "function tap(e){if(e){e.dispatchEvent(new MouseEvent('click',{bubbles:true,cancelable:true}));}}"
                + "var words=/open in app|app download|sign in|create account|continue with google|cookie|accept|agree/i;"
                + "document.querySelectorAll('div,section,aside,header,footer').forEach(function(el){"
                + "  if(el===document.body||el===document.documentElement) return;"
                + "  var st=getComputedStyle(el);"
                + "  if(st.position!=='fixed'&&st.position!=='sticky') return;"
                + "  var r=el.getBoundingClientRect();"
                + "  if(r.height<340 && words.test(el.innerText||'')){"
                + "    var xBtn=el.querySelector('[aria-label*=close i],[class*=close i],button,svg');"
                + "    if(xBtn && r.width<innerWidth*0.95) tap(xBtn);"
                + "    el.style.setProperty('display','none','important');"
                + "  }"
                + "});"
                + "document.querySelectorAll('button,[role=button],a').forEach(function(b){"
                + "  var t=(b.textContent||'').trim();"
                + "  if(/^(accept( all)?( cookies)?|allow all|got it|i agree|agree|close|×|x)$/i.test(t)) tap(b);"
                + "});"
                + "})()", null);
            closeSheets(web, attempt + 1);
        }, 200);
    }

    private void releasePage() {
        if (page == null) return;
        final WebView old = page;
        page = null;
        old.stopLoading();
        handler.postDelayed(() -> {
            if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
            old.destroy();
        }, 300);
    }

    private View compactBanner(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(glass(dp(13), 0xE6FFFFFF, 0xCCE6EBF0));
        row.setPadding(dp(12), dp(3), dp(12), dp(3));

        TextView leftValue = text(value, 12);
        leftValue.setTextDirection(View.TEXT_DIRECTION_LTR);
        leftValue.setTextColor(NAVY_SUBTLE);
        apply3dTextStyle(leftValue, false);
        leftValue.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        leftValue.setPadding(dp(2), dp(1), dp(8), dp(1));

        TextView rightLabel = text(label, 12);
        rightLabel.setTextDirection(View.TEXT_DIRECTION_RTL);
        rightLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        rightLabel.setPadding(dp(8), dp(1), dp(2), dp(1));

        row.addView(leftValue, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(rightLabel, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(30));
        lp.topMargin = dp(4);
        row.setLayoutParams(lp);
        return row;
    }

    private void addDropdown(LinearLayout parent, final int slot, String label, final String[] items) {
        TextView caption = text(label, 14);
        caption.setTextColor(0xFF061018);
        apply3dTextStyle(caption, false);
        caption.setAlpha(0.94f);
        caption.setPadding(dp(6), dp(2), dp(12), dp(4));
        parent.addView(caption);

        final TextView field = text(items[picked[slot]] + "  ▾", 16);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(14), 0, dp(18), 0);
        field.setBackground(glass(dp(20), 0xE6FFFFFF, 0xCCE6EBF0));
        field.setElevation(dp(4));
        bouncy(field);
        field.setOnClickListener(v -> openDropdown(slot, field, items));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        lp.bottomMargin = dp(4);
        parent.addView(field, lp);
    }

    private void openDropdown(final int slot, final TextView field, final String[] items) {
        vibrate(field, 0);
        closeDropdownPopup(false);

        final FrameLayout backdrop = new FrameLayout(this);
        backdrop.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        backdrop.setBackgroundColor(0x18000000);
        backdrop.setElevation(dp(22));
        backdrop.setOnClickListener(v -> closeDropdownPopup(true));
        dropdownOverlay = backdrop;

        final GlassLayout sheet = new GlassLayout(this);
        sheet.setPadding(dp(12), dp(12), dp(12), dp(12));
        sheet.setElevation(dp(24));
        sheet.setClipChildren(true);
        sheet.setClipToOutline(true);

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        final List<View> droplets = new ArrayList<>();
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView option = new TextView(this);
            option.setText(items[i] + (i == picked[slot] ? "  ✓" : ""));
            option.setTextSize(15);
            option.setTextColor(INK);
            option.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            apply3dTextStyle(option, false);
            option.setGravity(Gravity.CENTER);
            option.setPadding(dp(16), dp(11), dp(16), dp(11));
            option.setBackground(i == picked[slot]
                ? glass(dp(18), 0xE6FFC089, 0xCCFF9A3D)
                : glass(dp(18), 0xE6FFFFFF, 0xCCE6EBF0));

            option.setAlpha(0f);
            option.setTranslationY(-dp(28));
            option.setScaleY(0.84f);

            option.setOnClickListener(v -> {
                picked[slot] = index;
                field.setText(items[index] + "  ▾");
                vibrate(field, 0);
                closeDropdownPopup(true);
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) lp.topMargin = dp(6);
            list.addView(option, lp);
            droplets.add(option);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToOutline(true);
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        sheetLp.setMargins(dp(20), dp(48), dp(20), dp(48));
        sheet.setAlpha(0f);
        sheet.setScaleX(0.95f);
        sheet.setScaleY(0.95f);

        backdrop.addView(sheet, sheetLp);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));

        sheet.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .setInterpolator(new AccelerateDecelerateInterpolator())
            .start();

        for (int i = 0; i < droplets.size(); i++) {
            final View drop = droplets.get(i);
            drop.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleY(1f)
                .setStartDelay(i * 42L)
                .setDuration(260L)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();
        }
    }

    private void closeDropdownPopup(boolean animate) {
        if (dropdownOverlay == null) return;
        final FrameLayout old = dropdownOverlay;
        dropdownOverlay = null;
        if (!animate) {
            root.removeView(old);
            return;
        }
        old.animate()
            .alpha(0f)
            .translationY(-dp(10))
            .setDuration(140)
            .withEndAction(() -> root.removeView(old))
            .start();
    }

    private View arrow() {
        final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(dp(3));
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setColor(INK);
        return new View(this) {
            @Override
            protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                Path path = new Path();
                path.moveTo(x - dp(12), y + dp(4));
                path.lineTo(x, y - dp(5));
                path.lineTo(x + dp(12), y + dp(4));
                canvas.drawPath(path, pen);
            }
        };
    }

    private GlassLayout showPanel(View content, final View origin, int height, boolean scrolls, boolean animateOpen) {
        closeDropdownPopup(false);
        removeOverlay();
        overlay = new FrameLayout(this);
        overlay.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        overlay.setBackgroundColor(0x18000000);
        overlay.setElevation(dp(12));
        overlay.setOnClickListener(v -> {
            if (!captchaShown && !productLocked) closeOverlay();
        });
        final SwipeSheet panel = new SwipeSheet(this);
        panel.setClickable(true);
        if (height == -1 || !scrolls) panel.addView(arrow(), new LinearLayout.LayoutParams(-1, dp(30)));
        if (scrolls) {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(false);
            scroll.addView(content);
            panel.scroll = scroll;
            panel.addView(scroll, new LinearLayout.LayoutParams(-1, height == -1 ? 0 : -2,
                height == -1 ? 1 : 0));
        } else {
            panel.addView(content, new LinearLayout.LayoutParams(-1, -2));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, height, Gravity.CENTER);
        lp.setMargins(dp(20), dp(36), dp(20), dp(36));
        overlay.addView(panel, lp);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        if (!animateOpen) {
            overlay.setAlpha(1f);
            panel.setAlpha(1f);
            panel.setScaleX(1f);
            panel.setScaleY(1f);
            return panel;
        }

        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(140).start();
        return panel;
    }

    private void closeOverlay() {
        if (overlay == null) return;
        final FrameLayout old = overlay;
        overlay = null;
        releaseBrowser();
        releasePage();
        SearchEngine running = SearchService.engine;
        if (!productLocked && (running == null || !running.running) && !searchActiveRed) {
            setMelted(false, true);
        }
        old.animate().alpha(0f).setDuration(150).withEndAction(() -> root.removeView(old)).start();
    }

    private void removeOverlay() {
        if (overlay == null) return;
        releaseBrowser();
        releasePage();
        root.removeView(overlay);
        overlay = null;
    }

    private void releaseBrowser() {
        SearchEngine engine = SearchService.engine;
        if (engine != null && engine.web != null && engine.web.getParent() != null) {
            detachWebView(engine.web);
        }
    }

    private void vaporize(View panel) {
        if (overlay == null || panel.getWidth() == 0 || panel.getHeight() == 0) return;
        try {
            Bitmap shot = Bitmap.createBitmap(panel.getWidth(), panel.getHeight(), Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(shot));
            float x = panel.getLeft(), y = panel.getTop() + panel.getTranslationY();
            vibrate(panel, 2);
            panel.setVisibility(View.INVISIBLE);
            VaporView.play(root, shot, x, y);
        } catch (Exception ignored) {
        }
        dismiss();
    }

    private void setGlow(float target) {
        if (glow != null) glow.cancel();
        glow = ValueAnimator.ofFloat(glowLevel, target);
        glow.setDuration(400);
        glow.addUpdateListener(animation -> {
            glowLevel = (Float) animation.getAnimatedValue();
            if (searchButton != null) searchButton.invalidate();
        });
        glow.start();
    }

    @Override
    public void onBackPressed() {
        if (dropdownOverlay != null) {
            closeDropdownPopup(true);
        } else if (historyOverlay != null) {
            closeOrbHistoryPopup();
        } else if (captchaHost != null) {
            dismiss();
        } else if (productLocked && overlay != null) {
            dismissLockedProductToHome();
        } else if (overlay != null) {
            dismiss();
        } else if (melted && (searchActiveRed || (SearchService.engine != null && SearchService.engine.running))) {
            autoRetryCount = 0;
            handler.removeCallbacks(retrySearchRunnable);
            SearchService.stop(this);
            setSearchButtonState(false);
            setMelted(false, true);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (hover != null) hover.cancel();
        if (dayNight != null) dayNight.cancel();
        if (glow != null) glow.cancel();
        handler.removeCallbacksAndMessages(null);
        if (wallpaperBackdrop != null) {
            wallpaperBackdrop.onHostDestroy();
            wallpaperBackdrop = null;
        }
        if (isFinishing()) SearchService.stop(this);
        super.onDestroy();
    }

    private void openProduct(String url) {
        if (url == null || url.trim().isEmpty()) return;
        String clean = url.trim();
        if (clean.startsWith("//")) clean = "https:" + clean;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(clean));
            intent.setPackage(ALIBABA_APP);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            open(clean);
        }
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "مرورگری پیدا نشد", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout vertical() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private TextView text(String value, float size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        apply3dTextStyle(view, false);
        view.setPadding(dp(4), dp(2), dp(4), dp(4));
        return view;
    }

    private TextView pill(String label, final Runnable action) {
        TextView button = text(label, 14.5f);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(9), dp(10), dp(9));
        button.setBackground(glass(dp(20), 0xE6FFFFFF, 0xCCE6EBF0));
        bouncy(button);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        button.setLayoutParams(lp);
        return button;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bouncy(final View view) {
        view.setHapticFeedbackEnabled(true);
        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                vibrate(v, 0);
                v.animate().scaleX(0.96f).scaleY(0.92f)
                    .setStartDelay(0).setDuration(70).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(220)
                    .setInterpolator(new OvershootInterpolator(1.6f)).start();
            }
            return false;
        });
    }

    private GradientDrawable glass(int radius, int top, int bottom) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] {top, bottom});
        shape.setCornerRadius(radius);
        shape.setStroke(dp(1), 0xB8FFFFFF);
        return shape;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class SliderMaskView extends View {
        private final RectF hole = new RectF();
        private float holeRadius;
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SliderMaskView(Context context) {
            super(context);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dp(1));
            borderPaint.setColor(0x55FFFFFF);
        }

        void setHole(float left, float top, float width, float height, float radius) {
            hole.set(left, top, left + width, top + height);
            holeRadius = radius;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(0x00000000);
            if (!hole.isEmpty()) {
                canvas.drawRoundRect(hole, holeRadius, holeRadius, clearPaint);
                canvas.drawRoundRect(hole, holeRadius, holeRadius, borderPaint);
            }
        }
    }

    private class GlassLayout extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final RectF bounds = new RectF();
        private final RectF insetGlow = new RectF();
        private final int[] location = new int[2];

        GlassLayout(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(14), dp(10), dp(14), dp(12));
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (blurred == null || blurred.isRecycled()) {
                super.onDraw(canvas);
                return;
            }
            View top = getRootView();
            float scale = Math.max((float) top.getWidth() / blurred.getWidth(),
                (float) top.getHeight() / blurred.getHeight());
            getLocationInWindow(location);
            matrix.reset();
            matrix.setScale(scale, scale);
            matrix.postTranslate((top.getWidth() - blurred.getWidth() * scale) / 2 - location[0],
                (top.getHeight() - blurred.getHeight() * scale) / 2 - location[1]);
            BitmapShader shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            bounds.set(dp(1), dp(1), getWidth() - dp(1), getHeight() - dp(1));
            float radius = dp(28);

            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(shader);
            paint.setAlpha(42);
            canvas.drawRoundRect(bounds, radius, radius, paint);

            if (nightLevel > 0 && blurredNight != null && !blurredNight.isRecycled()) {
                BitmapShader night = new BitmapShader(blurredNight, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                night.setLocalMatrix(matrix);
                paint.reset();
                paint.setAntiAlias(true);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(night);
                paint.setAlpha(Math.round(42 * nightLevel));
                canvas.drawRoundRect(bounds, radius, radius, paint);
            }

            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                new int[] {0xEEFFFFFF, 0xC4F7FAFC, 0xD4EBF1F5}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(bounds, radius, radius, paint);

            insetGlow.set(bounds.left + dp(2), bounds.top + dp(2),
                bounds.right - dp(2), bounds.bottom - dp(2));
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(0x558AD8FF);
            canvas.drawRoundRect(insetGlow, Math.max(0, radius - dp(2)), Math.max(0, radius - dp(2)), paint);
        }
    }

    private class SwipeSheet extends GlassLayout {
        ScrollView scroll;
        WebView webView;
        boolean edgeOnlySwipe;
        private float downX, downY;
        private boolean dragging;
        private VelocityTracker speed;

        SwipeSheet(Context context) {
            super(context);
        }

        private boolean isEdgeOrHandle(float rawX, float rawY) {
            int[] place = new int[2];
            getLocationOnScreen(place);
            float localX = rawX - place[0];
            float localY = rawY - place[1];
            int w = getWidth();
            int h = getHeight();
            int edge = dp(28);
            boolean sideEdge = localX < edge || localX > w - edge;
            boolean topHandle = localY >= 0 && localY < dp(56);
            boolean bottomEdge = localY > h - dp(32) && localY <= h;
            return sideEdge || topHandle || bottomEdge;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
                dragging = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dy = e.getRawY() - downY;
                float dx = Math.abs(e.getRawX() - downX);
                int touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

                if (edgeOnlySwipe) {
                    if (isEdgeOrHandle(downX, downY) && -dy > touchSlop && -dy > dx * 1.15f) {
                        dragging = true;
                    }
                    return dragging;
                }

                if (productLocked) {
                    boolean atBottom = scroll == null || !scroll.canScrollVertically(1);
                    int[] place = new int[2];
                    getLocationOnScreen(place);
                    boolean onHandle = downY - place[1] < dp(56);
                    if ((onHandle || atBottom) && -dy > touchSlop && -dy > dx * 0.9f) {
                        dragging = true;
                    }
                } else {
                    int[] place = new int[2];
                    getLocationOnScreen(place);
                    boolean free = downY - place[1] < dp(56)
                        || (scroll != null && !scroll.canScrollVertically(1));
                    if (free && -dy > touchSlop && -dy > dx) dragging = true;
                }
            }
            return dragging;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (edgeOnlySwipe && !dragging && e.getActionMasked() != MotionEvent.ACTION_DOWN) {
                return false;
            }
            if (speed == null) speed = VelocityTracker.obtain();
            MotionEvent raw = MotionEvent.obtain(e);
            raw.setLocation(e.getRawX(), e.getRawY());
            speed.addMovement(raw);
            raw.recycle();
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dy = e.getRawY() - downY;
                if (productLocked) {
                    setTranslationY(dy < 0 ? dy : dy * 0.25f);
                    float progress = Math.min(1f, Math.max(0f, -dy / dp(320)));
                    setScaleX(1f - progress * 0.1f);
                    setScaleY(1f - progress * 0.1f);
                } else {
                    setTranslationY(Math.min(0, dy));
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                speed.computeCurrentVelocity(1000);
                float vy = speed.getYVelocity();
                boolean gone = action == MotionEvent.ACTION_UP && (getTranslationY() < -dp(110)
                    || (getTranslationY() < -dp(30) && vy < -dp(500)));
                speed.recycle();
                speed = null;
                boolean wasDragging = dragging;
                dragging = false;
                if (gone) {
                    vibrate(this, 2);
                    if (productLocked) dismissLockedProductToHome();
                    else vaporize(this);
                } else if (wasDragging) {
                    animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(250).start();
                }
            }
            return true;
        }
    }
}
