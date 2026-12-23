package com.campfinder.app;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SearchService.Screen {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private ViewGroup rootContainer;
    private ViewGroup captchaContainer;
    private FrameLayout captchaWebHost;
    private SeekBar captchaSlider;
    private TextView statusText;
    private Button startButton;
    private Button stopButton;

    private AlertDialog productDialog;
    private boolean captchaVisible;
    private boolean captchaSolvedHapticSent;
    private int lastSoftStep = -1;
    private int[] selectedChoices = new int[] {0, 0, 0, 0};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rootContainer = findViewById(R.id.root_container);
        captchaContainer = findViewById(R.id.captcha_container);
        captchaWebHost = findViewById(R.id.captcha_web_host);
        captchaSlider = findViewById(R.id.captcha_slider);
        statusText = findViewById(R.id.status_text);
        startButton = findViewById(R.id.btn_start);
        stopButton = findViewById(R.id.btn_stop);

        setupControls();
        SearchService.screen = this;
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        SearchService.screen = this;
        refresh();
    }

    @Override
    protected void onPause() {
        detachCaptchaWebView();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        detachCaptchaWebView();
        if (SearchService.screen == this) {
            SearchService.screen = null;
        }
        dismissProductDialog(false);
        io.shutdownNow();
        super.onDestroy();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupControls() {
        if (startButton != null) {
            startButton.setOnClickListener(v -> {
                Haptics.tap(this);
                dismissProductDialog(true);
                SearchService.start(this, selectedChoices);
                if (statusText != null) statusText.setText("در حال جستجو...");
            });
        }

        if (stopButton != null) {
            stopButton.setOnClickListener(v -> {
                Haptics.tap(this);
                hideCaptcha(false);
                dismissProductDialog(true);
                SearchService.stop(this);
                if (statusText != null) statusText.setText("جستجو متوقف شد.");
            });
        }

        if (captchaSlider != null) {
            captchaSlider.setMax(100);
            captchaSlider.setProgress(0);
            captchaSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    int step = progress / 20;
                    if (step != lastSoftStep) {
                        lastSoftStep = step;
                        Haptics.soft(MainActivity.this);
                    }
                    if (progress >= 96 && !captchaSolvedHapticSent) {
                        captchaSolvedHapticSent = true;
                        Haptics.strong(MainActivity.this);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    captchaSolvedHapticSent = false;
                    lastSoftStep = seekBar.getProgress() / 20;
                    Haptics.soft(MainActivity.this);
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    if (seekBar.getProgress() < 96) {
                        seekBar.setProgress(0);
                        captchaSolvedHapticSent = false;
                        Haptics.tap(MainActivity.this);
                    }
                }
            });
            captchaSlider.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    ViewGroup parent = (ViewGroup) v.getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                }
                return false;
            });
        }
    }

    @Override
    public void refresh() {
        if (isFinishing() || isDestroyed()) return;
        mainHandler.post(() -> {
            SearchEngine engine = SearchService.engine;
            if (engine != null && engine.waitingForHuman) {
                showCaptcha(engine.web);
                if (statusText != null) {
                    statusText.setText("تأیید انسانی لازم است. اسلایدر را بکشید.");
                }
                return;
            }

            if (captchaVisible) {
                smokeOutCaptchaAndContinue();
                return;
            }

            String err = SearchService.saved(this).getString("error", null);
            if (err != null && !err.isEmpty()) {
                if (statusText != null) statusText.setText(err);
                SearchService.saved(this).edit().remove("error").apply();
                return;
            }

            String rawResult = SearchService.saved(this).getString("result", null);
            if (rawResult != null && !rawResult.isEmpty()) {
                try {
                    JSONObject obj = new JSONObject(rawResult);
                    boolean closest = obj.optBoolean("closest", false);
                    Product product = Product.fromJson(obj);
                    Haptics.strong(this);
                    showProductPopup(product, closest);
                    if (statusText != null) {
                        statusText.setText(closest ? "نزدیک‌ترین محصول پیدا شد." : "محصول مطابق پیدا شد.");
                    }
                } catch (Exception ignored) {
                }
                return;
            }

            if (engine != null && engine.running && statusText != null) {
                statusText.setText("در حال بررسی محصولات و بازار ایران...");
            }
        });
    }

    private void showCaptcha(WebView webView) {
        if (captchaContainer == null || captchaWebHost == null) return;
        if (!captchaVisible) {
            captchaVisible = true;
            captchaSolvedHapticSent = false;
            lastSoftStep = -1;
            if (captchaSlider != null) captchaSlider.setProgress(0);
            captchaContainer.setVisibility(View.VISIBLE);
            captchaContainer.setAlpha(0f);
            captchaContainer.animate().alpha(1f).setDuration(180).start();
            Haptics.soft(this);
        }
        if (webView != null && webView.getParent() != captchaWebHost) {
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            captchaWebHost.removeAllViews();
            captchaWebHost.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    private void smokeOutCaptchaAndContinue() {
        captchaVisible = false;
        Haptics.strong(this);
        if (rootContainer != null && captchaContainer != null && captchaContainer.getVisibility() == View.VISIBLE) {
            VaporView vapor = new VaporView(this, rootContainer, new View[] {captchaContainer});
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            rootContainer.addView(vapor, lp);
            captchaContainer.setVisibility(View.INVISIBLE);
            vapor.start(() -> {
                if (vapor.getParent() instanceof ViewGroup) {
                    ((ViewGroup) vapor.getParent()).removeView(vapor);
                }
                detachCaptchaWebView();
                refresh();
            });
        } else {
            hideCaptcha(true);
            refresh();
        }
    }

    private void hideCaptcha(boolean clearSlider) {
        captchaVisible = false;
        detachCaptchaWebView();
        if (captchaContainer != null) {
            captchaContainer.setVisibility(View.GONE);
        }
        if (clearSlider && captchaSlider != null) {
            captchaSlider.setProgress(0);
        }
    }

    private void detachCaptchaWebView() {
        SearchEngine engine = SearchService.engine;
        if (engine != null && engine.web != null) {
            SearchEngine.offscreen(engine.web);
        }
        if (captchaWebHost != null) {
            captchaWebHost.removeAllViews();
        }
    }

    private void showProductPopup(Product product, boolean closest) {
        dismissProductDialog(false);
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_product, null, false);

        ImageView imageView = content.findViewById(R.id.product_image);
        TextView titleView = content.findViewById(R.id.product_title);
        TextView metaView = content.findViewById(R.id.product_meta);
        Button closeButton = content.findViewById(R.id.btn_close_product);
        ViewGroup rainHost = content.findViewById(R.id.rain_fill_host);

        if (titleView != null) titleView.setText(product.title);
        if (metaView != null) {
            String badge = closest ? "نزدیک‌ترین گزینه" : "تطابق کامل";
            String info = badge + " | قیمت: $" + product.price + " | MOQ: " + product.moq;
            if (product.pack != null && !product.pack.isEmpty()) {
                info += "\nابعاد: " + product.pack;
            }
            metaView.setText(info);
        }

        if (rainHost != null) {
            RainFillView rain = new RainFillView(this);
            rainHost.removeAllViews();
            rainHost.addView(rain, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setView(content)
            .setCancelable(true)
            .create();

        if (closeButton != null) {
            closeButton.setOnClickListener(v -> {
                Haptics.tap(this);
                dismissProductDialog(true);
            });
        }

        dialog.setOnDismissListener(d -> Haptics.soft(this));
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.CENTER);
        }

        productDialog = dialog;
        Haptics.soft(this);

        if (imageView != null && product.image != null && !product.image.isEmpty()) {
            io.execute(() -> {
                Bitmap bmp = Net.image(product.image);
                if (bmp == null) return;
                mainHandler.post(() -> {
                    if (productDialog != null && productDialog.isShowing()) {
                        imageView.setImageBitmap(bmp);
                    }
                });
            });
        }
    }

    private void dismissProductDialog(boolean withMelt) {
        AlertDialog current = productDialog;
        productDialog = null;
        if (current == null) return;
        if (withMelt && rootContainer != null && current.getWindow() != null) {
            View decor = current.getWindow().getDecorView();
            MeltView melt = new MeltView(this, rootContainer, new View[] {decor}, false);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            rootContainer.addView(melt, lp);
            current.dismiss();
            melt.start(() -> {
                if (melt.getParent() instanceof ViewGroup) {
                    ((ViewGroup) melt.getParent()).removeView(melt);
                }
            });
        } else {
            current.dismiss();
        }
    }
}
