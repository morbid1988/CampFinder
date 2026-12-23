package com.campfinder.app;

import android.graphics.Bitmap;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks for the same product, in stock, in Iranian shops with strict checks on brand,
 * model code, special letter/version tokens, title keywords, and image dHash.
 * Call from a background thread.
 */
class IranChecker {
    private static final Pattern STOCK_PATTERN = Pattern.compile(
        "(?i)schema\\.org\\\\?/(InStock|OutOfStock)|availability\"[^>]{0,40}content=\"(in ?stock|out ?of ?stock)\""
    );
    private static final Pattern OUT_OF_STOCK_TEXT = Pattern.compile(
        "(?i)(ناموجود|اتمام\\s*موجودی|عدم\\s*موجودی|out\\s*of\\s*stock|sold\\s*out)"
    );
    private static final Pattern BLOCK_PAGE_TEXT = Pattern.compile(
        "(?i)(captcha|recaptcha|ddos-guard|cloudflare|access\\s*denied|forbidden|verify\\s*you\\s*are\\s*human)"
    );
    private static final Pattern OG_IMAGE_1 = Pattern.compile(
        "(?i)(?:property|name)=[\"']og:image[\"'][^>]*content=[\"']([^\"']+)[\"']"
    );
    private static final Pattern OG_IMAGE_2 = Pattern.compile(
        "(?i)content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"']og:image[\"']"
    );
    private static final Pattern CODE_TOKEN = Pattern.compile(
        "(?i)\\b[a-z]{1,4}[-_]?[0-9]{1,5}[a-z0-9]{0,3}\\b|\\b[0-9]{1,4}[-_]?[a-z]{1,4}\\b"
    );
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
        "the", "and", "for", "with", "from", "new", "hot", "sale", "mini", "set",
        "pack", "pcs", "pc", "unit", "units", "outdoor", "camping", "hiking",
        "خرید", "قیمت", "فروش", "اصل", "اورجینال", "مدل", "ست", "بسته", "عدد"
    ));
    private static final String[] VARIANT_TAGS = {
        "pro", "max", "ultra", "plus", "lite", "mini", "air", "se", "fe",
        "mk1", "mk2", "mk3", "v1", "v2", "v3", "gen1", "gen2", "gen3", "xl", "xxl"
    };

    private final Product p;
    private final String persianCategory;
    private long[] photo;

    IranChecker(Product p, String persianCategory) {
        this.p = p;
        this.persianCategory = persianCategory == null ? "" : persianCategory;
    }

    private String safeTitle() {
        return p.title == null ? "" : p.title;
    }

    private String safeBrand() {
        return p.brand == null ? "" : p.brand;
    }

    private String safeSpecs() {
        return p.specs == null ? "" : p.specs;
    }

    private String safeModel() {
        return p.model == null ? "" : p.model;
    }

    /** Most exact first: codes, full title with special tokens, then shorter fallbacks. */
    List<String> queries() {
        LinkedHashSet<String> q = new LinkedHashSet<>();
        String brand = realBrand();
        String specials = TextUtils.join(" ", extractSpecialTokens(safeTitle() + " " + safeModel()));
        if (usableModel()) {
            add(q, brand + " " + safeModel());
            add(q, safeModel());
            add(q, persianCategory + " " + brand + " " + safeModel());
        }
        String full = clean(safeTitle());
        add(q, full);
        if (!brand.isEmpty()) add(q, brand + " " + first(full, 10) + " " + specials);
        String specs = keySpecs();
        if (!specs.isEmpty()) add(q, first(full, 7) + " " + specs);
        add(q, first(full, 5) + " " + specials);
        if (!persianCategory.isEmpty() || !brand.isEmpty() || !specs.isEmpty()) {
            add(q, persianCategory + " " + brand + " " + specs);
        }
        List<String> out = new ArrayList<>(q);
        return out.size() > 6 ? out.subList(0, 6) : out;
    }

    List<String> googleQueries() {
        List<String> q = new ArrayList<>();
        String brand = realBrand();
        if (usableModel()) q.add("\"" + safeModel().trim() + "\" " + brand + " خرید قیمت");
        String full = clean(safeTitle());
        if (!full.isEmpty()) q.add("\"" + first(full, 6) + "\" خرید");
        String combo = (persianCategory + " " + brand + " " + keySpecs()).trim();
        if (!combo.isEmpty()) q.add(combo + " قیمت خرید");
        return q;
    }

    private static void add(LinkedHashSet<String> set, String query) {
        if (query == null) return;
        String s = query.trim().replaceAll("\\s+", " ");
        if (!s.isEmpty()) set.add(s);
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("[^\\p{L}\\p{N}._-]", " ").trim().replaceAll("\\s+", " ");
    }

    private static String first(String s, int count) {
        if (s == null || s.isEmpty() || count <= 0) return "";
        String[] words = s.split("\\s+");
        return TextUtils.join(" ", Arrays.copyOf(words, Math.min(count, words.length)));
    }

    /** Factory placeholders are not brands. */
    private String realBrand() {
        String b = safeBrand().trim();
        return b.matches("(?i)\\s*(oem|odm|none|no|custom(ized)?|n/?a)\\s*") ? "" : b;
    }

    private String keySpecs() {
        String specs = safeSpecs();
        if (specs.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String line : specs.split("\n")) {
            if (line.matches("(?i)(Capacity|Material|Size|Color):.*")) {
                int idx = line.indexOf(':');
                if (idx >= 0 && idx + 1 < line.length()) {
                    b.append(clean(line.substring(idx + 1))).append(' ');
                }
            }
        }
        return b.toString().trim().replaceAll("\\s+", " ");
    }

    private static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private boolean usableModel() {
        String m = norm(safeModel());
        return m.length() >= 3 && m.matches(".*[a-z].*") && m.matches(".*[0-9].*");
    }

    void checkShops() {
        Bitmap own = p.image == null || p.image.isEmpty() ? null : Net.image(p.image);
        if (own != null) {
            photo = hash(own);
            if (!own.isRecycled()) own.recycle();
        }
        digikala();
        torob();
    }

    private String fetchWithRetry(String url) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String body = Net.text(url);
                if (body != null && !body.trim().isEmpty() && !BLOCK_PAGE_TEXT.matcher(body).find()) {
                    return body;
                }
            } catch (Exception e) {
                String msg = String.valueOf(e.getMessage());
                if (attempt == 0 && (msg.contains("429") || msg.contains("50") || msg.contains("502") || msg.contains("503"))) {
                    try {
                        Thread.sleep(600L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private void digikala() {
        boolean answered = false;
        for (String q : queries()) {
            String body = fetchWithRetry("https://api.digikala.com/v1/search/?q=" + Uri.encode(q));
            if (body == null) continue;
            try {
                JSONObject root = new JSONObject(body);
                JSONObject data = root.optJSONObject("data");
                JSONArray items = data != null ? data.optJSONArray("products") : root.optJSONArray("products");
                if (items == null) continue;
                answered = true;
                for (int i = 0; i < items.length() && i < 10; i++) {
                    JSONObject o = items.optJSONObject(i);
                    if (o == null) continue;
                    String status = o.optString("status", "");
                    if (!status.isEmpty() && !"marketable".equals(status)) continue;
                    String title = o.optString("title_fa", "") + " " + o.optString("title_en", "");
                    JSONObject images = o.optJSONObject("images");
                    JSONObject main = images == null ? null : images.optJSONObject("main");
                    JSONArray urls = main == null ? null : main.optJSONArray("url");
                    String imgUrl = (urls != null && urls.length() > 0) ? urls.optString(0, "") : "";
                    if (!same(title, imgUrl)) continue;
                    JSONObject urlObj = o.optJSONObject("url");
                    String uri = urlObj == null ? "" : urlObj.optString("uri", "");
                    if (uri.isEmpty()) continue;
                    String fullUrl = uri.startsWith("http") ? uri : "https://www.digikala.com" + uri;
                    addUniqueLink("دیجی‌کالا", fullUrl);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        if (!answered) p.unchecked.add("دیجی‌کالا");
    }

    private void torob() {
        boolean answered = false;
        for (String q : queries()) {
            String body = fetchWithRetry(
                "https://api.torob.com/v4/base-product/search/?page=0&size=10&q=" + Uri.encode(q));
            if (body == null) continue;
            try {
                JSONObject root = new JSONObject(body);
                JSONArray items = root.optJSONArray("results");
                if (items == null) {
                    JSONObject data = root.optJSONObject("data");
                    items = data == null ? null : data.optJSONArray("results");
                }
                if (items == null) continue;
                answered = true;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject o = items.optJSONObject(i);
                    if (o == null) continue;
                    String priceText = o.optString("price_text", "");
                    if (o.optLong("price", 0) <= 0 || OUT_OF_STOCK_TEXT.matcher(priceText).find()) continue;
                    String title = o.optString("name1", "") + " " + o.optString("name2", "");
                    if (!same(title, o.optString("image_url", ""))) continue;
                    String url = o.optString("web_client_absolute_url", "");
                    if (url.isEmpty()) url = o.optString("web_client_url", "");
                    if (url.isEmpty()) continue;
                    if (url.startsWith("/")) url = "https://torob.com" + url;
                    addUniqueLink("ترب", url);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        if (!answered) p.unchecked.add("ترب");
    }

    /** Checks one shop page that came from Google. */
    void checkPage(String url) {
        if (url == null || url.isEmpty()) return;
        try {
            String html = fetchWithRetry(url);
            if (html == null) return;
            Uri uri = Uri.parse(url);
            String host = uri.getHost() == null ? "" : uri.getHost().replaceFirst("^www\\.", "");
            if (host.isEmpty()) return;
            if (!host.endsWith(".ir") && !html.contains("تومان")) return;
            Matcher stock = STOCK_PATTERN.matcher(html);
            if (!stock.find() || stock.group().toLowerCase(Locale.ROOT).contains("out")) return;
            String title = find(html, "(?is)<title[^>]*>(.*?)</title>") + " "
                + find(html, "(?is)<h1[^>]*>(.*?)</h1>");
            if (OUT_OF_STOCK_TEXT.matcher(title).find()) return;
            String image = findOgImage(html);
            if (same(title, image)) addUniqueLink(host, url);
        } catch (Exception ignored) {
        }
    }

    private void addUniqueLink(String source, String url) {
        for (String[] existing : p.links) {
            if (existing != null && existing.length >= 2 && url.equals(existing[1])) return;
        }
        p.links.add(new String[] {source, url});
    }

    private static String findOgImage(String html) {
        Matcher m1 = OG_IMAGE_1.matcher(html);
        if (m1.find()) return m1.group(1).trim();
        Matcher m2 = OG_IMAGE_2.matcher(html);
        if (m2.find()) return m2.group(1).trim();
        return "";
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1).replaceAll("<[^>]+>", " ") : "";
    }

    private boolean same(String title, String image) {
        String safeT = title == null ? "" : title.toLowerCase(Locale.ROOT);
        String brandNorm = norm(realBrand());
        boolean hasBrand = !brandNorm.isEmpty() && brandNorm.length() > 1 && norm(safeT).contains(brandNorm);

        if (hasConflictingVariants(safeTitle(), title)) return false;

        boolean modelMatch = usableModel()
            && Pattern.compile("(?<![a-z0-9])" + loose(safeModel()) + "(?![a-z0-9])").matcher(safeT).find();

        List<String> srcCodes = extractSpecialTokens(safeTitle() + " " + safeModel());
        List<String> dstCodes = extractSpecialTokens(title);
        boolean codesMatch = srcCodes.isEmpty() || containsAllCodes(safeT, srcCodes);
        if (!srcCodes.isEmpty() && !dstCodes.isEmpty() && !codesMatch) return false;

        double overlap = keywordOverlap(safeTitle(), title);
        int different = photoDifference(image); // out of 256

        if (modelMatch && hasBrand && codesMatch && overlap >= 0.25) return true;
        if (modelMatch && codesMatch && different <= 42) return true;
        if (codesMatch && overlap >= 0.55 && different <= 36) return true;
        return overlap >= 0.45 && different <= 18;
    }

    private static boolean hasConflictingVariants(String src, String dst) {
        String a = norm(src);
        String b = norm(dst);
        if (a.isEmpty() || b.isEmpty()) return false;
        Set<String> srcTags = new HashSet<>();
        Set<String> dstTags = new HashSet<>();
        for (String tag : VARIANT_TAGS) {
            if (src.toLowerCase(Locale.ROOT).matches(".*\\b" + tag + "\\b.*")) srcTags.add(tag);
            if (dst != null && dst.toLowerCase(Locale.ROOT).matches(".*\\b" + tag + "\\b.*")) dstTags.add(tag);
        }
        if (srcTags.isEmpty() && dstTags.isEmpty()) return false;
        return !srcTags.equals(dstTags);
    }

    private static List<String> extractSpecialTokens(String text) {
        if (text == null || text.isEmpty()) return Collections.emptyList();
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        Matcher m = CODE_TOKEN.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String n = norm(m.group());
            if (n.length() >= 2) tokens.add(n);
        }
        return new ArrayList<>(tokens);
    }

    private static boolean containsAllCodes(String targetLower, List<String> codes) {
        String normTarget = norm(targetLower);
        int matched = 0;
        for (String code : codes) {
            if (normTarget.contains(code)) matched++;
        }
        return matched >= Math.max(1, (int) Math.ceil(codes.size() * 0.6));
    }

    private static double keywordOverlap(String a, String b) {
        Set<String> sa = meaningfulTokens(a);
        Set<String> sb = meaningfulTokens(b);
        if (sa.isEmpty() || sb.isEmpty()) return 0.0;
        int hits = 0;
        for (String tok : sa) {
            if (sb.contains(tok)) hits++;
        }
        return (double) hits / Math.min(sa.size(), sb.size());
    }

    private static Set<String> meaningfulTokens(String s) {
        Set<String> out = new HashSet<>();
        if (s == null || s.isEmpty()) return out;
        String[] parts = s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        for (String part : parts) {
            if (part.length() < 2 || STOP_WORDS.contains(part)) continue;
            out.add(part);
        }
        return out;
    }

    private int photoDifference(String image) {
        if (photo == null || image == null) return 256;
        String cleanImg = image.trim();
        if (cleanImg.startsWith("//")) cleanImg = "https:" + cleanImg;
        if (!cleanImg.startsWith("http")) return 256;
        Bitmap other = Net.image(cleanImg);
        if (other == null) return 256;
        long[] h = hash(other);
        if (!other.isRecycled()) other.recycle();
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
            b.append(Pattern.quote(String.valueOf(n.charAt(i))));
        }
        return b.toString();
    }

    /** 256-bit difference hash. */
    private static long[] hash(Bitmap image) {
        Bitmap s = Bitmap.createScaledBitmap(image, 17, 16, true);
        long[] out = new long[4];
        try {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int bit = y * 16 + x;
                    if (light(s.getPixel(x, y)) > light(s.getPixel(x + 1, y))) {
                        out[bit / 64] |= 1L << (bit % 64);
                    }
                }
            }
        } finally {
            if (s != image && !s.isRecycled()) s.recycle();
        }
        return out;
    }

    private static int light(int c) {
        return ((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255);
    }
}
