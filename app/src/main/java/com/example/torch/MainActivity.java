package com.example.torch;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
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
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final String ALIBABA_APP = "com.alibaba.intl.android.apps.poseidon";
    private static final int INK = 0xFF0B1A24;
    private static final int ORANGE = 0xFFFF9A3D;
    private static final String LIST_JS = "(function(){\nif(window.__old)return [];\nvar sel='a[href*=\"/product-detail/\"],a[href*=\"/product/\"]';\nvar out=[],seen={};\nvar links=document.querySelectorAll(sel);\nfunction one(el,url){var l=el.querySelectorAll(sel);for(var j=0;j<l.length;j++){if(l[j].href.split('?')[0]!==url)return false;}return true;}\nfor(var i=0;i<links.length&&out.length<40;i++){\nvar a=links[i],url=a.href.split('?')[0];\nif(seen[url])continue;\nvar box=a;\nwhile(box.parentElement&&box.parentElement!==document.body&&one(box.parentElement,url))box=box.parentElement;\nvar text=(box.innerText||'').slice(0,1500);\nif(!/[$€¥￥]\\s*[0-9]/.test(text))continue;\nseen[url]=1;\nvar img=box.querySelector('img');\nvar src=img?(img.getAttribute('data-src')||img.currentSrc||img.src||''):'';\nif(src.indexOf('//')===0)src='https:'+src;\nout.push({url:url,text:text,img:src,title:((img&&img.alt)||a.title||a.innerText||'').trim()});\n}\nwindow.scrollBy(0,1200);\nreturn out;\n})()\n";
    private static final String DIAG_JS = "(function(){\nvar t=(document.body&&document.body.innerText)||'';\nvar i=t.search(/[$€¥￥]\\s*[0-9]/);\nreturn {title:document.title,host:location.host+location.pathname.slice(0,30),links:document.querySelectorAll('a[href*=\"/product\"]').length,chars:t.length,sample:t.slice(Math.max(0,i-80),Math.max(0,i)+160)};\n})()\n";
    private static final String DETAIL_JS = "(function(){\nif(window.__old)return {side:-1,weight:-1,img:\"\",title:\"\",ready:false,gold:false};\nfunction meta(n){var m=document.querySelector('meta[property=\"'+n+'\"]');return m?m.content:'';}\nwindow.scrollBy(0,1500);\nvar t=(document.body&&document.body.innerText)||'';\nvar s=t.match(/package size[^0-9]{0,20}([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*cm/i);\nvar w=t.match(/gross weight[^0-9]{0,20}([0-9.]+)\\s*kg/i);\nreturn {side:s?Math.max(+s[1],+s[2],+s[3]):-1,weight:w?+w[1]:-1,img:meta('og:image').replace(/^\\/\\//,'https://'),title:meta('og:title'),ready:t.length>1500,gold:/gold supplier|verified supplier/i.test(t),href:location.href};\n})()\n";

    private final String[] categories = {
        "چادر و سرپناه", "کیسه خواب و زیرانداز", "کوله‌پشتی", "پخت‌وپز و اجاق",
        "ظروف و قمقمه", "روشنایی و چراغ", "لباس و کفش کوهنوردی", "ابزار و چاقو",
        "مبلمان کمپ", "ایمنی و کمک‌های اولیه"
    };
    private final String[] searchWords = {
        "camping tent", "sleeping bag", "camping backpack", "camping stove",
        "camping cookware", "camping lantern", "hiking clothing", "camping multitool",
        "camping chair table", "outdoor survival kit"
    };
    private final int[] prices = {1, 2, 3, 5, 8, 10, 15, 20, 30, 50};
    private final int[] orders = {1, 2, 3, 5};
    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد"};
    private final String[] markets = {
        "در بازار ایران وجود ندارد", "کمیاب است", "کارایی و قیمت کاملاً برتر"
    };
    private final int[] picked = {0, 5, 3, 0};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Bitmap blurred;
    private FrameLayout root, overlay;
    private LinearLayout column;
    private WebView web;
    private TextView searchButton, status, backToApp;
    private GradientDrawable searchGlass;
    private ValueAnimator glow;
    private float glowLevel;
    private int run;
    private View title;
    private float floatX, floatY, aimX, aimY;
    private ValueAnimator hover;
    private boolean closest;

    private final Runnable glowOff = new Runnable() {
        @Override
        public void run() {
            setGlow(0);
        }
    };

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
    }

    @Override
    protected void onPause() {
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

    private static class Product {
        String url, title, image;
        double price = -1, side = -1, weight = -1, rating = -1;
        int moq = -1, years = -1;
        boolean gold;

        double score() {
            return (years > 0 ? Math.min(years, 10) : 0) + (rating > 0 ? rating * 2 : 0) - price / 10;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        Bitmap photo = BitmapFactory.decodeResource(getResources(), R.drawable.forest_bg);
        if (photo == null) {
            photo = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888);
            photo.eraseColor(0xFF1E3A32);
        }
        Bitmap small = Bitmap.createScaledBitmap(photo, Math.max(1, photo.getWidth() / 24),
            Math.max(1, photo.getHeight() / 24), true);
        blurred = Bitmap.createScaledBitmap(small, Math.max(1, photo.getWidth() / 2),
            Math.max(1, photo.getHeight() / 2), true);

        root = new FrameLayout(this);

        // The browser sits behind the background: it loads pages without being seen.
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/130.0 Safari/537.36");
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(true);
        android.webkit.CookieManager.getInstance().setCookie("https://www.alibaba.com",
            "sc_g_cfg_f=sc_b_currency=USD&sc_b_locale=en_US&sc_b_site=US; domain=.alibaba.com; path=/");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://") && !url.startsWith("http://");
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        ImageView background = new ImageView(this);
        background.setImageBitmap(photo);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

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

        GlassLayout filters = new GlassLayout(this);
        String[] priceLabels = new String[prices.length];
        for (int i = 0; i < prices.length; i++) priceLabels[i] = "تا " + prices[i] + " دلار";
        addDropdown(filters, 0, "دسته‌بندی", categories);
        addDropdown(filters, 1, "حداکثر قیمت یک عدد", priceLabels);
        addDropdown(filters, 2, "حداقل سفارش", orderLabels);
        addDropdown(filters, 3, "وضعیت بازار ایران", markets);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(0, dp(12), 0, 0);
        column.addView(filters, fp);

        status = text("", 14);
        status.setGravity(Gravity.CENTER);
        column.addView(status, new LinearLayout.LayoutParams(-1, 0, 1));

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

        backToApp = text("بازگشت به اپ", 16);
        backToApp.setGravity(Gravity.CENTER);
        backToApp.setBackground(glass(dp(24), 0xF2FFFFFF, 0xD9FFFFFF));
        backToApp.setVisibility(View.GONE);bouncy(backToApp);
        backToApp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBrowser(false);
            }
        });
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(180), dp(48),
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bp.bottomMargin = dp(20);
        root.addView(backToApp, bp);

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

    // ---------- search ----------

    private void startSearch() {
        final int id = ++run;
        closeOverlay();
        setGlow(1);
        handler.removeCallbacks(glowOff);
        handler.postDelayed(glowOff, 5000);
        closest = false;
        loadRound(id, 0, new ArrayList<Product>(), new ArrayList<String>());
    }

    /** Three tries: strict words first, then wider words, then the second result page. */
    private void loadRound(int id, int round, List<Product> found, List<String> urls) {
        String words = searchWords[picked[0]];
        if (round == 0) words = "premium multifunctional " + words;
        status.setText("در حال گشتن علی‌بابا (" + (round + 1) + " از ۳)...");
        String url = "https://www.alibaba.com/trade/search?SearchText=" + Uri.encode(words)
            + "&pricet=" + prices[picked[1]] + "&moqt=" + orders[picked[2]];
        if (round == 2) url += "&page=2";
        load(url);
        pollList(id, round, 0, found, urls);
    }

    private void load(final String url) {
        web.evaluateJavascript("window.__old=1;", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                web.loadUrl(url);
            }
        });
    }

    private boolean blocked() {
        String url = String.valueOf(web.getUrl()).toLowerCase();
        String name = String.valueOf(web.getTitle()).toLowerCase();
        return url.contains("punish") || url.contains("captcha") || name.contains("captcha")
            || name.contains("verification");
    }

    private int misses(Product p) {
        int count = 0;
        if (!(p.price > 0 && p.price <= prices[picked[1]])) count++;
        if (!(p.moq > 0 && p.moq <= orders[picked[2]])) count++;
        if (p.years >= 0 && p.years <= 3) count++;
        return count;
    }

    private boolean matches(Product p) {
        boolean priceOk = p.price > 0 && p.price <= prices[picked[1]];
        boolean moqOk = p.moq > 0 && p.moq <= orders[picked[2]];
        boolean yearsOk = p.years < 0 || p.years > 3;
        return priceOk && moqOk && yearsOk;
    }

    private void pollList(final int id, final int round, final int attempt,
            final List<Product> found, final List<String> urls) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (id != run) return;
                web.evaluateJavascript(LIST_JS, new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (id != run) return;
                        if (blocked()) {
                            fail("علی‌بابا تأیید انسانی می‌خواهد. دکمه زیر را بزن، تأیید را انجام بده، برگرد و دوباره جستجو کن.");
                            return;
                        }
                        readList(value, found, urls);
                        int matching = 0;
                        for (Product p : found) {
                            if (matches(p)) matching++;
                        }
                        if (attempt < 3 || (found.isEmpty() && attempt < 10)) {
                            pollList(id, round, attempt + 1, found, urls);
                        } else if (matching < 3 && round < 2) {
                            loadRound(id, round + 1, found, urls);
                        } else {
                            chooseFrom(id, found);
                        }
                    }
                });
            }
        }, 1800);
    }

    private void readList(String json, List<Product> found, List<String> urls) {
        try {
            JSONArray items = new JSONArray(json);
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.getJSONObject(i);
                String url = o.getString("url");
                if (urls.contains(url)) continue;
                urls.add(url);
                String text = o.getString("text").replace(",", "");
                Product p = new Product();
                p.url = url;
                p.image = o.optString("img");
                p.title = o.optString("title");
                parseCard(text, p);
                found.add(p);
            }
        } catch (Exception ignored) {
            // The page is not ready yet; the next poll tries again.
        }
    }

    private static void parseCard(String text, Product p) {
        // Upper end of a price range = the price when buying only a few.
        Matcher price = Pattern.compile("(?:US\\s*)?\\$\\s*([0-9]+(?:\\.[0-9]+)?)(?:\\s*[-~–]\\s*(?:US\\s*)?\\$?\\s*([0-9]+(?:\\.[0-9]+)?))?")
            .matcher(text);
        if (price.find()) p.price = parse(price.group(2) != null ? price.group(2) : price.group(1));
        p.moq = (int) first(text, "(?i)(?:min(?:\\.|imum)?\\s*order(?:\\s*quantity)?|MOQ)\\s*[:：]?\\s*([0-9]+)");
        if (p.moq < 0) p.moq = (int) first(text, "(?i)([0-9]+)\\s*(?:pieces?|sets?|units?|pairs?|bags?)\\s*\\(?(?:MOQ|min)");
        p.years = (int) first(text, "(?i)([0-9]+)\\s*yrs?\\b");
        p.rating = first(text, "([0-5]\\.[0-9])\\s*(?:/\\s*5|\\()");
    }

    private static double first(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? parse(m.group(1)) : -1;
    }

    private static double parse(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void chooseFrom(int id, List<Product> found) {
        if (found.isEmpty()) {
            report(id);
            return;
        }
        List<Product> good = new ArrayList<Product>();
        for (Product p : found) {
            if (matches(p)) good.add(p);
        }
        if (good.isEmpty()) {
            closest = true;
            Product best = null;
            for (Product p : found) {
                if (best == null || misses(p) < misses(best)
                        || (misses(p) == misses(best) && p.score() > best.score())) best = p;
            }
            good.add(best);
        }
        Collections.sort(good, new Comparator<Product>() {
            @Override
            public int compare(Product a, Product b) {
                return Double.compare(b.score(), a.score());
            }
        });
        inspect(id, good, 0, null);
    }

    /** Says what the hidden browser actually saw, so a screenshot is enough to fix it. */
    private void report(final int id) {
        web.evaluateJavascript(DIAG_JS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (id != run) return;
                String details = value;
                try {
                    JSONObject o = new JSONObject(value);
                    details = "title: " + o.optString("title") + "\nurl: " + o.optString("host")
                        + "\nlinks: " + o.optInt("links") + "  chars: " + o.optInt("chars")
                        + "\n" + o.optString("sample");
                } catch (Exception ignored) {
                    // Show the raw answer.
                }
                fail("محصولی از صفحه خوانده نشد. از همین پنجره اسکرین‌شات بفرست.\n\n" + details);
            }
        });
    }

    /** Opens the best candidates one by one to check carton size and weight. */
    private void inspect(final int id, final List<Product> list, final int index, final Product backup) {
        if (index >= list.size() || index >= 6) {
            if (backup != null) {
                found(id, backup);
            } else {
                fail("ابعاد یا وزن محصولات بررسی‌شده بیشتر از حد مجاز بود.");
            }
            return;
        }
        status.setText("بررسی محصول " + (index + 1) + " (ابعاد و وزن)...");
        load(list.get(index).url);
        pollDetail(id, list, index, backup, 0);
    }

    private void pollDetail(final int id, final List<Product> list, final int index,
            final Product backup, final int attempt) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (id != run) return;
                web.evaluateJavascript(DETAIL_JS, new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (id != run) return;
                        Product p = list.get(index);
                        boolean ready = false;
                        try {
                            JSONObject o = new JSONObject(value);
                            String id2 = productId(p.url);
                            if (o.optString("href").contains(id2)) {
                                p.side = o.getDouble("side");
                                p.weight = o.getDouble("weight");
                                p.gold = o.optBoolean("gold");
                                if (o.optString("img").startsWith("http")) p.image = o.getString("img");
                                if (o.optString("title").length() > 0) p.title = o.getString("title");
                                ready = o.getBoolean("ready");
                            }
                        } catch (Exception ignored) {
                            // Not loaded yet.
                        }
                        boolean complete = ready && p.side > 0 && p.weight > 0;
                        if (!complete && attempt < 5) {
                            pollDetail(id, list, index, backup, attempt + 1);
                        } else if (!closest && (p.side >= 50 || p.weight >= 20)) {
                            inspect(id, list, index + 1, backup);
                        } else if (complete && p.side < 30 && p.weight < 5) {
                            found(id, p);
                        } else {
                            boolean better = backup == null
                                || (backup.side < 0 && p.side > 0);
                            inspect(id, list, index + 1, better ? p : backup);
                        }
                    }
                });
            }
        }, 1800);
    }

    private static String productId(String url) {
        Matcher m = Pattern.compile("([0-9]{6,})\\.html").matcher(url);
        return m.find() ? m.group(1) : url;
    }

    private void fail(String message) {
        status.setText("");
        LinearLayout box = vertical();
        box.addView(text(message, 16));
        box.addView(pill("دیدن صفحه علی‌بابا", new Runnable() {
            @Override
            public void run() {
                closeOverlay();
                showBrowser(true);
            }
        }));
        showPanel(box, searchButton, -2);
    }

    private void found(final int id, final Product p) {
        status.setText("");
        web.loadUrl("about:blank");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap loaded = null;
                try {
                    InputStream in = new URL(p.image).openStream();
                    loaded = BitmapFactory.decodeStream(in);
                    in.close();
                } catch (Exception ignored) {
                    // The card is shown without a photo.
                }
                final Bitmap image = loaded;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (id != run || isFinishing()) return;
                        rain(id, p, image);
                    }
                });
            }
        }).start();
    }

    // ---------- result popup ----------

    private void rain(final int id, final Product p, final Bitmap image) {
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
                if (id == run) showProduct(p, image);
            }
        }, 900);
    }

    private void showProduct(final Product p, Bitmap image) {
        final LinearLayout box = vertical();
        if (image != null) {
            ImageView photo = new ImageView(this);
            photo.setImageBitmap(image);
            photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(photo, new LinearLayout.LayoutParams(-1, dp(220)));
        }
        TextView name = text(p.title, 15);
        name.setMaxLines(2);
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
        String verdict = problems.length() > 0 ? "رد شرط:" + problems + " (نزدیک‌ترین مورد)"
            : unknown.length() > 0 ? "مشروط؛ خودت چک کن:" + unknown : "شرط‌های خوانده‌شده پاس شد؛ قبل از خرید در صفحه محصول تأیید کن";
        box.addView(text(verdict, 14));
        box.addView(info("قیمت هر عدد (خرید کم)", p.price > 0 ? "$" + p.price : "نامشخص"));
        box.addView(info("حداقل سفارش", p.moq > 0 ? p.moq + " عدد" : "نامشخص"));
        box.addView(info("سابقه تأمین‌کننده", p.years > 0 ? p.years + " سال" : "نامشخص"));
        box.addView(info("کارتن / وزن", (p.side > 0 ? "تا " + p.side + " cm" : "ابعاد نامشخص")
            + "  •  " + (p.weight > 0 ? p.weight + " kg" : "وزن نامشخص")));
        box.addView(info("بازار ایران", "تأیید نشده، بررسی کن"));
        box.addView(pill("مشاهده صفحه محصول", new Runnable() {
            @Override
            public void run() {
                openProduct(p.url);
            }
        }));
        box.addView(pill("بررسی موجودی در ایران", new Runnable() {
            @Override
            public void run() {
                checkIran(p);
            }
        }));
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

    private void checkIran(Product p) {
        LinearLayout box = vertical();
        box.addView(text("جستجوی همین محصول در:", 16));
        String[] words = p.title.split("\\s+");
        StringBuilder query = new StringBuilder();
        for (int i = 0; i < words.length && i < 4; i++) query.append(words[i]).append(' ');
        String[][] sites = {
            {"ترب", "https://torob.com/search/?query=" + Uri.encode(categories[picked[0]])},
            {"دیجی‌کالا", "https://www.digikala.com/search/?q=" + Uri.encode(categories[picked[0]])},
            {"گوگل", "https://www.google.com/search?q=" + Uri.encode(query + "خرید ایران")}
        };
        for (final String[] site : sites) {
            box.addView(pill(site[0], new Runnable() {
                @Override
                public void run() {
                    open(site[1]);
                }
            }));
        }
        final Product product = p;
        box.addView(pill("بازگشت به محصول", new Runnable() {
            @Override
            public void run() {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Bitmap loaded = null;
                        try {
                            InputStream in = new URL(product.image).openStream();
                            loaded = BitmapFactory.decodeStream(in);
                            in.close();
                        } catch (Exception ignored) {
                            // Shown without a photo.
                        }
                        final Bitmap image = loaded;
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                showProduct(product, image);
                            }
                        });
                    }
                }).start();
            }
        }));
        showPanel(box, null, -2);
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
        removeOverlay();
        overlay = new FrameLayout(this);
        overlay.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        overlay.setBackgroundColor(0x55000000);
        overlay.setElevation(dp(12));
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeOverlay();
            }
        });
        final GlassLayout panel = new GlassLayout(this);
        panel.setClickable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        panel.addView(scroll);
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
        if (overlay != null) root.removeView(overlay);
        overlay = null;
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

    private void showBrowser(boolean show) {
        web.setVisibility(View.VISIBLE);
        if (show) {
            web.bringToFront();
            backToApp.bringToFront();
            backToApp.setElevation(dp(10));
        } else {
            root.removeView(web);
            root.addView(web, 0);
        }
        backToApp.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onBackPressed() {
        if (overlay != null) {
            closeOverlay();
        } else if (backToApp.getVisibility() == View.VISIBLE) {
            showBrowser(false);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        run++;
        hover.cancel();
        handler.removeCallbacksAndMessages(null);
        web.destroy();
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
    private void softTap() {
        android.os.Vibrator vibrator =
            (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) return;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(android.os.VibrationEffect.createOneShot(12, 60));
        } else {
            vibrator.vibrate(12);
        }
    }
    private void bouncy(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    softTap();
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
}
