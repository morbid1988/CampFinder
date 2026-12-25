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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
        + "if(!/[/]product(-detail)?[/].*[0-9]{6,}[.]html$/.test(url))continue;"
        + "var box=a;while(box.parentElement&&box.parentElement!==document.body&&one(box.parentElement,url))box=box.parentElement;"
        + "var text=(box.innerText||'').slice(0,1500);if(!/[$€¥￥]\\s*[0-9]/.test(text))continue;seen[url]=1;"
        + "var img=box.querySelector('img');var src=img?(img.getAttribute('data-src')||img.currentSrc||img.src||''):'';"
        + "if(src.indexOf('//')===0)src='https:'+src;"
        + "out.push({url:url,text:text,img:src,title:((img&&img.alt)||a.title||a.innerText||'').trim()});}"
        + "window.scrollBy(0,1400);return out;})()";

    private static final String DETAIL_JS = "(function(){if(window.__old)return null;"
        + "function meta(n){var m=document.querySelector('meta[property=\"'+n+'\"],meta[name=\"'+n+'\"]');return m?m.content:'';}"
        + "window.scrollBy(0,1500);var t=(document.body&&document.body.innerText)||'';"
        + "var s=t.match(/package size[^0-9]{0,20}([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*cm/i);"
        + "var w=t.match(/gross weight[^0-9]{0,20}([0-9.]+)\\s*kg/i);"
        + "var lines=t.split(/[\\n\\t]+/).map(function(x){return x.trim();}).filter(Boolean);"
        + "function attr(re){for(var i=0;i<lines.length-1;i++){if(re.test(lines[i]))return lines[i+1].slice(0,60);}return '';}"
        + "var names=['Model Number','Brand Name','Material','Size','Color','Capacity','Weight','Type','Place of Origin'];"
        + "var kv={},n=0;function put(a,b){if(!a||!b)return;var k=(a.textContent||'').trim().replace(/[:：]$/,''),"
        + "v=(b.textContent||'').trim();if(k&&v&&k!==v&&k.length<40&&v.length<120&&!/[$€¥]/.test(k+v)&&!kv[k]&&n<30){kv[k]=v;n++;}}"
        + "document.querySelectorAll('tr').forEach(function(r){var c=r.children;for(var i=0;i+1<c.length;i+=2)put(c[i],c[i+1]);});"
        + "document.querySelectorAll('dt').forEach(function(d){put(d,d.nextElementSibling);});"
        + "document.querySelectorAll('[class*=attribute i],[class*=property i],[class*=spec i]').forEach(function(z){"
        + "z.querySelectorAll('*').forEach(function(e){var c=e.children;if(c.length===2&&!c[0].children.length)put(c[0],c[1]);});});"
        + "names.forEach(function(m){var v=attr(new RegExp('^'+m+':?$','i'));if(v&&!kv[m])kv[m]=v;});"
        + "var specs=Object.keys(kv).map(function(k){return k+': '+kv[k];});"
        + "var h=document.querySelector('h1');var ti=(h&&(h.innerText||h.textContent)||'').trim();"
        + "if(!ti||/^(products?|product list|categories|alibaba)$/i.test(ti))ti=meta('og:title')||document.title||'';"
        + "ti=ti.replace(/\\s*[-|]\\s*Alibaba\\.com.*$/i,'').trim();"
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
        + "if(!s||!w){var all=t+'\\n'+specs.join('\\n')+'\\n'+((document.body&&document.body.textContent)||'');"
        + "s=s||all.match(/package size[^0-9]{0,20}([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*[xX*×]\\s*([0-9.]+)\\s*cm/i);"
        + "w=w||all.match(/gross weight[^0-9]{0,20}([0-9.]+)\\s*kg/i);}"
        + "var ogImg=(meta('og:image')||'').replace(/^\\/\\//,'https://');"
        + "return {pack:s?s[1]+' × '+s[2]+' × '+s[3]+' cm':'',images:imgs,side:s?Math.max(+s[1],+s[2],+s[3]):-1,weight:w?+w[1]:-1,"
        + "img:ogImg,title:ti,model:kv['Model Number']||attr(/^model (number|no\\.?):?$/i),"
        + "brand:kv['Brand Name']||attr(/^brand( name)?:?$/i),specs:specs.join('\\n'),"
        + "ready:t.length>1500,gold:/gold supplier|verified supplier/i.test(t),href:location.href};})()";

    /** Targeted cleanup for overlays/banners/app-prompts without touching products or media. */
    private static final String CLEAN_POST_CAPTCHA_JS = "(function(){"
        + "var sel='[class*=\"cookie-banner\" i],[class*=\"gdpr\" i],[id*=\"cookie\" i],"
        + "[class*=\"download-app\" i],[class*=\"app-banner\" i],[data-role=\"app-banner\"],"
        + "[class*=\"smart-banner\" i],[class*=\"open-app\" i],[class*=\"promo-modal\" i]';"
        + "document.querySelectorAll(sel).forEach(function(el){"
        + "  try{el.style.setProperty('display','none','important');el.remove();}catch(e){}"
        + "});"
        + "document.querySelectorAll('div,section,aside').forEach(function(el){"
        + "  if(el===document.body||el===document.documentElement)return;"
        + "  var st=getComputedStyle(el);"
        + "  if((st.position==='fixed'||st.position==='sticky')&&el.getBoundingClientRect().height<360){"
        + "    if(/open in app|download app|cookie|agree|accept|ad\\b/i.test(el.innerText||'')){"
        + "      el.style.setProperty('display','none','important');"
        + "    }"
        + "  }"
        + "});"
        + "})()";

    /** JavaScript function that returns the visible slider of Alibaba's human check, or null. */
    static final String FIND_SLIDER = "function(){var s=['.nc_scale','.nc-container','#nocaptcha','[id^=nc_][id$=_wrapper]',"
        + "'iframe[src*=punish]','iframe[src*=captcha]','.baxia-dialog','.baxia-dialog-content','[id*=baxia]'];"
        + "for(var i=0;i<s.length;i++){var l=document.querySelectorAll(s[i]);for(var j=0;j<l.length;j++){"
        + "var r=l[j].getBoundingClientRect(),ok=r.width>40&&r.height>20&&r.bottom>0&&r.right>0;"
        + "for(var n=l[j];ok&&n&&n.nodeType===1;n=n.parentElement){var c=getComputedStyle(n);"
        + "if(c.display==='none'||c.visibility==='hidden'||+c.opacity===0)ok=false;}"
        + "if(ok)return l[j];}}return null;}";

    /** Hides everything except the slider bar and returns its viewport rect. */
    static final String ISOLATE_SLIDER_JS = "(function(){"
        + "var slider=(" + FIND_SLIDER + ")();"
        + "var keep=new Set();"
        + "if(slider){for(var n=slider;n&&n!==document.documentElement;n=n.parentElement)keep.add(n);}"
        + "var all=document.querySelectorAll('body *');"
        + "for(var i=0;i<all.length;i++){var el=all[i];"
        + "if(keep.has(el)||(slider&&el.contains(slider))||(slider&&slider.contains(el)))continue;"
        + "el.style.setProperty('opacity','0','important');"
        + "el.style.setProperty('visibility','hidden','important');"
        + "el.style.setProperty('pointer-events','none','important');}"
        + "if(document.documentElement){document.documentElement.style.setProperty('background','transparent','important');document.documentElement.style.setProperty('overflow','hidden','important');}"
        + "if(document.body){document.body.style.setProperty('background','transparent','important');document.body.style.setProperty('overflow','hidden','important');}"
        + "if(!slider)return null;"
        + "var r=slider.getBoundingClientRect(),v=window.visualViewport;"
        + "var ox=v?v.offsetLeft:0,oy=v?v.offsetTop:0,vw=v?v.width:window.innerWidth;"
        + "return [r.left-ox,r.top-oy,r.width,r.height,vw];})()";

    static final String[] WORDS = {
        "camping tent", "sleeping bag", "camping backpack", "camping stove", "camping cookware",
        "camping lantern", "hiking clothing", "camping multitool", "camping chair table",
        "outdoor survival kit"
    };
    static final String[] CATEGORIES = {
        "چادر و سرپناه", "کیسه خواب و زیرانداز", "کوله‌پشتی", "پخت‌وپز و اجاق", "ظروف و قمقمه",
        "روشنایی و چراغ", "لباس و کفش کوهنوردی", "ابزار و چاقو", "مبلمان کمپ", "ایمنی و کمک‌های اولیه"
    };
    static final int[] PRICES = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 200};
    static final int[] ORDERS = {1, 2, 3, 5};

    private static final String[] CLASS_QUERY_PREFIX = {
        "luxury premium ",
        "smart modular multifunctional ",
        "sleek led innovative "
    };

    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    final WebView web;
    private int run;
    private int[] picked;
    private final List<Product> found = new ArrayList<>();
    private final List<String> urls = new ArrayList<>();
    private List<Product> candidates;
    private boolean closest;
    private int noSize;
    private Runnable timeoutTask;
    boolean running, waitingForHuman;

    SearchEngine(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
        web = browser(appContext);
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
        w.setBackgroundColor(0x00000000);
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://") && !url.startsWith("http://");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                try {
                    view.evaluateJavascript(CLEAN_POST_CAPTCHA_JS, null);
                } catch (Exception ignored) {
                }
            }
        });
        offscreen(w);
        return w;
    }

    /** Detaches the browser from any popup and keeps it hidden off-screen. */
    static void offscreen(WebView w) {
        if (w.getParent() != null) ((ViewGroup) w.getParent()).removeView(w);
        w.setVisibility(View.GONE);
        w.setAlpha(0f);
        w.setLayerType(View.LAYER_TYPE_NONE, null);
        w.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        w.layout(0, 0, 1280, 2400);
        if (!Net.AGENT.equals(w.getSettings().getUserAgentString())) w.getSettings().setUserAgentString(Net.AGENT);
        w.setScaleX(1);
        w.setScaleY(1);
        w.setTranslationX(0);
        w.setTranslationY(0);
    }

    void start(int[] choices) {
        cancel();
        picked = choices.clone();
        found.clear();
        urls.clear();
        noSize = 0;
        closest = false;
        running = true;
        final int currentRun = run;
        timeoutTask = () -> {
            if (currentRun == run && running) {
                fail("جستجو بیش از حد طول کشید. دوباره امتحان کن.");
            }
        };
        handler.postDelayed(timeoutTask, 12 * 60 * 1000L);
        loadRound(run, 0);
    }

    void cancel() {
        run++;
        running = false;
        waitingForHuman = false;
        if (timeoutTask != null) {
            handler.removeCallbacks(timeoutTask);
            timeoutTask = null;
        }
        handler.removeCallbacksAndMessages(null);
    }

    void fail(String message) {
        if (!running && timeoutTask == null) return;
        cancel();
        listener.onFail(message);
    }

    private void deliver(Product p, boolean isClosest) {
        if (!running) return;
        cancel();
        listener.onFound(p, isClosest);
    }

    private void load(final WebView w, final String url) {
        w.evaluateJavascript("window.__old=1;", ignored -> w.loadUrl(url));
    }

    private static boolean blocked(WebView w) {
        String url = String.valueOf(w.getUrl()).toLowerCase(Locale.US);
        String name = String.valueOf(w.getTitle()).toLowerCase(Locale.US);
        return url.contains("punish") || url.contains("captcha") || url.contains("/sorry/")
            || url.contains("_____tmd_____")
            || name.contains("captcha") || name.contains("verification") || name.contains("security");
    }

    private boolean isAlreadyInHistory(Product p) {
        if (p == null) return false;
        List<HistoryStore.Entry> entries = HistoryStore.loadAndPrune(appContext);
        if (entries.isEmpty()) return false;
        Set<String> seenUrls = new HashSet<>();
        Set<String> seenTitles = new HashSet<>();
        for (HistoryStore.Entry e : entries) {
            if (e.productUrl != null && !e.productUrl.trim().isEmpty()) {
                seenUrls.add(e.productUrl.trim().split("\\?")[0]);
            }
            if (e.title != null && !e.title.trim().isEmpty()) {
                seenTitles.add(e.title.trim().toLowerCase(Locale.US));
            }
        }
        String candUrl = p.url != null ? p.url.trim().split("\\?")[0] : "";
        String candTitle = p.title != null ? p.title.trim().toLowerCase(Locale.US) : "";
        return (!candUrl.isEmpty() && seenUrls.contains(candUrl))
            || (!candTitle.isEmpty() && seenTitles.contains(candTitle));
    }

    private void checkHuman(final int id, final Runnable needed, final Runnable clear) {
        web.evaluateJavascript("(function(){if((" + FIND_SLIDER + ")())return 'slider';"
            + "var txt=(document.body&&document.body.innerText)||'';"
            + "if(/errorvchop|slide to verify|drag the slider|verify you are human/i.test(txt))return 'slider';"
            + "return document.readyState==='complete'&&document.body"
            + "&&txt.length>200?'clear':'loading';})()", value -> {
            if (id != run || !running) return;
            if (blocked(web) || "\"slider\"".equals(value)) needed.run();
            else clear.run();
        });
    }

    private void waitForHuman(final int id, final Runnable resume) {
        if (!waitingForHuman) {
            waitingForHuman = true;
            listener.onCaptcha();
        }
        watchHuman(id, resume, 0);
    }

    private void watchHuman(final int id, final Runnable resume, final int clearLooks) {
        handler.postDelayed(() -> {
            if (id != run || !running) return;
            checkHuman(id, () -> watchHuman(id, resume, 0), () -> {
                if (web.getProgress() < 100) {
                    watchHuman(id, resume, 0);
                    return;
                }
                if (clearLooks < 1) {
                    watchHuman(id, resume, clearLooks + 1);
                    return;
                }
                waitingForHuman = false;
                try {
                    web.evaluateJavascript(CLEAN_POST_CAPTCHA_JS, null);
                } catch (Exception ignored) {
                }
                offscreen(web);
                CookieManager.getInstance().flush();
                listener.onCaptchaPassed();
                resume.run();
            });
        }, 800);
    }

    private void loadRound(int id, int round) {
        if (id != run || !running) return;
        int catIdx = Math.max(0, Math.min(WORDS.length - 1, picked[0]));
        int priceIdx = Math.max(0, Math.min(PRICES.length - 1, picked[1]));
        int orderIdx = Math.max(0, Math.min(ORDERS.length - 1, picked[2]));
        int classIdx = picked.length > 3 ? Math.max(0, Math.min(CLASS_QUERY_PREFIX.length - 1, picked[3])) : 0;

        String words = WORDS[catIdx];
        if (round == 0) words = CLASS_QUERY_PREFIX[classIdx] + words;
        else if (round == 1) words = "innovative " + words;

        String url = "https://www.alibaba.com/trade/search?SearchText=" + Uri.encode(words)
            + "&pricet=" + PRICES[priceIdx] + "&moqt=" + ORDERS[orderIdx];
        if (round >= 2) url += "&page=" + Math.min(5, round);
        load(web, url);
        pollList(id, round, 0);
    }

    private void pollList(final int id, final int round, final int attempt) {
        handler.postDelayed(() -> {
            if (id != run || !running) return;
            checkHuman(id, () -> waitForHuman(id, () -> loadRound(id, round)), () ->
            web.evaluateJavascript(LIST_JS, value -> {
                if (id != run || !running) return;
                readList(value);
                int matching = 0;
                for (Product p : found) if (misses(p) == 0) matching++;
                if ((matching < 3 && attempt < 2) || (found.isEmpty() && attempt < 6)) {
                    pollList(id, round, attempt + 1);
                } else if (matching < 3 && round < 4) {
                    loadRound(id, round + 1);
                } else {
                    choose(id);
                }
            }));
        }, 1200);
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
                if (isAlreadyInHistory(p)) continue;
                found.add(p);
            }
        } catch (Exception ignored) {
        }
    }

    private static void parseCard(String text, Product p) {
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
        int priceIdx = Math.max(0, Math.min(PRICES.length - 1, picked[1]));
        if (!(p.price > 0 && p.price <= PRICES[priceIdx])) count++;
        int orderIdx = Math.max(0, Math.min(ORDERS.length - 1, picked[2]));
        boolean orderOk = orderIdx == 0 ? (p.moq == 1) : (p.moq > 0 && p.moq <= ORDERS[orderIdx]);
        if (!orderOk) count++;
        if (p.years >= 0 && p.years <= 3) count++;
        return count;
    }

    /** Hybrid Score (0..100): 35% trust/rating, 30% innovation, 20% luxury/polish, 15% price/MOQ fit. */
    double hybridScore(Product p) {
        int classIdx = picked != null && picked.length > 3 ? picked[3] : 0;

        double trust = p.rating > 0 ? Math.min(1.0, p.rating / 5.0) * 0.60 : 0.35;
        if (p.gold) trust += 0.18;
        if (p.years > 0) trust += Math.min(0.22, p.years / 20.0);
        trust = Math.min(1.0, trust);

        String hay = ((p.title != null ? p.title : "") + " " + (p.specs != null ? p.specs : "")).toLowerCase(Locale.ROOT);
        double innovation = 0.45;
        if (hay.matches(".*(modular|smart|multi.?function|foldable|magnetic|rechargeable|portable|ultra|pro|wireless|auto).*")) {
            innovation += 0.40;
        }
        if (hay.matches(".*(cable|case|generic|plain|basic|simple|holder|strap).*")) {
            innovation -= 0.30;
        }
        innovation = Math.max(0.0, Math.min(1.0, innovation));

        double polish = 0.25;
        int imgCount = p.images != null ? p.images.size() : (p.image != null && !p.image.isEmpty() ? 1 : 0);
        polish += Math.min(0.35, imgCount * 0.10);
        if (p.specs != null && p.specs.length() > 24) polish += 0.25;
        if (p.pack != null && !p.pack.isEmpty()) polish += 0.15;
        polish = Math.min(1.0, polish);

        int priceIdx = Math.max(0, Math.min(PRICES.length - 1, picked[1]));
        double maxPrice = PRICES[priceIdx];
        int orderIdx = Math.max(0, Math.min(ORDERS.length - 1, picked[2]));
        boolean orderOk = orderIdx == 0 ? (p.moq == 1) : (p.moq > 0 && p.moq <= ORDERS[orderIdx]);
        double fit = orderOk ? 0.65 : 0.15;
        if (p.price > 0 && maxPrice > 0) {
            double ratio = Math.min(1.0, p.price / maxPrice);
            fit += (1.0 - Math.abs(ratio - 0.55)) * 0.35;
        }
        fit = Math.max(0.0, Math.min(1.0, fit));

        double bonus = 0.0;
        if (classIdx == 0) bonus = polish * 0.08 + trust * 0.07;
        else if (classIdx == 1) bonus = innovation * 0.12;
        else bonus = Math.min(0.12, imgCount * 0.03 + (hay.contains("led") || hay.contains("display") ? 0.04 : 0.0));

        return Math.max(0.0, Math.min(100.0, (trust * 0.35 + innovation * 0.30 + polish * 0.20 + fit * 0.15 + bonus) * 100.0));
    }

    private void choose(int id) {
        if (id != run || !running) return;
        if (found.isEmpty()) {
            fail("محصول جدیدی خارج از لیست آرشیو پیدا نشد.");
            return;
        }
        Collections.sort(found, (a, b) -> misses(a) != misses(b)
            ? misses(a) - misses(b) : Double.compare(hybridScore(b), hybridScore(a)));
        candidates = new ArrayList<>();
        for (Product p : found) if (misses(p) == 0) candidates.add(p);
        if (candidates.isEmpty()) {
            closest = true;
            int least = misses(found.get(0));
            for (Product p : found) if (misses(p) == least) candidates.add(p);
        }
        inspect(id, 0);
    }

    private void inspect(int id, int index) {
        if (id != run || !running) return;
        if (index >= candidates.size() || index >= 30) {
            fail(noSize == index
                ? "محصولی با ابعاد و وزن مشخص پیدا نشد."
                : "محصولی با همه شرط‌ها پیدا نشد. فیلترها را تغییر بده.");
            return;
        }
        load(web, candidates.get(index).url);
        pollDetail(id, index, 0);
    }

    private void pollDetail(final int id, final int index, final int attempt) {
        handler.postDelayed(() -> {
            if (id != run || !running) return;
            checkHuman(id, () -> waitForHuman(id, () -> inspect(id, index)), () ->
            web.evaluateJavascript(DETAIL_JS, value -> {
                if (id != run || !running) return;
                Product p = candidates.get(index);
                boolean ready = false;
                try {
                    JSONObject o = new JSONObject(value);
                    if (o.optString("href").contains(p.id())) {
                        p.side = o.optDouble("side", -1);
                        p.weight = o.optDouble("weight", -1);
                        p.gold = o.optBoolean("gold");
                        p.model = o.optString("model");
                        p.brand = o.optString("brand");
                        p.specs = o.optString("specs");
                        p.pack = o.optString("pack");
                        JSONArray pictures = o.optJSONArray("images");
                        p.images.clear();
                        for (int i = 0; pictures != null && i < pictures.length(); i++) {
                            p.images.add(pictures.getString(i));
                        }
                        if (o.optString("img").startsWith("http")) p.image = o.getString("img");
                        String title = o.optString("title");
                        if (!title.isEmpty() && !title.matches("(?i)^(products?|product list|categories)$")) {
                            p.title = title;
                        }
                        ready = o.optBoolean("ready");
                    }
                } catch (Exception ignored) {
                }
                if ((!ready || p.known() < 2 || p.specs.isEmpty()) && attempt < 6) {
                    pollDetail(id, index, attempt + 1);
                } else {
                    judge(id, index, p);
                }
            }));
        }, 1250);
    }

    private void judge(int id, int index, Product p) {
        if (id != run || !running) return;
        if (isAlreadyInHistory(p)) {
            inspect(id, index + 1);
            return;
        }
        if (p.url == null || !p.url.matches(".*[/]product(-detail)?[/].*[0-9]{6,}[.]html.*")) {
            inspect(id, index + 1);
            return;
        }
        if (p.side <= 0 || p.weight <= 0) {
            noSize++;
            inspect(id, index + 1);
        } else if (!closest && (p.side >= 50 || p.weight >= 20)) {
            inspect(id, index + 1);
        } else {
            deliver(p, closest);
        }
    }
}
