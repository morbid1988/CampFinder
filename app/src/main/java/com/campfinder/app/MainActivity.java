package com.campfinder.app;

import android.animation.AnimatorSet;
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

    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد"};
    private final int[] orderMaxValues = {1, 2, 3, 5};
    private final String[] markets = {
        "در بازار ایران وجود ندارد", "کمیاب است", "کارایی و قیمت کاملاً برتر"
    };
    private final int[] picked = {0, 0, 3, 0};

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
    private FrameLayout root, overlay, historyOverlay;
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
    private boolean historyCheapestFirst;

    private boolean pouring;
    private View filters;
    private boolean melted;
    private boolean productLocked;
    private MeltView melting;

    private final Runnable forceHideCaptchaAfterPass = () -> {
        captchaShown = false;
        removeCaptchaHost();
        SearchEngine engine = SearchService.engine;
        if (engine != null && engine.web != null) {
            try {
                engine.web.setAlpha(0f);
                engine.web.setVisibility(View.GONE);
            } catch (Exception ignored) {
            }
            SearchEngine.offscreen(engine.web);
        }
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
        SearchService.screen = null;
        releaseBrowser();
        removeCaptchaHost();
        if (captchaShown && !productLocked) removeOverlay();
        if (wallpaperBackdrop != null) wallpaperBackdrop.onHostPause();
        SensorManager sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensors != null) sensors.unregisterListener(tilt);
        super.onPause();
    }

    private class NeonButton extends TextView {
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);

        NeonButton(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (glowLevel > 0.01f) {
                int baseColor = searchActiveRed ? NEON_RED : ORANGE;
                float x = getWidth() / 2f;
                float y = searchActiveRed ? getHeight() * 0.52f : getHeight() * 0.68f;
                float radius = searchActiveRed ? getWidth() * 0.58f : getWidth() * 0.3f;
                int alpha = Math.round((searchActiveRed ? 245 : 230) * glowLevel) << 24;
                light.setShader(new RadialGradient(x, y, radius,
                    alpha | (baseColor & 0xFFFFFF), baseColor & 0xFFFFFF, Shader.TileMode.CLAMP));
                canvas.save();
                canvas.scale(1, searchActiveRed ? 0.55f : 0.24f, x, y);
                canvas.drawCircle(x, y, radius, light);
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        productLocked = false;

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
        column.setPadding(dp(16), dp(30), dp(16), dp(20));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        ImageView orb = new ImageView(this);
        orb.setImageResource(R.drawable.camp_orb);
        title = orb;
        LinearLayout.LayoutParams orbSize = new LinearLayout.LayoutParams(dp(170), dp(170));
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
        final int[] prices = SearchEngine.PRICES;
        String[] priceLabels = new String[prices.length];
        for (int i = 0; i < prices.length; i++) {
            priceLabels[i] = "تا " + prices[i] + " دلار";
        }
        addDropdown(filters, 0, "دسته‌بندی", SearchEngine.CATEGORIES);
        addDropdown(filters, 1, "حداکثر قیمت یک عدد", priceLabels);
        addDropdown(filters, 2, "حداقل سفارش", orderLabels);
        addDropdown(filters, 3, "وضعیت بازار ایران", markets);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(0, dp(12), 0, 0);
        column.addView(filters, fp);

        column.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));

        searchButton = new NeonButton(this);
        searchButton.setText("جستجو");
        searchButton.setTextSize(21);
        searchButton.setTextColor(INK);
        searchButton.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        searchButton.setShadowLayer(dp(3), dp(1), dp(3), 0x70000000);
        searchButton.setGravity(Gravity.CENTER);
        searchGlass = glass(dp(30), 0xC8FFFFFF, 0x99F3F6F9);
        searchButton.setBackground(searchGlass);
        searchButton.setElevation(dp(8));
        bouncy(searchButton);
        searchButton.setOnClickListener(v -> toggleSearch());
        column.addView(searchButton, new LinearLayout.LayoutParams(-1, dp(60)));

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
        searchButton.animate()
            .alpha(0.2f)
            .scaleX(0.96f)
            .scaleY(0.93f)
            .setDuration(140)
            .setInterpolator(new AccelerateDecelerateInterpolator())
            .withEndAction(() -> {
                searchButton.setText(nextLabel);
                searchButton.setTextColor(searching ? 0xFFFFFFFF : INK);
                if (searching) {
                    searchGlass = glass(dp(30), 0xB8FF3B5C, 0x99C81438);
                    searchGlass.setStroke(dp(2), 0xE6FF9EB0);
                } else {
                    searchGlass = glass(dp(30), 0xC8FFFFFF, 0x99F3F6F9);
                    searchGlass.setStroke(dp(1), 0xB8FFFFFF);
                }
                searchButton.setBackground(searchGlass);
                searchButton.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .setInterpolator(new OvershootInterpolator(1.1f))
                    .start();
            })
            .start();

        setGlow(searching ? 1f : 0f);
    }

    private void toggleSearch() {
        SearchEngine engine = SearchService.engine;
        boolean currentlySearching = searchActiveRed || (engine != null && engine.running);
        if (currentlySearching) {
            vibrate(searchButton, 1);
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

    private void openOrbHistoryPopup() {
        if (historyOverlay != null || closingHistory) return;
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
        historyOverlay = host;

        final MossValleyView mossBg = new MossValleyView(this);
        mossBg.setTag("mossBg");
        mossBg.setAlpha(0f);
        host.addView(mossBg, new FrameLayout.LayoutParams(-1, -1));

        final LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(10), dp(10), dp(10), dp(16));

        populateHistoryContent(listContainer);

        final ScrollView scroll = new ScrollView(this);
        scroll.setTag("historyScroll");
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setAlpha(0f);
        scroll.addView(listContainer);

        FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(-1, -1);
        scrollLp.setMargins(dp(28), dp(82), dp(28), dp(42));
        host.addView(scroll, scrollLp);

        final ImageView miniOrbClose = new ImageView(this);
        miniOrbClose.setTag("miniOrbClose");
        miniOrbClose.setImageResource(R.drawable.camp_orb);
        miniOrbClose.setScaleType(ImageView.ScaleType.CENTER_CROP);
        miniOrbClose.setElevation(dp(36));
        miniOrbClose.setAlpha(0f);
        miniOrbClose.setScaleX(0.4f);
        miniOrbClose.setScaleY(0.4f);
        bouncy(miniOrbClose);
        miniOrbClose.setOnClickListener(v -> closeOrbHistoryPopup());

        FrameLayout.LayoutParams miniLp = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP | Gravity.START);
        miniLp.topMargin = dp(40);
        miniLp.setMarginStart(dp(26));
        host.addView(miniOrbClose, miniLp);

        root.addView(host, new FrameLayout.LayoutParams(-1, -1));

        final float targetCenterX = root.getWidth() / 2f;
        final float targetCenterY = root.getHeight() * 0.52f;
        final float maxScale = Math.max(root.getWidth(), root.getHeight()) / (float) orbHomeWidth * 2.2f;

        final ImageView flyingOrb = new ImageView(this);
        flyingOrb.setImageResource(R.drawable.camp_orb);
        flyingOrb.setPivotX(orbHomeWidth / 2f);
        flyingOrb.setPivotY(orbHomeHeight / 2f);
        flyingOrb.setTranslationX(orbHomeCenterX - orbHomeWidth / 2f);
        flyingOrb.setTranslationY(orbHomeCenterY - orbHomeHeight / 2f);
        host.addView(flyingOrb, new FrameLayout.LayoutParams(orbHomeWidth, orbHomeHeight));
        title.setAlpha(0f);

        ValueAnimator morph = ValueAnimator.ofFloat(0f, 1f);
        morph.setDuration(780);
        morph.setInterpolator(new AccelerateDecelerateInterpolator());
        morph.addUpdateListener(anim -> {
            float p = (Float) anim.getAnimatedValue();
            float moveP = Math.min(1f, p / 0.55f);
            float smoothMove = moveP * moveP * (3f - 2f * moveP);
            float growP = Math.max(0f, Math.min(1f, (p - 0.12f) / 0.88f));
            float smoothGrow = growP * growP * (3f - 2f * growP);

            float cx = orbHomeCenterX + (targetCenterX - orbHomeCenterX) * smoothMove;
            float cy = orbHomeCenterY + (targetCenterY - orbHomeCenterY) * smoothMove;
            float sc = 1f + (maxScale - 1f) * smoothGrow;

            flyingOrb.setTranslationX(cx - orbHomeWidth / 2f);
            flyingOrb.setTranslationY(cy - orbHomeHeight / 2f);
            flyingOrb.setScaleX(sc);
            flyingOrb.setScaleY(sc);
            flyingOrb.setAlpha(Math.max(0f, 1f - smoothGrow * 1.15f));

            mossBg.setHoleProgress(smoothGrow);
            mossBg.setAlpha(Math.min(1f, smoothGrow * 1.3f));
        });
        AnimatorSet set = new AnimatorSet();
        set.playTogether(morph);
        set.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                host.removeView(flyingOrb);
                scroll.animate().alpha(1f).setDuration(240).start();
                miniOrbClose.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).start();
            }
        });
        set.start();
    }

    private void populateHistoryContent(final LinearLayout container) {
        container.removeAllViews();

        TextView header = text("آرشیو محصولات (حذف خودکار غیرستاره‌دارها پس از ۷ روز)", 13);
        header.setGravity(Gravity.CENTER);
        header.setTextColor(0xFFFFFFFF);
        container.addView(header);

        LinearLayout sortRow = new LinearLayout(this);
        sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sortRowLp = new LinearLayout.LayoutParams(-1, -2);
        sortRowLp.topMargin = dp(8);
        sortRowLp.bottomMargin = dp(6);
        sortRow.setLayoutParams(sortRowLp);

        TextView newestBtn = sortChip("جدیدترین", !historyCheapestFirst, () -> {
            historyCheapestFirst = false;
            populateHistoryContent(container);
        });
        TextView cheapBtn = sortChip("ارزان‌ترین", historyCheapestFirst, () -> {
            historyCheapestFirst = true;
            populateHistoryContent(container);
        });
        sortRow.addView(newestBtn);
        View spacer = new View(this);
        sortRow.addView(spacer, new LinearLayout.LayoutParams(dp(10), 1));
        sortRow.addView(cheapBtn);
        container.addView(sortRow);

        List<HistoryStore.Entry> entries = HistoryStore.loadSorted(this, historyCheapestFirst);
        if (entries.isEmpty()) {
            TextView empty = text("هنوز محصولی در بازهٔ ۷ روز اخیر ثبت نشده است.", 14);
            empty.setGravity(Gravity.CENTER);
            empty.setTextColor(0xFFE6F0E6);
            empty.setPadding(dp(8), dp(24), dp(8), dp(12));
            container.addView(empty);
        } else {
            for (HistoryStore.Entry entry : entries) {
                container.addView(historyCard(entry, container));
            }
        }
    }

    private TextView sortChip(String label, boolean active, Runnable onClick) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(12);
        chip.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        chip.setTextColor(active ? INK : 0xFFEAF5EA);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), dp(6), dp(14), dp(6));
        chip.setBackground(active
            ? glass(dp(14), 0xFFFFC089, 0xFFFF9A3D)
            : glass(dp(14), 0x552E4E28, 0x551E381B));
        bouncy(chip);
        chip.setOnClickListener(v -> onClick.run());
        return chip;
    }

    @SuppressLint("ClickableViewAccessibility")
    private View historyCard(final HistoryStore.Entry entry, final LinearLayout container) {
        final LinearLayout card = new LinearLayout(this);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(glass(dp(18), 0xF0FFFFFF, 0xDCE6EBF0));
        card.setPadding(dp(10), dp(10), dp(10), dp(11));

        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(glass(dp(12), 0xFFFFFFFF, 0xFFE6ECF2));
        thumb.setClipToOutline(true);
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(78), dp(78));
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
        name.setTextSize(13);
        name.setTextColor(INK);
        name.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView starBtn = new TextView(this);
        starBtn.setText(entry.starred ? "★" : "☆");
        starBtn.setTextSize(20);
        starBtn.setTextColor(entry.starred ? ORANGE : 0xFF8A99A4);
        starBtn.setPadding(dp(6), 0, dp(2), 0);
        bouncy(starBtn);
        starBtn.setOnClickListener(v -> {
            vibrate(starBtn, 0);
            HistoryStore.toggleStar(this, entry.id);
            populateHistoryContent(container);
        });
        topRow.addView(starBtn);
        info.addView(topRow);

        String priceLine = entry.priceText;
        if (!entry.moqText.isEmpty()) priceLine += "  •  حداقل: " + entry.moqText;
        TextView priceView = new TextView(this);
        priceView.setText(priceLine);
        priceView.setTextSize(14);
        priceView.setTextColor(PRICE_GREEN);
        priceView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        priceView.setPadding(0, dp(3), 0, 0);
        info.addView(priceView);

        StringBuilder supplier = new StringBuilder();
        if (entry.supplierYears > 0) supplier.append(entry.supplierYears).append(" سال سابقه");
        if (entry.goldSupplier) {
            if (supplier.length() > 0) supplier.append("  •  ");
            supplier.append("Gold");
        }
        if (supplier.length() > 0) {
            TextView supView = new TextView(this);
            supView.setText(supplier.toString());
            supView.setTextSize(11);
            supView.setTextColor(entry.goldSupplier ? GOLD_COLOR : NAVY_SUBTLE);
            supView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            supView.setPadding(0, dp(2), 0, 0);
            info.addView(supView);
        }

        if (!entry.packageInfo.isEmpty()) {
            TextView packView = new TextView(this);
            packView.setText("بسته: \u200E" + entry.packageInfo);
            packView.setTextSize(11);
            packView.setTextColor(0xFF425461);
            packView.setPadding(0, dp(1), 0, 0);
            info.addView(packView);
        }

        TextView timeView = new TextView(this);
        String rem = entry.remainingDaysText();
        timeView.setText(entry.relativeTimeText() + (rem.isEmpty() ? "" : "  •  " + rem));
        timeView.setTextSize(10);
        timeView.setTextColor(entry.starred ? ORANGE : 0xFF5D6F7B);
        timeView.setPadding(0, dp(2), 0, dp(4));
        info.addView(timeView);

        TextView openBtn = new TextView(this);
        openBtn.setText("مشاهده در علی‌بابا");
        openBtn.setTextSize(12);
        openBtn.setTextColor(INK);
        openBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        openBtn.setBackground(glass(dp(14), 0xFFFFB26B, 0xFFFF9A3D));
        openBtn.setOnClickListener(v -> openProduct(entry.productUrl));
        info.addView(openBtn, new LinearLayout.LayoutParams(-2, -2));

        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        final float[] downX = {0f};
        final boolean[] swiping = {false};
        card.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                downX[0] = e.getRawX();
                swiping[0] = false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - downX[0];
                if (Math.abs(dx) > dp(24)) {
                    swiping[0] = true;
                    card.setTranslationX(dx);
                    card.setAlpha(Math.max(0.25f, 1f - Math.abs(dx) / dp(280)));
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                float dx = e.getRawX() - downX[0];
                if (swiping[0] && Math.abs(dx) > dp(120)) {
                    vibrate(card, 1);
                    float targetX = dx > 0 ? dp(400) : -dp(400);
                    card.animate().translationX(targetX).alpha(0f).setDuration(220)
                        .withEndAction(() -> {
                            HistoryStore.remove(this, entry.id);
                            populateHistoryContent(container);
                        }).start();
                    return true;
                }
                card.animate().translationX(0f).alpha(1f).setDuration(180).start();
            }
            return false;
        });

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(8);
        card.setLayoutParams(cardLp);
        return card;
    }

    private void closeOrbHistoryPopup() {
        if (historyOverlay == null || closingHistory) return;
        closingHistory = true;
        vibrate(title, 0);

        final FrameLayout host = historyOverlay;
        View scroll = host.findViewWithTag("historyScroll");
        View miniOrb = host.findViewWithTag("miniOrbClose");
        final MossValleyView mossBg = (MossValleyView) host.findViewWithTag("mossBg");

        if (scroll != null) scroll.animate().alpha(0f).setDuration(180).start();
        if (miniOrb != null) miniOrb.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(180).start();

        float startCenterX = root.getWidth() / 2f;
        float startCenterY = root.getHeight() * 0.52f;
        float startScale = Math.max(root.getWidth(), root.getHeight()) / (float) Math.max(1, orbHomeWidth) * 2.2f;

        final ImageView returningOrb = new ImageView(this);
        returningOrb.setImageResource(R.drawable.camp_orb);
        returningOrb.setPivotX(orbHomeWidth / 2f);
        returningOrb.setPivotY(orbHomeHeight / 2f);
        returningOrb.setTranslationX(startCenterX - orbHomeWidth / 2f);
        returningOrb.setTranslationY(startCenterY - orbHomeHeight / 2f);
        returningOrb.setScaleX(startScale);
        returningOrb.setScaleY(startScale);
        returningOrb.setAlpha(0.15f);
        host.addView(returningOrb, new FrameLayout.LayoutParams(orbHomeWidth, orbHomeHeight));

        ValueAnimator reverse = ValueAnimator.ofFloat(0f, 1f);
        reverse.setDuration(720);
        reverse.setInterpolator(new AccelerateDecelerateInterpolator());
        reverse.addUpdateListener(anim -> {
            float p = (Float) anim.getAnimatedValue();
            float shrinkP = Math.min(1f, p / 0.72f);
            float moveP = p <= 0.42f ? 0f : (p - 0.42f) / 0.58f;
            float inv = 1f - shrinkP;

            float cx = startCenterX + (orbHomeCenterX - startCenterX) * moveP;
            float cy = startCenterY + (orbHomeCenterY - startCenterY) * moveP;
            float sc = 1f + (startScale - 1f) * inv;

            returningOrb.setTranslationX(cx - orbHomeWidth / 2f);
            returningOrb.setTranslationY(cy - orbHomeHeight / 2f);
            returningOrb.setScaleX(sc);
            returningOrb.setScaleY(sc);
            returningOrb.setAlpha(Math.min(1f, 0.15f + p * 0.95f));

            if (mossBg != null) {
                mossBg.setHoleProgress(inv);
                mossBg.setAlpha(Math.max(0f, 1f - shrinkP * 1.15f));
            }
        });
        reverse.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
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
            }
        });
        reverse.start();
    }

    /** Natural moss, fern & mushroom frame without repeating orb tile artifacts. */
    private class MossValleyView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF hole = new RectF();
        private final Path leaf = new Path();
        private float holeProgress;

        MossValleyView(Context context) {
            super(context);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }

        void setHoleProgress(float progress) {
            holeProgress = Math.max(0f, Math.min(1f, progress));
            invalidate();
        }

        private void drawMushroom(Canvas c, float cx, float cy, float r, int capColor) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(0xFFF4E6CF);
            c.drawRoundRect(cx - r * 0.35f, cy, cx + r * 0.35f, cy + r * 0.95f, r * 0.25f, r * 0.25f, paint);
            paint.setColor(capColor);
            RectF cap = new RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 0.42f);
            c.drawArc(cap, 180, 180, true, paint);
            paint.setColor(0xDDFDF8EE);
            c.drawCircle(cx - r * 0.38f, cy - r * 0.22f, r * 0.14f, paint);
            c.drawCircle(cx + r * 0.28f, cy - r * 0.3f, r * 0.11f, paint);
        }

        private void drawLeaf(Canvas c, float x, float y, float size, float angle, int color) {
            c.save();
            c.translate(x, y);
            c.rotate(angle);
            leaf.reset();
            leaf.moveTo(0, 0);
            leaf.quadTo(-size * 0.48f, -size * 0.5f, 0, -size);
            leaf.quadTo(size * 0.48f, -size * 0.5f, 0, 0);
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(color);
            c.drawPath(leaf, paint);
            c.restore();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                new int[] {0xF219331E, 0xF025492B, 0xF2132917}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);

            float targetLeft = dp(18);
            float targetTop = dp(64);
            float targetRight = w - dp(18);
            float targetBottom = h - dp(32);
            float cx = w / 2f;
            float cy = h * 0.52f;
            float p = holeProgress;

            hole.set(
                cx - (cx - targetLeft) * p,
                cy - (cy - targetTop) * p,
                cx + (targetRight - cx) * p,
                cy + (targetBottom - cy) * p
            );
            canvas.drawRoundRect(hole, dp(28), dp(28), clearPaint);

            // Soft moss border around the cutout
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(12) * p);
            paint.setColor(0xE0325E30);
            canvas.drawRoundRect(hole, dp(28), dp(28), paint);

            paint.setStrokeWidth(dp(3) * p);
            paint.setColor(0xCC6D9E4F);
            canvas.drawRoundRect(hole, dp(28), dp(28), paint);

            if (p > 0.35f) {
                float a = Math.min(1f, (p - 0.35f) / 0.65f);
                // Top foliage
                drawLeaf(canvas, dp(52), targetTop + dp(4), dp(28) * a, -32, 0xE63D7035);
                drawLeaf(canvas, dp(72), targetTop + dp(2), dp(22) * a, 18, 0xE65D9645);
                drawLeaf(canvas, w - dp(56), targetTop + dp(4), dp(28) * a, 28, 0xE63D7035);
                drawLeaf(canvas, w - dp(76), targetTop + dp(2), dp(22) * a, -20, 0xE66AA44D);
                // Corner mushrooms
                drawMushroom(canvas, dp(36), targetTop - dp(2), dp(14) * a, 0xFFC74A36);
                drawMushroom(canvas, w - dp(38), targetBottom - dp(10), dp(15) * a, 0xFFD96B3A);
                drawMushroom(canvas, dp(42), targetBottom - dp(8), dp(12) * a, 0xFFB85239);
            }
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
        dayNight.setDuration(2500);
        dayNight.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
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
            if (engine != null && engine.web != null) {
                try {
                    engine.web.setAlpha(0f);
                    engine.web.setVisibility(View.GONE);
                } catch (Exception ignored) {
                }
                SearchEngine.offscreen(engine.web);
            }
            handler.postDelayed(forceHideCaptchaAfterPass, 2000L);
        }

        String error = SearchService.saved(this).getString("error", null);
        if (error != null) {
            SearchService.saved(this).edit().remove("error").apply();
            setSearchButtonState(false);
            if (!productLocked && historyOverlay == null) {
                setMelted(false, true);
            }
            if (productLocked && overlay != null) return;
            LinearLayout box = vertical();
            box.addView(text(error, 16));
            showPanel(box, searchButton, -2);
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
                Toast.makeText(this,
                    "محصول یافت‌شده با شرط «" + orderLabels[picked[2]] + "» (حداقل سفارش: " + p.moq + ") همخوانی ندارد.",
                    Toast.LENGTH_LONG).show();
                setSearchButtonState(false);
                melted = false;
                rainBackHomeViews();
                return;
            }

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
        }
    }

    private void showCaptcha() {
        SearchEngine engine = SearchService.engine;
        if (engine == null || engine.web == null) return;
        removeOverlay();
        removeCaptchaHost();

        SearchEngine.offscreen(engine.web);
        final WebView web = engine.web;
        web.setVisibility(View.VISIBLE);

        FrameLayout host = new FrameLayout(this);
        host.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        host.setClipChildren(false);
        host.setClipToPadding(false);
        host.setElevation(dp(24));
        host.setAlpha(0f);

        FrameLayout window = new FrameLayout(this);
        window.setClipChildren(true);
        window.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x00000000);
        bg.setCornerRadius(dp(18));
        window.setBackground(bg);
        window.setElevation(0f);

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
        host.animate().alpha(1f).setDuration(280).start();
        focusSlider(web, window, wait, host, 0);
    }

    private void removeCaptchaHost() {
        captchaMask = null;
        if (captchaHost == null) return;
        ViewGroup target = (captchaHost instanceof ViewGroup) ? (ViewGroup) captchaHost : null;
        captchaHost = null;
        if (target != null) {
            target.animate().cancel();
            for (int i = 0; i < target.getChildCount(); i++) {
                View ch = target.getChildAt(i);
                ch.animate().cancel();
                ch.setAlpha(0f);
                ch.setVisibility(View.GONE);
            }
            SearchEngine engine = SearchService.engine;
            if (engine != null && engine.web != null && engine.web.getParent() != null) {
                ViewGroup parent = (ViewGroup) engine.web.getParent();
                if (parent == target || parent.getParent() == target) {
                    parent.removeView(engine.web);
                    engine.web.setAlpha(0f);
                    engine.web.setVisibility(View.GONE);
                }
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
        if (panel != null) {
            panel.animate()
                .translationY(-dp(900))
                .scaleX(0.86f)
                .scaleY(0.86f)
                .alpha(0f)
                .setDuration(320)
                .setInterpolator(new AccelerateInterpolator(1.35f))
                .start();
        }
        old.animate()
            .alpha(0f)
            .setDuration(320)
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
            v.setTranslationY(-dp(220) - i * dp(50));
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(i * 80L)
                .setDuration(480L)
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
                    if (attempt > 10) {
                        float tx = 0f;
                        float ty = -dp(45);
                        place(web, w / 1280f, tx, ty);
                        if (captchaMask != null) {
                            captchaMask.setHole(dp(10), (h - dp(56)) / 2f, w - dp(20), dp(56), dp(16));
                        }
                        wait.setVisibility(View.GONE);
                    }
                }
                if (attempt < 14 || wait.getVisibility() == View.VISIBLE) {
                    focusSlider(web, window, wait, host, attempt + 1);
                }
            });
        }, 350);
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

    /** Keeps searchButton visible and interactive while melting only the filter card during search. */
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
                    .setDuration(420L)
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

        box.addView(gallery(p, image), new LinearLayout.LayoutParams(-1, dp(132)));

        String cleanTitle = (p.title == null || p.title.trim().isEmpty()
            || p.title.trim().matches("(?i)^(products?|product list|categories|alibaba)$"))
            ? "محصول انتخاب‌شده" : p.title.trim();
        TextView name = text(cleanTitle, 15);
        name.setTextIsSelectable(true);
        name.setShadowLayer(dp(4), 0, dp(2), 0x66000000);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(8);
        nameLp.bottomMargin = dp(4);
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
            primaryBtn.setBackground(glass(dp(20), 0xFFFFB26B, 0xFFFF9A3D));
            primaryBtn.setTextColor(INK);
            LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) primaryBtn.getLayoutParams();
            pLp.topMargin = dp(12);
            box.addView(primaryBtn);

            TextView secondaryBtn = pill("باز کردن در اپ علی‌بابا", () -> openProduct(p.url));
            secondaryBtn.setBackground(glass(dp(20), 0xE6FFFFFF, 0xCCE6EBF0));
            secondaryBtn.setTextColor(INK);
            LinearLayout.LayoutParams sLp = (LinearLayout.LayoutParams) secondaryBtn.getLayoutParams();
            sLp.topMargin = dp(8);
            box.addView(secondaryBtn);
        } else {
            box.addView(text("لینک مستقیم محصول در دسترس نیست؛ جستجو را دوباره بزن.", 13));
        }

        final GlassLayout panel = showPanel(box, null, -1, true);
        panelHolder[0] = panel;
        panel.setBackground(glass(dp(28), 0xB8FFFFFF, 0x99E6ECF2));
        FrameLayout.LayoutParams fitPanel = (FrameLayout.LayoutParams) panel.getLayoutParams();
        fitPanel.height = FrameLayout.LayoutParams.MATCH_PARENT;
        fitPanel.setMargins(dp(22), dp(46), dp(22), dp(46));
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
            child.setTranslationY(-dp(540) - i * dp(55));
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
                water.animate().alpha(0f).setDuration(420)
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
        wrapLp.topMargin = dp(10);
        wrap.setLayoutParams(wrapLp);

        final TextView toggle = new TextView(this);
        toggle.setText("جزئیات بیشتر  ▾");
        toggle.setTextSize(14);
        toggle.setTextColor(INK);
        toggle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        toggle.setGravity(Gravity.CENTER);
        toggle.setPadding(dp(12), dp(8), dp(12), dp(8));
        toggle.setBackground(glass(dp(16), 0xE6FFFFFF, 0xCCE6EBF0));
        bouncy(toggle);
        wrap.addView(toggle, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout paper = new LinearLayout(this);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        paper.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable paperBg = new GradientDrawable();
        paperBg.setColor(0xE6FFFFFF);
        paperBg.setCornerRadius(dp(16));
        paperBg.setStroke(dp(1), 0xB8FFFFFF);
        paper.setBackground(paperBg);
        paper.setElevation(dp(8));
        paper.setVisibility(View.GONE);
        paper.setAlpha(0f);
        paper.setScaleY(0.15f);
        paper.setPivotY(0f);

        for (String[] pair : specs) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, dp(5));

            TextView k = new TextView(this);
            k.setText(pair[0] + ":");
            k.setTextSize(12);
            k.setTextColor(INK);
            k.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            k.setShadowLayer(dp(3), 0, dp(2), 0x40000000);

            TextView v = new TextView(this);
            v.setText(pair[1]);
            v.setTextSize(12);
            v.setTextColor(SPEC_BLUE);
            v.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            v.setGravity(Gravity.END);
            v.setShadowLayer(dp(4), 0, dp(2), 0x550F4C81);
            v.setPadding(dp(10), 0, 0, 0);

            row.addView(k, new LinearLayout.LayoutParams(-2, -2));
            row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
            paper.addView(row);
        }

        LinearLayout.LayoutParams paperLp = new LinearLayout.LayoutParams(-1, -2);
        paperLp.topMargin = dp(8);
        wrap.addView(paper, paperLp);

        toggle.setOnClickListener(v -> {
            vibrate(toggle, 0);
            View panel = panelHolder[0];
            if (paper.getVisibility() != View.VISIBLE) {
                paper.setVisibility(View.VISIBLE);
                toggle.setText("بستن جزئیات  ▴");
                if (panel != null) {
                    panel.animate().cancel();
                    panel.animate()
                        .scaleX(1.02f)
                        .scaleY(1.01f)
                        .setDuration(360)
                        .setInterpolator(new AccelerateDecelerateInterpolator())
                        .withEndAction(() -> panel.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(260)
                            .setInterpolator(new OvershootInterpolator(0.85f))
                            .start())
                        .start();
                }
                paper.animate().cancel();
                paper.animate()
                    .alpha(1f)
                    .scaleY(1f)
                    .setDuration(420)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .start();
            } else {
                toggle.setText("جزئیات بیشتر  ▾");
                paper.animate().cancel();
                paper.animate()
                    .alpha(0f)
                    .scaleY(0.15f)
                    .setDuration(300)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .withEndAction(() -> paper.setVisibility(View.GONE))
                    .start();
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
                .setStartDelay(i * 65L)
                .setDuration(520L)
                .setInterpolator(new OvershootInterpolator(1.06f))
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
                row.addView(iv, new LinearLayout.LayoutParams(dp(220), dp(118)));
            }
            return strip;
        }

        final ImageView[] views = new ImageView[sources.size()];
        for (int i = 0; i < sources.size(); i++) {
            ImageView view = new ImageView(this);
            view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.setBackground(glass(dp(14), 0xD8FFFFFF, 0xB8E6ECF2));
            view.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(168), dp(118));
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
        backBtn.setBackground(glass(dp(20), 0xFFFFB26B, 0xFFFF9A3D));
        box.addView(backBtn);
        TextView appBtn = pill("باز کردن در اپ علی‌بابا", () -> openProduct(p.url));
        appBtn.setBackground(glass(dp(20), 0xE6FFFFFF, 0xCCE6EBF0));
        box.addView(appBtn);
        GlassLayout panel = showPanel(box, null, -1, false);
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
            if (page != web || attempt > 40) return;
            web.evaluateJavascript("(function(){"
                + "function tap(e){if(e){e.dispatchEvent(new MouseEvent('click',{bubbles:true,cancelable:true}));}}"
                + "var l=document.querySelectorAll('h1,h2,h3,h4,div,span,p');"
                + "for(var i=0;i<l.length;i++){"
                + "  var txt=(l[i].textContent||'').trim();"
                + "  if(!/sign in or create account|continue with google/i.test(txt)) continue;"
                + "  var box=l[i];"
                + "  for(var k=0;k<6&&box.parentElement&&box.parentElement!==document.body;k++){"
                + "    var r=box.getBoundingClientRect();"
                + "    if(r.height>180&&r.width>innerWidth*0.7) break;"
                + "    box=box.parentElement;"
                + "  }"
                + "  var closeBtn=box.querySelector('[class*=close i],[aria-label*=close i],svg,button');"
                + "  if(closeBtn) tap(closeBtn);"
                + "  var rr=l[i].getBoundingClientRect();"
                + "  if(rr.width&&rr.top>=0&&rr.top<=innerHeight){"
                + "    tap(document.elementFromPoint(innerWidth*0.91,rr.top+rr.height/2));"
                + "  }"
                + "  box.style.setProperty('display','none','important');"
                + "}"
                + "document.querySelectorAll('button,[role=button]').forEach(function(b){"
                + "  if(/^(accept( all)?( cookies)?|allow all|got it|i agree|close|×|x)$/i.test((b.textContent||'').trim())) tap(b);"
                + "});"
                + "})()", null);
            closeSheets(web, attempt + 1);
        }, 450);
    }

    private void releasePage() {
        if (page == null) return;
        final WebView old = page;
        page = null;
        old.stopLoading();
        handler.postDelayed(() -> {
            if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
            old.destroy();
        }, 400);
    }

    private View compactBanner(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(glass(dp(13), 0xE6FFFFFF, 0xCCE6EBF0));
        row.setPadding(dp(10), dp(3), dp(10), dp(3));

        TextView rightLabel = text(label, 12);
        rightLabel.setPadding(dp(2), dp(1), dp(2), dp(1));

        TextView leftValue = text(value, 12);
        leftValue.setTextColor(NAVY_SUBTLE);
        leftValue.setGravity(Gravity.START);
        leftValue.setPadding(dp(2), dp(1), dp(2), dp(1));

        row.addView(rightLabel, new LinearLayout.LayoutParams(-2, -2));
        row.addView(leftValue, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(30));
        lp.topMargin = dp(4);
        row.setLayoutParams(lp);
        return row;
    }

    private void addDropdown(LinearLayout parent, final int slot, String label, final String[] items) {
        TextView caption = text(label, 14);
        caption.setTextColor(0xFF061018);
        caption.setAlpha(0.94f);
        caption.setShadowLayer(dp(2), 0, dp(1), 0x80FFFFFF);
        parent.addView(caption);

        final TextView field = text(items[picked[slot]] + "  ▾", 16);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(14), 0, dp(14), 0);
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
        LinearLayout box = vertical();
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            View option = pill(items[i], () -> {
                picked[slot] = index;
                field.setText(items[index] + "  ▾");
                vibrate(field, 0);
                closeOverlay();
            });
            if (i == picked[slot]) option.setBackground(glass(dp(22), 0xFFFFC089, 0xFFFF9A3D));
            option.setAlpha(0);
            option.setTranslationY(dp(28));
            option.setScaleX(0.7f);
            option.animate().alpha(1).translationY(0).scaleX(1).setStartDelay(160 + i * 45)
                .setDuration(420).setInterpolator(new OvershootInterpolator(2f)).start();
            box.addView(option);
        }
        showPanel(box, field, -2);
    }

    private GlassLayout showPanel(View content, final View origin, int height) {
        return showPanel(content, origin, height, true);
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

    private GlassLayout showPanel(View content, final View origin, int height, boolean scrolls) {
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
        if (height == -1 || !scrolls) panel.addView(arrow(), new LinearLayout.LayoutParams(-1, dp(32)));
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
        if (height == -1) {
            lp.setMargins(dp(18), dp(36), dp(18), dp(36));
        } else {
            lp.setMargins(dp(20), dp(36), dp(20), dp(36));
        }
        overlay.addView(panel, lp);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        overlay.setAlpha(0);
        overlay.animate().alpha(1).setDuration(220).start();
        panel.setScaleX(0.1f);
        panel.setScaleY(0.06f);
        panel.post(() -> {
            float x = panel.getWidth() / 2f;
            float y = 0;
            if (origin != null) {
                int[] from = new int[2];
                int[] base = new int[2];
                origin.getLocationInWindow(from);
                overlay.getLocationInWindow(base);
                x = from[0] - base[0] + origin.getWidth() / 2f - panel.getLeft();
                y = from[1] - base[1] + origin.getHeight() / 2f - panel.getTop();
                splash(from[0] - base[0] + origin.getWidth() / 2f,
                    from[1] - base[1] + origin.getHeight() / 2f);
            }
            panel.setPivotX(x);
            panel.setPivotY(y);
            panel.animate().scaleX(1).scaleY(1).setDuration(520)
                .setInterpolator(new OvershootInterpolator(1.6f)).start();
        });
        return panel;
    }

    private void splash(float x, float y) {
        final FrameLayout layer = overlay;
        for (int i = 0; i < 14; i++) {
            final View drop = drop();
            int size = dp(7 + random.nextInt(14));
            layer.addView(drop, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));
            drop.setTranslationX(x);
            drop.setTranslationY(y);
            double angle = i * Math.PI * 2 / 14;
            drop.animate().translationX(x + (float) Math.cos(angle) * dp(150))
                .translationY(y + (float) Math.sin(angle) * dp(110))
                .alpha(0).scaleX(0.3f).scaleY(0.3f).setDuration(520)
                .withEndAction(() -> layer.removeView(drop)).start();
        }
    }

    private void closeOverlay() {
        if (overlay == null) return;
        final FrameLayout old = overlay;
        overlay = null;
        releaseBrowser();
        releasePage();
        View panel = old.getChildAt(0);
        if (panel != null) {
            panel.animate().scaleX(0.1f).scaleY(0.05f).setStartDelay(0).setDuration(260)
                .setInterpolator(new AccelerateInterpolator()).start();
        }
        SearchEngine running = SearchService.engine;
        if (!productLocked && (running == null || !running.running) && !searchActiveRed) {
            setMelted(false, true);
        }
        old.animate().alpha(0).setDuration(280).withEndAction(() -> root.removeView(old)).start();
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
            SearchEngine.offscreen(engine.web);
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
        glow.setDuration(700);
        glow.addUpdateListener(animation -> {
            glowLevel = (Float) animation.getAnimatedValue();
            if (searchButton != null) searchButton.invalidate();
        });
        glow.start();
    }

    @Override
    public void onBackPressed() {
        if (historyOverlay != null) {
            closeOrbHistoryPopup();
        } else if (captchaHost != null) {
            dismiss();
        } else if (productLocked && overlay != null) {
            dismissLockedProductToHome();
        } else if (overlay != null) {
            dismiss();
        } else if (melted && (searchActiveRed || (SearchService.engine != null && SearchService.engine.running))) {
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

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        view.setShadowLayer(dp(4), dp(1), dp(3), 0x88000000);
        view.setPadding(dp(4), dp(2), dp(4), dp(5));
        return view;
    }

    private TextView pill(String label, final Runnable action) {
        TextView button = text(label, 15);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(11), dp(10), dp(11));
        button.setBackground(glass(dp(22), 0xE6FFFFFF, 0xCCE6EBF0));
        bouncy(button);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(7);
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
                v.animate().scaleX(0.96f).scaleY(0.9f).translationZ(-v.getElevation())
                    .setStartDelay(0).setDuration(80).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1).scaleY(1).translationZ(0).setStartDelay(0).setDuration(300)
                    .setInterpolator(new OvershootInterpolator(3f)).start();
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

    private View drop() {
        View view = new View(this);
        GradientDrawable water = glass(dp(20), 0xB8FFFFFF, 0x6699D8FF);
        water.setShape(GradientDrawable.OVAL);
        view.setBackground(water);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class SliderMaskView extends View {
        private final RectF hole = new RectF();
        private float holeRadius;
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix matrix = new Matrix();
        private final int[] location = new int[2];

        SliderMaskView(Context context) {
            super(context);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }

        void setHole(float left, float top, float width, float height, float radius) {
            hole.set(left, top, left + width, top + height);
            holeRadius = radius;
            invalidate();
        }

        private void drawBitmapLayer(Canvas canvas, Bitmap bmp, int alpha, float rw, float rh) {
            if (bmp == null || bmp.isRecycled() || alpha <= 0) return;
            float scale = Math.max(rw / bmp.getWidth(), rh / bmp.getHeight());
            matrix.reset();
            matrix.setScale(scale, scale);
            matrix.postTranslate(
                (rw - bmp.getWidth() * scale) / 2f - location[0],
                (rh - bmp.getHeight() * scale) / 2f - location[1]
            );
            BitmapShader shader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            bgPaint.reset();
            bgPaint.setAntiAlias(true);
            bgPaint.setFilterBitmap(true);
            bgPaint.setShader(shader);
            bgPaint.setAlpha(Math.min(255, Math.max(0, alpha)));
            canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            View top = getRootView();
            float rw = Math.max(1f, top.getWidth());
            float rh = Math.max(1f, top.getHeight());
            getLocationOnScreen(location);

            boolean hasDay = blurred != null && !blurred.isRecycled();
            boolean hasNight = blurredNight != null && !blurredNight.isRecycled();

            if (!hasDay && !hasNight) {
                canvas.drawColor(nightLevel > 0.5f ? 0xFF0B1A24 : 0xFFE8EEF2);
            } else {
                if (hasDay) drawBitmapLayer(canvas, blurred, 255, rw, rh);
                if (hasNight) {
                    int nightAlpha = hasDay ? Math.round(255f * nightLevel) : 255;
                    drawBitmapLayer(canvas, blurredNight, nightAlpha, rw, rh);
                }
            }

            if (!hole.isEmpty()) {
                canvas.drawRoundRect(hole, holeRadius, holeRadius, clearPaint);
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
            float radius = dp(30);

            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(shader);
            paint.setAlpha(48);
            canvas.drawRoundRect(bounds, radius, radius, paint);

            if (nightLevel > 0 && blurredNight != null && !blurredNight.isRecycled()) {
                BitmapShader night = new BitmapShader(blurredNight, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                night.setLocalMatrix(matrix);
                paint.reset();
                paint.setAntiAlias(true);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(night);
                paint.setAlpha(Math.round(48 * nightLevel));
                canvas.drawRoundRect(bounds, radius, radius, paint);
            }

            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                new int[] {0xE8FFFFFF, 0xB8F7FAFC, 0xCCEBF1F5}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(bounds, radius, radius, paint);

            insetGlow.set(bounds.left + dp(2), bounds.top + dp(2),
                bounds.right - dp(2), bounds.bottom - dp(2));
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(0x668AD8FF);
            canvas.drawRoundRect(insetGlow, Math.max(0, radius - dp(2)), Math.max(0, radius - dp(2)), paint);

            paint.setColor(0xE0FFFFFF);
            canvas.drawRoundRect(bounds, radius, radius, paint);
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
