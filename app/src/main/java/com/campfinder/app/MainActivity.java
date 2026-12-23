package com.campfinder.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.hardware.SensorManager;
import android.hardware.SensorEventListener;
import android.hardware.SensorEvent;
import android.hardware.Sensor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import android.content.pm.PackageManager;
import android.os.Build;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;

import java.util.Random;

public class MainActivity extends Activity implements SearchService.Screen {

    private static final String ALIBABA_APP = "com.alibaba.intl.android.apps.poseidon";
    private static final int INK = 0xFF0B1A24;
    private static final int ORANGE = 0xFFFF9A3D;
    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد"};
    private final String[] markets = {
        "در بازار ایران وجود ندارد", "کمیاب است", "کارایی و قیمت کاملاً برتر"
    };
    private final int[] picked = {0, 5, 3, 0};
    private Bitmap productPhoto;
    private boolean captchaShown;
    /** The phone-sized product page inside the popup, while it is open. */
    private WebView page;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Bitmap blurred, blurredNight;
    private ImageView nightBackground;
    /** 0 = day, 1 = night. The day picture stays opaque underneath; only the night one fades. */
    private float nightLevel;
    private ValueAnimator dayNight;
    private FrameLayout root, overlay;
    private LinearLayout column;
        private TextView searchButton;
    private GradientDrawable searchGlass;
    private ValueAnimator glow;
    private float glowLevel;
    private View title;
    private float floatX, floatY, aimX, aimY;
    private ValueAnimator hover;

    /** The phone only moves the target a little; the sphere follows it slowly, as if heavy. */
    private final SensorEventListener tilt = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float limit = dp(9); // about 1.5 mm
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
        Sensor gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (gyro != null) sensors.registerListener(tilt, gyro, SensorManager.SENSOR_DELAY_GAME);
        SearchService.screen = this;
        captchaShown = false;
        handler.post(this::refresh);
    }

    @Override
    protected void onPause() {
        SearchService.screen = null;
        releaseBrowser();
        if (captchaShown) removeOverlay();
        ((SensorManager) getSystemService(Context.SENSOR_SERVICE)).unregisterListener(tilt);
        super.onPause();
    }

    /** Search button: a soft orange neon light under the text, not a painted button. */
    private class NeonButton extends TextView {
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);

        NeonButton(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (glowLevel > 0.01f) {
                float x = getWidth() / 2f;
                float y = getHeight() * 0.68f;
                float radius = getWidth() * 0.3f;
                int alpha = Math.round(230 * glowLevel) << 24;
                light.setShader(new RadialGradient(x, y, radius,
                    alpha | (ORANGE & 0xFFFFFF), ORANGE & 0xFFFFFF, Shader.TileMode.CLAMP));
                canvas.save();
                canvas.scale(1, 0.24f, x, y);
                canvas.drawCircle(x, y, radius, light);
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        // A new launch never shows an old popup, unless it was opened from the result notification.
        if (SearchService.engine == null && !getIntent().getBooleanExtra("fromNotification", false)) {
            SearchService.saved(this).edit().clear().apply();
        }

        Bitmap photo = picture(R.drawable.forest_bg, 0xFF1E3A32);
        Bitmap nightPhoto = picture(R.drawable.forest_bg_night, 0xFF07121A);
        blurred = blur(photo);
        blurredNight = blur(nightPhoto);

        root = new FrameLayout(this);

        ImageView background = new ImageView(this);
        background.setImageBitmap(photo);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        nightBackground = new ImageView(this);
        nightBackground.setImageBitmap(nightPhoto);
        nightBackground.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(nightBackground, new FrameLayout.LayoutParams(-1, -1));
        // On launch show the right picture at once, without a fade.
        nightLevel = isDark(getResources().getConfiguration()) ? 1 : 0;
        nightBackground.setAlpha(nightLevel);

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
        column.addView(title);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        root.setClipChildren(false);

        GlassLayout filters = new GlassLayout(this);
        final int[] prices = SearchEngine.PRICES;
        String[] priceLabels = new String[prices.length];
        for (int i = 0; i < prices.length; i++) priceLabels[i] = "تا " + SearchEngine.PRICES[i] + " دلار";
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
        searchButton.setTypeface(searchButton.getTypeface(), android.graphics.Typeface.BOLD);
        searchButton.setShadowLayer(dp(3), dp(1), dp(3), 0x70000000);
        searchButton.setGravity(Gravity.CENTER);
        searchGlass = glass(dp(30), 0xD9FFFFFF, 0x8CFFFFFF);
        searchButton.setBackground(searchGlass);
        searchButton.setElevation(dp(8));
        bouncy(searchButton);
        searchButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startSearch();
            }
        });
        column.addView(searchButton, new LinearLayout.LayoutParams(-1, dp(60)));

        setContentView(root);

        hover = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        hover.setDuration(7000);
        hover.setRepeatCount(ValueAnimator.INFINITE);
        hover.setInterpolator(new android.view.animation.LinearInterpolator());
        hover.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float phase = (Float) animation.getAnimatedValue();
                floatX += (aimX - floatX) * 0.035f;
                floatY += (aimY - floatY) * 0.035f;
                title.setTranslationX(floatX);
                title.setTranslationY(floatY + (float) Math.sin(phase) * dp(4));
            }
        });
        hover.start();
    }

    // ---------- day and night ----------

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        fadeTo(isDark(config) ? 1 : 0);
    }

    private static boolean isDark(Configuration config) {
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Starts from the current level, so switching back halfway never jumps. */
    private void fadeTo(float target) {
        if (dayNight != null) dayNight.cancel();
        if (nightLevel == target) return;
        dayNight = ValueAnimator.ofFloat(nightLevel, target);
        dayNight.setDuration(2500);
        dayNight.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
        dayNight.addUpdateListener(animation -> {
            nightLevel = (Float) animation.getAnimatedValue();
            nightBackground.setAlpha(nightLevel);
            redraw(root);
        });
        dayNight.start();
    }

    /** The glass sheets paint their own blurred copy of the background, so they must follow. */
    private void redraw(View view) {
        if (view instanceof GlassLayout) view.invalidate();
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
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

    // ---------- search ----------

    private void startSearch() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        closeOverlay();
        captchaShown = false;
        if (SearchService.engine != null && SearchService.engine.waitingForHuman) {
            refresh();
            return;
        }
        SearchService.start(this, picked);
        setGlow(1);
    }

    /** Shows whatever the background search has reached. Nothing is written on the background. */
    @Override
    public void refresh() {
        SearchEngine engine = SearchService.engine;
        if (engine != null && engine.waitingForHuman) {
            if (!captchaShown) showCaptcha();
            captchaShown = true;
            return;
        }
        if (captchaShown) {
            captchaShown = false;
            closeOverlay();
        }
        setGlow(engine != null && engine.running ? 1 : 0);
        String error = SearchService.saved(this).getString("error", null);
        if (error != null) {
            SearchService.saved(this).edit().remove("error").apply();
            LinearLayout box = vertical();
            box.addView(text(error, 16));
            showPanel(box, searchButton, -2);
            return;
        }
        String json = SearchService.saved(this).getString("result", null);
        if (json == null) return;
        SearchService.saved(this).edit().remove("result").apply();
        try {
            final JSONObject o = new JSONObject(json);
            final Product p = Product.fromJson(o);
            final boolean closest = o.optBoolean("closest");
            new Thread(() -> {
                final Bitmap image = Net.image(p.image);
                handler.post(() -> {
                    if (isFinishing()) return;
                    productPhoto = image;
                    rain(p, closest);
                });
            }).start();
        } catch (Exception ignored) {
            // Damaged saved data: nothing to show.
        }
    }

    /** The product popup in its "human check" state: only the arrow and Alibaba's slider. */
    private void showCaptcha() {
        SearchEngine engine = SearchService.engine;
        if (engine == null) return;
        // Close any old popup first: closing one takes the browser back out of the popup.
        removeOverlay();
        SearchEngine.offscreen(engine.web);
        final android.webkit.WebView web = engine.web;
        LinearLayout box = vertical();
        box.addView(web, new LinearLayout.LayoutParams(-1, dp(360)));
        GlassLayout panel = showPanel(box, null, -2, false);
        final View popup = overlay;
        // The page was laid out off screen and can come up blank. Load it again at its real size.
        panel.postDelayed(() -> {
            if (overlay != popup) return;
            web.reload();
            focusSlider(web, popup, 0);
        }, 600);
    }

    /** Closing the human check by hand stops that search, so it never comes back by itself. */
    private void dismiss() {
        SearchEngine engine = SearchService.engine;
        if (captchaShown && engine != null && engine.waitingForHuman) {
            captchaShown = false;
            closeOverlay();
            SearchService.stop(this);
            setGlow(0);
            return;
        }
        closeOverlay();
    }

    /** Hides everything on the page except Alibaba's own slider and centres it in the popup. */
    private void focusSlider(final android.webkit.WebView web, final View popup, final int attempt) {
        handler.postDelayed(() -> {
            if (overlay != popup || web.getWidth() == 0 || attempt > 40) return;
            int width = Math.round(web.getWidth() / getResources().getDisplayMetrics().density);
            web.evaluateJavascript("(function(w){if(window.__fit)return true;"
                + "var m=document.querySelector('meta[name=viewport]');"
                + "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}"
                + "m.content='width='+w+',initial-scale=1';"
                + "var e=(" + SearchEngine.FIND_SLIDER + ")();if(!e)return false;window.__fit=1;"
                + "for(var n=e;n&&n!==document.body;n=n.parentElement){var p=n.parentElement;"
                + "for(var i=0;i<p.children.length;i++){if(p.children[i]!==n)p.children[i].style.visibility='hidden';}"
                + "n.style.transform='none';}"
                + "var c=e.style;c.visibility='visible';c.position='fixed';c.left='50%';c.top='50%';"
                + "c.transform='translate(-50%,-50%)';c.margin='0';c.maxWidth='100vw';c.zIndex='2147483647';"
                + "window.scrollTo(0,0);return true;})(" + width + ")", done -> {
                    if (!"true".equals(done)) focusSlider(web, popup, attempt + 1);
                });
        }, 500);
    }

    // ---------- result popup ----------

    private void rain(final Product p, final boolean closest) {
        Haptics.strong(this);
        for (int i = 0; i < 46; i++) {
            final View drop = drop();
            int w = dp(6 + random.nextInt(10));
            root.addView(drop, new FrameLayout.LayoutParams(w, w * 3 / 2));
            drop.setX(dp(20) + random.nextInt(Math.max(1, root.getWidth() - dp(40))));
            drop.setY(-dp(30));
            drop.setElevation(dp(20));
            drop.animate().y(root.getHeight() * (0.25f + random.nextFloat() * 0.5f))
                .alpha(0.2f).setStartDelay(random.nextInt(700)).setDuration(500 + random.nextInt(300))
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        root.removeView(drop);
                    }
                }).start();
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) showProduct(p, closest);
            }
        }, 900);
    }

    private void showProduct(final Product p, final boolean closest) {
        final Bitmap image = productPhoto;
        final int[] prices = SearchEngine.PRICES, orders = SearchEngine.ORDERS;
        final LinearLayout box = vertical();
        box.addView(gallery(p, image), new LinearLayout.LayoutParams(-1, dp(132)));
        TextView name = text(p.title, 15);
        name.setTextIsSelectable(true);
        box.addView(name);
        StringBuilder problems = new StringBuilder();
        if (!(p.price > 0 && p.price <= prices[picked[1]])) problems.append(" قیمت،");
        if (!(p.moq > 0 && p.moq <= orders[picked[2]])) problems.append(" حداقل سفارش،");
        if (p.years >= 0 && p.years <= 3) problems.append(" سابقه،");
        if (p.side >= 50) problems.append(" ابعاد،");
        if (p.weight >= 20) problems.append(" وزن،");
        StringBuilder unknown = new StringBuilder();
        if (p.years < 0) unknown.append(" سابقه،");
        if (p.side < 0) unknown.append(" ابعاد،");
        if (p.weight < 0) unknown.append(" وزن،");
        if (!p.gold) unknown.append(" Gold Supplier،");
        String verdict = closest && problems.length() > 0 ? "رد شرط:" + problems + " (نزدیک‌ترین مورد)"
            : unknown.length() > 0 ? "مشروط؛ خودت چک کن:" + unknown : "شرط‌های خوانده‌شده پاس شد؛ قبل از خرید در صفحه محصول تأیید کن";
        box.addView(info("قیمت هر عدد (خرید کم)", p.price > 0 ? "$" + p.price : "نامشخص"));
        box.addView(info("حداقل سفارش", p.moq > 0 ? p.moq + " عدد" : "نامشخص"));
        box.addView(info("سابقه تأمین‌کننده", p.years > 0 ? p.years + " سال" : "نامشخص"));
        box.addView(info("کارتن / وزن", (p.side > 0 ? "تا " + p.side + " cm" : "ابعاد نامشخص")
            + "  •  " + (p.weight > 0 ? p.weight + " kg" : "وزن نامشخص")));
        box.addView(text(verdict, 14));
        String code = "کد علی‌بابا: " + p.id()
            + (p.model.isEmpty() ? "" : "\nمدل: " + p.model)
            + (p.brand.isEmpty() ? "" : "\nبرند: " + p.brand)
            + (p.specs.isEmpty() ? "" : "\n" + p.specs);
        TextView details = text(code, 13);
        details.setTextIsSelectable(true);
        box.addView(details);
        for (final String[] link : p.links) {
            box.addView(pill("موجود در " + link[0] + " :\n" + shortLink(link[1]), () -> open(link[1])));
        }
        if (p.links.isEmpty() && p.unchecked.size() < 3) box.addView(text("در جاهای بررسی‌شده، معادل دقیق و موجود پیدا نشد", 14));
        if (!p.unchecked.isEmpty()) {
            box.addView(text("بررسی نشد (خطای اتصال یا مسدود بودن): "
                + android.text.TextUtils.join("، ", p.unchecked), 13));
        }
        box.addView(pill("مشاهده صفحه محصول", () -> showPage(p, closest)));
        box.addView(pill("جستجوی تصویری Google Lens", () ->
            open("https://lens.google.com/uploadbyurl?url=" + Uri.encode(p.image))));
        final GlassLayout panel = showPanel(box, null, -1);
        box.setScaleX(0);
        box.setScaleY(0);
        panel.post(new Runnable() {
            @Override
            public void run() {
                box.setPivotX(box.getWidth() / 2f);
                box.setPivotY(box.getHeight() / 2f);
                box.animate().scaleX(1).scaleY(1).setStartDelay(550).setDuration(650)
                    .setInterpolator(new OvershootInterpolator(1.2f)).start();
            }
        });
    }

    /** The pictures of the product page's swipe gallery, small and side by side. */
    private View gallery(Product p, Bitmap first) {
        android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(this);
        strip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        strip.addView(row);
        if (p.images.isEmpty()) {
            if (first != null) thumbnail(row).setImageBitmap(first);
            return strip;
        }
        final ImageView[] views = new ImageView[p.images.size()];
        for (int i = 0; i < views.length; i++) views[i] = thumbnail(row);
        new Thread(() -> {
            for (int i = 0; i < views.length; i++) {
                final ImageView view = views[i];
                final Bitmap picture = Net.image(p.images.get(i));
                handler.post(() -> {
                    if (picture != null) view.setImageBitmap(picture);
                    else view.setVisibility(View.GONE);
                });
            }
        }).start();
        return strip;
    }

    private ImageView thumbnail(LinearLayout row) {
        ImageView view = new ImageView(this);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setBackground(glass(dp(16), 0xB3FFFFFF, 0x73FFFFFF));
        view.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(124), dp(124));
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(view, lp);
        return view;
    }

    /** Alibaba's own product page in its phone layout, inside the same glass popup. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private void showPage(final Product p, final boolean closest) {
        removeOverlay();
        final WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setUserAgentString(Net.PHONE_AGENT);
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // The phone page tries to jump into apps; stay inside the popup.
                return !url.startsWith("https://") && !url.startsWith("http://");
            }
        });
        LinearLayout box = vertical();
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        box.addView(pill("بازگشت به مشخصات", () -> showProduct(p, closest)));
        box.addView(pill("باز کردن در اپ علی‌بابا", () -> openProduct(p.url)));
        showPanel(box, null, -1, false);
        box.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        page = web;
        web.loadUrl(p.url);
    }

    private void releasePage() {
        if (page == null) return;
        final WebView old = page;
        page = null;
        old.stopLoading();
        // Wait until the popup has finished closing.
        handler.postDelayed(() -> {
            if (old.getParent() != null) ((android.view.ViewGroup) old.getParent()).removeView(old);
            old.destroy();
        }, 400);
    }

    private static String shortLink(String url) {
        String s = Uri.decode(url).replaceFirst("^https?://(www\\.)?", "");
        return s.length() > 60 ? s.substring(0, 60) + "…" : s;
    }

    private View info(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setBackground(glass(dp(16), 0xB3FFFFFF, 0x73FFFFFF));
        row.setPadding(dp(12), dp(4), dp(12), dp(4));
        row.addView(text(label, 13), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        row.setLayoutParams(lp);
        return row;
    }

    // ---------- liquid dropdowns and popups ----------

    private void addDropdown(LinearLayout parent, final int slot, String label, final String[] items) {
        parent.addView(text(label, 13));
        final TextView field = text(items[picked[slot]] + "  ▾", 16);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(14), 0, dp(14), 0);
        field.setBackground(glass(dp(20), 0xCCFFFFFF, 0x80FFFFFF));
        field.setElevation(dp(4));
        bouncy(field);
        field.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDropdown(slot, field, items);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        lp.bottomMargin = dp(4);
        parent.addView(field, lp);
    }

    private void openDropdown(final int slot, final TextView field, final String[] items) {
        LinearLayout box = vertical();
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            View option = pill(items[i], new Runnable() {
                @Override
                public void run() {
                    picked[slot] = index;
                    field.setText(items[index] + "  ▾");
                    closeOverlay();
                }
            });
            if (i == picked[slot]) option.setBackground(glass(dp(22), 0xF2FFC089, 0xCCFF9A3D));
            option.setAlpha(0);
            option.setTranslationY(dp(28));
            option.setScaleX(0.7f);
            option.animate().alpha(1).translationY(0).scaleX(1).setStartDelay(160 + i * 45)
                .setDuration(420).setInterpolator(new OvershootInterpolator(2f)).start();
            box.addView(option);
        }
        showPanel(box, field, -2);
    }

    /** Every popup goes through here: a glass sheet that spreads out like liquid from "origin". */
    private GlassLayout showPanel(View content, final View origin, int height) {
        return showPanel(content, origin, height, true);
    }

    /** The upward arrow, drawn so that it sits exactly in the middle. */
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
                android.graphics.Path path = new android.graphics.Path();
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
        overlay.setBackgroundColor(0x55000000);
        overlay.setElevation(dp(12));
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // A stray tap must not cancel the human check; swipe up or Back does that.
                if (!captchaShown) closeOverlay();
            }
        });
        final SwipeSheet panel = new SwipeSheet(this);
        panel.setClickable(true);
        // The result popup and the human check carry the arrow; dropdowns do not.
        if (height == -1 || !scrolls) panel.addView(arrow(), new LinearLayout.LayoutParams(-1, dp(32)));
        if (scrolls) {
            ScrollView scroll = new ScrollView(this);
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

        overlay.setAlpha(0);
        overlay.animate().alpha(1).setDuration(220).start();
        panel.setScaleX(0.1f);
        panel.setScaleY(0.06f);
        panel.post(new Runnable() {
            @Override
            public void run() {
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
            }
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
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        layer.removeView(drop);
                    }
                }).start();
        }
    }

    private void closeOverlay() {
        if (overlay == null) return;
        final FrameLayout old = overlay;
        overlay = null;
        releaseBrowser();
        releasePage();
        View panel = old.getChildAt(0);
        panel.animate().scaleX(0.1f).scaleY(0.05f).setStartDelay(0).setDuration(260)
            .setInterpolator(new AccelerateInterpolator()).start();
        old.animate().alpha(0).setDuration(280).withEndAction(new Runnable() {
            @Override
            public void run() {
                root.removeView(old);
            }
        }).start();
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
        if (engine != null && engine.web.getParent() != null) SearchEngine.offscreen(engine.web);
    }

    /** Swipe up: the popup evaporates. */
    private void vaporize(View panel) {
        if (overlay == null || panel.getWidth() == 0 || panel.getHeight() == 0) return;
        Bitmap shot = Bitmap.createBitmap(panel.getWidth(), panel.getHeight(), Bitmap.Config.ARGB_8888);
        panel.draw(new Canvas(shot));
        float x = panel.getLeft(), y = panel.getTop() + panel.getTranslationY();
        Haptics.strong(this);
        panel.setVisibility(View.INVISIBLE);
        VaporView.play(root, shot, x, y);
        dismiss();
    }

    // ---------- helpers ----------

    private void setGlow(float target) {
        if (glow != null) glow.cancel();
        glow = ValueAnimator.ofFloat(glowLevel, target);
        glow.setDuration(700);
        glow.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                glowLevel = (Float) animation.getAnimatedValue();
                searchButton.invalidate();
            }
        });
        glow.start();
    }

    @Override
    public void onBackPressed() {
        if (overlay != null) {
            dismiss();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        hover.cancel();
        if (dayNight != null) dayNight.cancel();
        handler.removeCallbacksAndMessages(null);
        if (isFinishing()) SearchService.stop(this);
        super.onDestroy();
    }

    private void openProduct(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(ALIBABA_APP));
        } catch (ActivityNotFoundException e) {
            open(url);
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

    /** Dark text with a fixed soft shadow, so it seems to float above the glass. */
    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        view.setShadowLayer(dp(3), dp(1), dp(3), 0x70000000);
        view.setPadding(dp(4), dp(2), dp(4), dp(5));
        return view;
    }

    private TextView pill(String label, final Runnable action) {
        TextView button = text(label, 15);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(11), dp(10), dp(11));
        button.setBackground(glass(dp(22), 0xE6FFFFFF, 0x99FFFFFF));
        bouncy(button);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(7);
        button.setLayoutParams(lp);
        return button;
    }
    private void bouncy(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    Haptics.tap(v.getContext());
                    v.animate().scaleX(0.96f).scaleY(0.9f).translationZ(-v.getElevation())
                        .setStartDelay(0).setDuration(80).start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1).scaleY(1).translationZ(0).setStartDelay(0).setDuration(300)
                        .setInterpolator(new OvershootInterpolator(3f)).start();
                }
                return false;
            }
        });
    }

    private GradientDrawable glass(int radius, int top, int bottom) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] {top, bottom});
        shape.setCornerRadius(radius);
        shape.setStroke(dp(1), 0xF2FFFFFF);
        return shape;
    }

    private View drop() {
        View view = new View(this);
        GradientDrawable water = glass(dp(20), 0xF2FFFFFF, 0x8099D8FF);
        water.setShape(GradientDrawable.OVAL);
        view.setBackground(water);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Frosted "liquid glass" sheet: blurred background, milky tint and a bright rim. */
    private class GlassLayout extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final RectF bounds = new RectF();
        private final int[] location = new int[2];

        GlassLayout(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(14), dp(10), dp(14), dp(12));
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            View top = getRootView();
            float scale = Math.max((float) top.getWidth() / blurred.getWidth(),
                (float) top.getHeight() / blurred.getHeight());
            getLocationInWindow(location);
            matrix.setScale(scale, scale);
            matrix.postTranslate((top.getWidth() - blurred.getWidth() * scale) / 2 - location[0],
                (top.getHeight() - blurred.getHeight() * scale) / 2 - location[1]);
            BitmapShader shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            bounds.set(dp(1), dp(1), getWidth() - dp(1), getHeight() - dp(1));
            float radius = dp(30);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            paint.setShader(shader);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            if (nightLevel > 0) {
                BitmapShader night = new BitmapShader(blurredNight, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                night.setLocalMatrix(matrix);
                paint.setShader(night);
                paint.setAlpha(Math.round(255 * nightLevel));
                canvas.drawRoundRect(bounds, radius, radius, paint);
                paint.setColor(0xFF000000);
            }
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                new int[] {0xD9FFFFFF, 0x80FFFFFF, 0xA6E6F4FF}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(0xE6FFFFFF);
            canvas.drawRoundRect(bounds, radius, radius, paint);
        }
    }

    /** A glass popup that follows an upward swipe and evaporates when let go. */
    private class SwipeSheet extends GlassLayout {
        ScrollView scroll;
        private float downX, downY;
        private boolean dragging;
        private VelocityTracker speed;

        SwipeSheet(Context context) {
            super(context);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
                dragging = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float up = downY - e.getRawY();
                // With a web page inside, only the top strip swipes, so the page keeps its gestures.
                int[] place = new int[2];
                getLocationOnScreen(place);
                // The arrow strip always swipes; the rest only when there is nothing left to scroll.
                boolean free = downY - place[1] < dp(56)
                    || (scroll != null && !scroll.canScrollVertically(1));
                if (free && up > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                        && up > Math.abs(e.getRawX() - downX)) dragging = true;
            }
            return dragging;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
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
                setTranslationY(Math.min(0, e.getRawY() - downY));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                speed.computeCurrentVelocity(1000);
                boolean gone = action == MotionEvent.ACTION_UP && (getTranslationY() < -dp(110)
                    || (getTranslationY() < -dp(30) && speed.getYVelocity() < -dp(500)));
                speed.recycle();
                speed = null;
                dragging = false;
                if (gone) vaporize(this);
                else animate().translationY(0).setDuration(250).start();
            }
            return true;
        }
    }
}
