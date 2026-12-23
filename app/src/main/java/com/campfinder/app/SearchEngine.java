package com.campfinder.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs the whole search in hidden browsers. It does not depend on the screen being open. */
class SearchEngine {
    interface Listener {
        void onCaptcha();
        void onCaptchaPassed();
        void onFound(Product p, boolean closest);
        void onFail(String message);
    }

    private static final String LIST_JS = "(function(){if(window.__old)return [];"
        + "var sel='a[href*=\"/product-detail/\"],a[href*=\"/product/\"]';var out=[],seen={};"
        + "var links=document.querySelectorAll(sel);"
        + "function one(el,url){var l=el.querySelectorAll(sel);for(var j=0;j<l.length;j++){if(l[j].href.split('?')[0]!==url)return false;}return true;}"
        + "for(var i=0;i<links.length&&out.length<40;i++){var a=links[i],url=a.href.split('?')[0];if(seen[url])continue;"
        + "var box=a;while(box.parentElement&&box.parentElement!==document.body&&one(box.parentElement,url))box=box.parentElement;"
        + "var text=(box.innerText||'').slice(0,1500);if(!/[$€¥￥]\\s*[0-9]/.test(text))continue;seen[url]=1;"
        + "var img=box.querySelector('img');var src=img?(img.getAttribute('data-src')||img.currentSrc||img.src||''):'';"
        + "if(src.indexOf('//')===0)src='https:'+src;"
        + "out.push({url:url,text:text,img:src,title:((img&&img.alt)||a.title||a.innerText||'').trim()});}"
        + "window.scrollBy(0,1200);return out;})()";

    private static final String DETAIL_JS = "(function(){if(window.__old)return null;"
        + "function meta(n){var m=document.querySelector('meta[property=\"'+n+'\"]');return m?m.content:'';}"
        + "window.scrollBy(0,1500);var t=(document.body&&document.body.innerText)||'';"
        + "var s=t.match(/package size[^0-9]{0,20}([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*cm/i);"
        + "var w=t.match(/gross weight[^0-9]{0,20}([0-9.]+)\\s*kg/i);"
        + "var lines=t.split(/[\\n\\t]+/).map(function(x){return x.trim();}).filter(Boolean);"
        + "function attr(re){for(var i=0;i<lines.length-1;i++){if(re.test(lines[i]))return lines[i+1].slice(0,60);}return '';}"
        + "var names=['Model Number','Brand Name','Material','Size','Color','Capacity','Weight','Type','Place of Origin'];"
        + "var specs=[];names.forEach(function(n){var v=attr(new RegExp('^'+n+':?$','i'));if(v)specs.push(n+': '+v);});"
        + "var h=document.querySelector('h1');"
        + "var imgs=[],got={};function add(u){if(!u)return;if(u.indexOf('//')===0)u='https:'+u;"
        + "if(!/alicdn[.]com.*[/]kf[/]/.test(u))return;u=u.replace(/([.](jpe?g|png|webp))_.*$/i,'$1');"
        + "if(!got[u]&&imgs.length<8){got[u]=1;imgs.push(u);}}"
        + "add(meta('og:image'));"
        + "var zone=/gallery|main-?image|image-?view|product-?image|media-?image|thumb|magnifier/i;"
        + "document.querySelectorAll('img,[style*=background-image]').forEach(function(e){"
        + "var inside=false;for(var n=e,i=0;n&&n.getAttribute&&i<6;n=n.parentElement,i++){"
        + "if(zone.test([n.getAttribute('class'),n.id,n.getAttribute('data-testid'),n.getAttribute('data-module')].join(' '))){inside=true;break;}}"
        + "if(!inside)return;"
        + "if(e.tagName==='IMG')add(e.getAttribute('data-src')||e.currentSrc||e.src);"
        + "else{var m=/url\\([\"']?([^\"')]+)/.exec(e.style.backgroundImage);if(m)add(m[1]);}});"
        + "return {images:imgs,side:s?Math.max(+s[1],+s[2],+s[3]):-1,weight:w?+w[1]:-1,"
        + "img:meta('og:image').replace(/^\\/\\//,'https://'),title:(h&&h.innerText.trim())||meta('og:title'),"
        + "model:attr(/^model (number|no\\.?):?$/i),brand:attr(/^brand( name)?:?$/i),specs:specs.join('\\n'),"
        + "ready:t.length>1500,gold:/gold supplier|verified supplier/i.test(t),href:location.href};})()";

    private static final String GOOGLE_JS = "(function(){if(window.__old)return null;var out=[],seen={};"
        + "document.querySelectorAll('a[href^=\"http\"]').forEach(function(a){var h=a.hostname;"
        + "if(/google|gstatic|youtube|digikala|torob|alibaba|instagram/.test(h)||seen[h]||!a.querySelector('h3'))return;"
        + "seen[h]=1;out.push(a.href);});return out.slice(0,6);})()";

    /** JavaScript function that returns the visible slider of Alibaba's human check, or null. */
    static final String FIND_SLIDER = "function(){var s=['.nc-container','#nocaptcha','[id^=nc_][id$=_wrapper]',"
        + "'.nc_scale','iframe[src*=punish]','iframe[src*=captcha]','.baxia-dialog'];"
        + "for(var i=0;i<s.length;i++){var l=document.querySelectorAll(s[i]);for(var j=0;j<l.length;j++){"
        + "var r=l[j].getBoundingClientRect(),ok=r.width>40&&r.height>20&&r.bottom>0&&r.right>0;"
        + "for(var n=l[j];ok&&n&&n.nodeType===1;n=n.parentElement){var c=getComputedStyle(n);"
        + "if(c.display==='none'||c.visibility==='hidden'||+c.opacity===0)ok=false;}"
        + "if(ok)return l[j];}}return null;}";

    static final String[] WORDS = {
        "camping tent", "sleeping bag", "camping backpack", "camping stove", "camping cookware",
        "camping lantern", "hiking clothing", "camping multitool", "camping chair table",
        "outdoor survival kit"
    };
    static final String[] CATEGORIES = {
        "چادر و سرپناه", "کیسه خواب و زیرانداز", "کوله‌پشتی", "پخت‌وپز و اجاق", "ظروف و قمقمه",
        "روشنایی و چراغ", "لباس و کفش کوهنوردی", "ابزار و چاقو", "مبلمان کمپ", "ایمنی و کمک‌های اولیه"
    };
    static final int[] PRICES = {1, 2, 3, 5, 8, 10, 15, 20, 30, 50};
    static final int[] ORDERS = {1, 2, 3, 5};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    final WebView web;
    private final WebView google;
    private int run;
    private int[] picked;
    private final List<Product> found = new ArrayList<>();
    private final List<String> urls = new ArrayList<>();
    private List<Product> candidates;
    private Product backup;
    private int backupRank;
    private boolean closest, backupClosest;
    boolean running, waitingForHuman;

    SearchEngine(Context context, Listener listener) {
        this.listener = listener;
        web = browser(context);
        google = browser(context);
        CookieManager.getInstance().setCookie("https://www.alibaba.com",
            "sc_g_cfg_f=sc_b_currency=USD&sc_b_locale=en_US&sc_b_site=US; domain=.alibaba.com; path=/");
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static WebView browser(Context context) {
        WebView w = new WebView(context.getApplicationContext());
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setDomStorageEnabled(true);
        w.getSettings().setUserAgentString(Net.AGENT);
        w.getSettings().setUseWideViewPort(true);
        w.getSettings().setLoadWithOverviewMode(true);
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://") && !url.startsWith("http://");
            }
        });
        offscreen(w);
        return w;
    }

    /** Takes the browser out of any popup and gives it a page size while it is not on screen. */
    static void offscreen(WebView w) {
        if (w.getParent() != null) ((ViewGroup) w.getParent()).removeView(w);
        w.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        w.layout(0, 0, 1280, 2400);
        // The hidden search reads the desktop page; only a popup uses the phone page.
        if (!Net.AGENT.equals(w.getSettings().getUserAgentString())) w.getSettings().setUserAgentString(Net.AGENT);
        w.setAlpha(1);
    }

    void start(int[] choices) {
        cancel();
        picked = choices.clone();
        found.clear();
        urls.clear();
        backup = null;
        backupRank = -1;
        closest = false;
        running = true;
        handler.postDelayed(() -> fail("جستجو بیش از حد طول کشید. دوباره امتحان کن."), 12 * 60 * 1000L);
        loadRound(run, 0);
    }

    void cancel() {
        run++;
        running = false;
        waitingForHuman = false;
        handler.removeCallbacksAndMessages(null);
    }

    void fail(String message) {
        cancel();
        listener.onFail(message);
    }

    private void load(final WebView w, final String url) {
        w.evaluateJavascript("window.__old=1;", ignored -> w.loadUrl(url));
    }

    private static boolean blocked(WebView w) {
        String url = String.valueOf(w.getUrl()).toLowerCase();
        String name = String.valueOf(w.getTitle()).toLowerCase();
        return url.contains("punish") || url.contains("captcha") || url.contains("/sorry/")
            || name.contains("captcha") || name.contains("verification");
    }

    /** The check can be a whole page, or a slider that opens on top of the normal page. */
    private void checkHuman(final int id, final Runnable needed, final Runnable clear) {
        web.evaluateJavascript("(function(){if((" + FIND_SLIDER + ")())return 'slider';"
            + "return document.readyState==='complete'&&document.body"
            + "&&document.body.innerText.length>200?'clear':'loading';})()", value -> {
            if (id != run) return;
            if (blocked(web) || "\"slider\"".equals(value)) needed.run();
            else clear.run();
        });
    }

    /** Waits while the person passes the human check, then continues where it stopped. */
    private void waitForHuman(final int id, final Runnable resume) {
        if (!waitingForHuman) {
            waitingForHuman = true;
            listener.onCaptcha();
        }
        watchHuman(id, resume, 0);
    }

    /** Two clear looks in a row, so a page that is still reloading does not count as passed. */
    private void watchHuman(final int id, final Runnable resume, final int clearLooks) {
        handler.postDelayed(() -> {
            if (id != run) return;
            checkHuman(id, () -> watchHuman(id, resume, 0), () -> {
                if (web.getProgress() < 100) {
                    watchHuman(id, resume, 0);
                    return;
                }
                if (clearLooks < 2) {
                    watchHuman(id, resume, clearLooks + 1);
                    return;
                }
                waitingForHuman = false;
                CookieManager.getInstance().flush();
                listener.onCaptchaPassed();
                resume.run();
            });
        }, 1500);
    }

    private void loadRound(int id, int round) {
        String words = WORDS[picked[0]];
        if (round == 0) words = "premium multifunctional " + words;
        String url = "https://www.alibaba.com/trade/search?SearchText=" + Uri.encode(words)
            + "&pricet=" + PRICES[picked[1]] + "&moqt=" + ORDERS[picked[2]];
        if (round == 2) url += "&page=2";
        load(web, url);
        pollList(id, round, 0);
    }

    private void pollList(final int id, final int round, final int attempt) {
        handler.postDelayed(() -> {
            if (id != run) return;
            checkHuman(id, () -> waitForHuman(id, () -> loadRound(id, round)), () ->
            web.evaluateJavascript(LIST_JS, value -> {
                if (id != run) return;
                readList(value);
                int matching = 0;
                for (Product p : found) if (misses(p) == 0) matching++;
                if (attempt < 3 || (found.isEmpty() && attempt < 10)) {
                    pollList(id, round, attempt + 1);
                } else if (matching < 6 && round < 2) {
                    loadRound(id, round + 1);
                } else {
                    choose(id);
                }
            }));
        }, 1800);
    }

    private void readList(String json) {
        try {
            JSONArray items = new JSONArray(json);
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.getJSONObject(i);
                String url = o.getString("url");
                if (urls.contains(url)) continue;
                urls.add(url);
                Product p = new Product();
                p.url = url;
                p.image = o.optString("img");
                p.title = o.optString("title");
                parseCard(o.getString("text").replace(",", ""), p);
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

    int misses(Product p) {
        int count = 0;
        if (!(p.price > 0 && p.price <= PRICES[picked[1]])) count++;
        if (!(p.moq > 0 && p.moq <= ORDERS[picked[2]])) count++;
        if (p.years >= 0 && p.years <= 3) count++;
        return count;
    }

    private void choose(int id) {
        if (found.isEmpty()) {
            fail("محصولی از صفحه علی‌بابا خوانده نشد.\n" + web.getTitle());
            return;
        }
        Collections.sort(found, (a, b) -> misses(a) != misses(b)
            ? misses(a) - misses(b) : Double.compare(b.score(), a.score()));
        candidates = new ArrayList<>();
        for (Product p : found) if (misses(p) == 0) candidates.add(p);
        if (candidates.isEmpty()) {
            closest = true;
            int least = misses(found.get(0));
            for (Product p : found) if (misses(p) == least) candidates.add(p);
        }
        inspect(id, 0);
    }

    /** Opens candidates one by one. Products with known package size and weight come first. */
    private void inspect(int id, int index) {
        if (index >= candidates.size() || index >= 10) {
            if (backup == null) {
                fail("ابعاد یا وزن محصولات بررسی‌شده بیشتر از حد مجاز بود.");
            } else if (backup.links.isEmpty() && backup.unchecked.isEmpty()) {
                checkIran(id, backup, () -> deliver(backup, backupClosest));
            } else {
                deliver(backup, backupClosest);
            }
            return;
        }
        load(web, candidates.get(index).url);
        pollDetail(id, index, 0);
    }

    private void pollDetail(final int id, final int index, final int attempt) {
        handler.postDelayed(() -> {
            if (id != run) return;
            checkHuman(id, () -> waitForHuman(id, () -> inspect(id, index)), () ->
            web.evaluateJavascript(DETAIL_JS, value -> {
                if (id != run) return;
                Product p = candidates.get(index);
                boolean ready = false;
                try {
                    JSONObject o = new JSONObject(value);
                    if (o.optString("href").contains(p.id())) {
                        p.side = o.getDouble("side");
                        p.weight = o.getDouble("weight");
                        p.gold = o.optBoolean("gold");
                        p.model = o.optString("model");
                        p.brand = o.optString("brand");
                        p.specs = o.optString("specs");
                        JSONArray pictures = o.optJSONArray("images");
                        p.images.clear();
                        for (int i = 0; pictures != null && i < pictures.length(); i++) {
                            p.images.add(pictures.getString(i));
                        }
                        if (o.optString("img").startsWith("http")) p.image = o.getString("img");
                        if (o.optString("title").length() > 0) p.title = o.getString("title");
                        ready = o.getBoolean("ready");
                    }
                } catch (Exception ignored) {
                    // Not loaded yet.
                }
                if ((!ready || p.known() < 2) && attempt < 5) {
                    pollDetail(id, index, attempt + 1);
                } else {
                    judge(id, index, p);
                }
            }));
        }, 1800);
    }

    private void judge(int id, int index, Product p) {
        if (!closest && (p.side >= 50 || p.weight >= 20)) {
            inspect(id, index + 1);
        } else if (p.known() == 2) {
            // Size and weight are known: check Iran, then take it unless the market filter says no.
            checkIran(id, p, () -> {
                boolean fits = picked[3] == 0 ? p.links.isEmpty()
                    : picked[3] == 1 ? p.links.size() <= 2 : true;
                if (fits) {
                    deliver(p, closest);
                } else {
                    keep(p, 3);
                    inspect(id, index + 1);
                }
            });
        } else {
            keep(p, p.known());
            inspect(id, index + 1);
        }
    }

    private void keep(Product p, int rank) {
        if (rank > backupRank) {
            backup = p;
            backupRank = rank;
            backupClosest = closest;
        }
    }

    private void deliver(Product p, boolean near) {
        running = false;
        web.loadUrl("about:blank");
        google.loadUrl("about:blank");
        listener.onFound(p, near);
    }

    private void checkIran(final int id, final Product p, final Runnable done) {
        p.links.clear();
        p.unchecked.clear();
        final IranChecker checker = new IranChecker(p, CATEGORIES[picked[0]]);
        new Thread(() -> {
            checker.checkShops();
            handler.post(() -> {
                if (id != run) return;
                searchGoogle(id, checker, p, done, 0);
            });
        }).start();
    }

    /** Tries exact wordings one after another until a shop page passes the check. */
    private void searchGoogle(int id, IranChecker checker, Product p, Runnable done, int index) {
        List<String> wordings = checker.googleQueries();
        load(google, "https://www.google.com/search?hl=fa&q=" + Uri.encode(wordings.get(index)));
        final int before = p.links.size();
        pollGoogle(id, checker, p, () -> {
            if (p.links.size() == before && index + 1 < wordings.size() && !p.unchecked.contains("گوگل")) {
                searchGoogle(id, checker, p, done, index + 1);
            } else {
                done.run();
            }
        }, 0);
    }

    private void pollGoogle(final int id, final IranChecker checker, final Product p,
            final Runnable done, final int attempt) {
        handler.postDelayed(() -> {
            if (id != run) return;
            google.evaluateJavascript(GOOGLE_JS, value -> {
                if (id != run) return;
                final List<String> pages = new ArrayList<>();
                try {
                    JSONArray a = new JSONArray(value);
                    for (int i = 0; i < a.length(); i++) pages.add(a.getString(i));
                } catch (Exception ignored) {
                    // Still loading.
                }
                if (pages.isEmpty() && attempt < 4 && !blocked(google)) {
                    pollGoogle(id, checker, p, done, attempt + 1);
                    return;
                }
                if (pages.isEmpty()) p.unchecked.add("گوگل");
                new Thread(() -> {
                    for (String page : pages) checker.checkPage(page);
                    handler.post(() -> {
                        if (id == run) done.run();
                    });
                }).start();
            });
        }, 2000);
    }
}
