package com.campfinder.app;

import android.graphics.Bitmap;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks for exactly the same product, in stock, in Iranian shops. A listing counts only if its
 * title carries the same model code, or its photo is nearly identical to the Alibaba photo.
 * Call from a background thread.
 */
class IranChecker {
    private final Product p;
    private final String persianCategory;
    private long[] photo;

    IranChecker(Product p, String persianCategory) {
        this.p = p;
        this.persianCategory = persianCategory;
    }

    /** Most exact first: codes, then the complete name, then name with its key specifications. */
    List<String> queries() {
        LinkedHashSet<String> q = new LinkedHashSet<>();
        String brand = realBrand();
        if (usableModel()) {
            add(q, brand + " " + p.model);
            add(q, p.model);
            add(q, persianCategory + " " + brand + " " + p.model);
        }
        String full = clean(p.title);
        add(q, full);
        add(q, brand + " " + first(full, 12));
        add(q, first(full, 8) + " " + keySpecs());
        add(q, first(full, 5));
        add(q, persianCategory + " " + brand + " " + keySpecs());
        return new ArrayList<>(q);
    }

    List<String> googleQueries() {
        List<String> q = new ArrayList<>();
        if (usableModel()) q.add("\"" + p.model + "\" " + realBrand() + " خرید قیمت");
        q.add(clean(p.title) + " خرید");
        q.add((persianCategory + " " + realBrand() + " " + keySpecs()).trim() + " قیمت خرید");
        return q;
    }

    private static void add(LinkedHashSet<String> set, String query) {
        String s = query.trim().replaceAll("\\s+", " ");
        if (!s.isEmpty()) set.add(s);
    }

    private static String clean(String s) {
        return s.replaceAll("[^\\p{L}\\p{N} .-]", " ").trim().replaceAll("\\s+", " ");
    }

    private static String first(String s, int count) {
        String[] words = s.split(" ");
        return TextUtils.join(" ", Arrays.copyOf(words, Math.min(count, words.length)));
    }

    /** Factory placeholders are not brands. */
    private String realBrand() {
        return p.brand.matches("(?i)\\s*(oem|odm|none|no|custom(ized)?|n/?a)\\s*") ? "" : p.brand.trim();
    }

    private String keySpecs() {
        StringBuilder b = new StringBuilder();
        for (String line : p.specs.split("\n")) {
            if (line.matches("(Capacity|Material|Size|Color):.*")) {
                b.append(clean(line.substring(line.indexOf(':') + 1))).append(' ');
            }
        }
        return b.toString().trim();
    }

    private static String norm(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private boolean usableModel() {
        String m = norm(p.model);
        return m.length() >= 4 && m.matches(".*[a-z].*") && m.matches(".*[0-9].*");
    }

    void checkShops() {
        Bitmap own = Net.image(p.image);
        if (own != null) photo = hash(own);
        digikala();
        torob();
    }

    private void digikala() {
        boolean answered = false;
        for (String q : queries()) {
            try {
                JSONArray items = new JSONObject(Net.text("https://api.digikala.com/v1/search/?q="
                    + Uri.encode(q))).getJSONObject("data").getJSONArray("products");
                answered = true;
                for (int i = 0; i < items.length() && i < 10; i++) {
                    JSONObject o = items.getJSONObject(i);
                    if (!"marketable".equals(o.optString("status"))) continue;
                    String title = o.optString("title_fa") + " " + o.optString("title_en");
                    JSONObject images = o.optJSONObject("images");
                    JSONObject main = images == null ? null : images.optJSONObject("main");
                    JSONArray urls = main == null ? null : main.optJSONArray("url");
                    if (!same(title, urls == null ? "" : urls.optString(0))) continue;
                    String uri = o.getJSONObject("url").getString("uri");
                    p.links.add(new String[] {"دیجی‌کالا", "https://www.digikala.com" + uri});
                    return;
                }
            } catch (Exception ignored) {
                // Try the next wording.
            }
        }
        if (!answered) p.unchecked.add("دیجی‌کالا");
    }

    private void torob() {
        boolean answered = false;
        for (String q : queries()) {
            try {
                JSONArray items = new JSONObject(Net.text(
                    "https://api.torob.com/v4/base-product/search/?page=0&size=10&q=" + Uri.encode(q)))
                    .getJSONArray("results");
                answered = true;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject o = items.getJSONObject(i);
                    if (o.optLong("price") <= 0 || o.optString("price_text").contains("ناموجود")) continue;
                    String title = o.optString("name1") + " " + o.optString("name2");
                    if (!same(title, o.optString("image_url"))) continue;
                    String url = o.getString("web_client_absolute_url");
                    if (url.startsWith("/")) url = "https://torob.com" + url;
                    p.links.add(new String[] {"ترب", url});
                    return;
                }
            } catch (Exception ignored) {
                // Try the next wording.
            }
        }
        if (!answered) p.unchecked.add("ترب");
    }

    /** Checks one shop page that came from Google. */
    void checkPage(String url) {
        try {
            String html = Net.text(url);
            String host = String.valueOf(Uri.parse(url).getHost()).replaceFirst("^www\\.", "");
            if (!host.endsWith(".ir") && !html.contains("تومان")) return;
            // The product's own data must say it is in stock.
            Matcher stock = Pattern.compile("(?i)schema\\.org\\\\?/(InStock|OutOfStock)"
                + "|availability\"[^>]{0,40}content=\"(in ?stock|out ?of ?stock)\"").matcher(html);
            if (!stock.find() || stock.group().toLowerCase().contains("out")) return;
            String title = find(html, "(?is)<title[^>]*>(.*?)</title>") + " "
                + find(html, "(?is)<h1[^>]*>(.*?)</h1>");
            String image = find(html, "(?i)property=\"og:image\"\\s+content=\"([^\"]+)\"");
            if (same(title, image)) p.links.add(new String[] {host, url});
        } catch (Exception ignored) {
            // A page that cannot be verified is not shown.
        }
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : "";
    }

    private boolean same(String title, String image) {
        boolean code = usableModel() && Pattern.compile("(?<![a-z0-9])" + loose(p.model) + "(?![a-z0-9])")
            .matcher(title.toLowerCase()).find();
        // A model code alone can belong to another maker's product: ask for the brand or a similar photo.
        if (code && !realBrand().isEmpty() && norm(title).contains(norm(realBrand()))
                && norm(realBrand()).length() > 1) return true;
        int different = photoDifference(image); // out of 256
        return different <= (code ? 60 : 24);
    }

    private int photoDifference(String image) {
        if (photo == null || !image.startsWith("http")) return 256;
        Bitmap other = Net.image(image);
        if (other == null) return 256;
        long[] h = hash(other);
        int different = 0;
        for (int i = 0; i < h.length; i++) different += Long.bitCount(h[i] ^ photo[i]);
        return different;
    }

    /** "AB-123" also matches "AB 123" and "ab123". */
    private static String loose(String model) {
        String n = norm(model);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            if (i > 0) b.append("[ _-]?");
            b.append(n.charAt(i));
        }
        return b.toString();
    }

    /** 256-bit difference hash. */
    private static long[] hash(Bitmap image) {
        Bitmap s = Bitmap.createScaledBitmap(image, 17, 16, true);
        long[] out = new long[4];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int bit = y * 16 + x;
                if (light(s.getPixel(x, y)) > light(s.getPixel(x + 1, y))) out[bit / 64] |= 1L << (bit % 64);
            }
        }
        return out;
    }

    private static int light(int c) {
        return ((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255);
    }
}
