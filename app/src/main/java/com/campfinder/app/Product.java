package com.campfinder.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Product {
    private static final Pattern ID_PATTERN = Pattern.compile("([0-9]{6,})(?:\\.html)?$");

    public String url = "";
    public String title = "";
    public String image = "";
    public String pack = "";
    public String specs = "";
    public String model = "";
    public String brand = "";

    public double price = -1;
    public int moq = -1;
    public int years = -1;
    public double rating = -1;
    public double side = -1;
    public double weight = -1;
    public boolean gold;

    public final List<String> images = new ArrayList<>();
    public final List<String[]> links = new ArrayList<>();
    public final List<String> unchecked = new ArrayList<>();

    public String id() {
        if (url == null || url.isEmpty()) return "";
        String clean = url.trim();
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        Matcher m = ID_PATTERN.matcher(clean);
        if (m.find()) return m.group(1);

        int slash = clean.lastIndexOf('/');
        String tail = slash >= 0 ? clean.substring(slash + 1) : clean;
        if (tail.endsWith(".html")) tail = tail.substring(0, tail.length() - 5);
        int dash = tail.lastIndexOf('_');
        return dash >= 0 ? tail.substring(dash + 1) : tail;
    }

    public int known() {
        int n = 0;
        if (side > 0) n++;
        if (weight > 0) n++;
        if (model != null && !model.trim().isEmpty()) n++;
        if (brand != null && !brand.trim().isEmpty()) n++;
        return n;
    }

    public double score() {
        double s = 0;
        if (gold) s += 10;
        if (years > 0) s += Math.min(years, 15);
        if (rating > 0) s += rating * 2;
        if (price > 0) s += Math.max(0, 50 - price) * 0.1;
        return s;
    }

    /** Hybrid Score (0..100): 35% trust/rating, 30% innovation, 20% luxury/polish, 15% price/MOQ fit. */
    public double hybridScore(double maxPrice, int orderMax, int classIndex) {
        double trust = rating > 0 ? Math.min(1.0, rating / 5.0) * 0.60 : 0.35;
        if (gold) trust += 0.18;
        if (years > 0) trust += Math.min(0.22, years / 20.0);
        trust = Math.min(1.0, trust);

        String hay = ((title != null ? title : "") + " " + (specs != null ? specs : "")).toLowerCase(Locale.ROOT);
        double innovation = 0.45;
        if (hay.matches(".*(modular|smart|multi.?function|foldable|magnetic|rechargeable|portable|ultra|pro|wireless|auto).*")) {
            innovation += 0.40;
        }
        if (hay.matches(".*(cable|case|generic|plain|basic|simple|holder|strap).*")) {
            innovation -= 0.30;
        }
        innovation = Math.max(0.0, Math.min(1.0, innovation));

        double polish = 0.25;
        int imgCount = images.size() > 0 ? images.size() : (image != null && !image.isEmpty() ? 1 : 0);
        polish += Math.min(0.35, imgCount * 0.10);
        if (specs != null && specs.length() > 24) polish += 0.25;
        if (pack != null && !pack.isEmpty()) polish += 0.15;
        polish = Math.min(1.0, polish);

        boolean orderOk = orderMax <= 1 ? (moq == 1) : (moq > 0 && moq <= orderMax);
        double fit = orderOk ? 0.65 : 0.15;
        if (price > 0 && maxPrice > 0) {
            double ratio = Math.min(1.0, price / maxPrice);
            fit += (1.0 - Math.abs(ratio - 0.55)) * 0.35;
        }
        fit = Math.max(0.0, Math.min(1.0, fit));

        double bonus = 0.0;
        if (classIndex == 0) bonus = polish * 0.08 + trust * 0.07;
        else if (classIndex == 1) bonus = innovation * 0.12;
        else bonus = Math.min(0.12, imgCount * 0.03 + (hay.contains("led") || hay.contains("display") ? 0.04 : 0.0));

        return Math.max(0.0, Math.min(100.0, (trust * 0.35 + innovation * 0.30 + polish * 0.20 + fit * 0.15 + bonus) * 100.0));
    }

    private static double cleanDouble(double value) {
        return (Double.isNaN(value) || Double.isInfinite(value)) ? -1 : value;
    }

    private static String normalizeUrl(String u) {
        if (u == null) return "";
        String clean = u.trim();
        if (clean.startsWith("//")) clean = "https:" + clean;
        return clean;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("url", normalizeUrl(url));
            o.put("title", safe(title));
            o.put("image", normalizeUrl(image));
            o.put("pack", safe(pack));
            o.put("specs", safe(specs));
            o.put("model", safe(model));
            o.put("brand", safe(brand));
            o.put("price", cleanDouble(price));
            o.put("moq", moq);
            o.put("years", years);
            o.put("rating", cleanDouble(rating));
            o.put("side", cleanDouble(side));
            o.put("weight", cleanDouble(weight));
            o.put("gold", gold);

            JSONArray imgs = new JSONArray();
            for (String img : images) {
                String norm = normalizeUrl(img);
                if (!norm.isEmpty()) imgs.put(norm);
            }
            o.put("images", imgs);

            JSONArray lnks = new JSONArray();
            for (String[] pair : links) {
                if (pair == null || pair.length < 2) continue;
                JSONArray item = new JSONArray();
                item.put(safe(pair[0]));
                item.put(normalizeUrl(pair[1]));
                lnks.put(item);
            }
            o.put("links", lnks);

            JSONArray un = new JSONArray();
            for (String u : unchecked) {
                if (u != null && !u.trim().isEmpty()) un.put(u.trim());
            }
            o.put("unchecked", un);
        } catch (Exception ignored) {
        }
        return o;
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    public static Product fromJson(JSONObject o) {
        Product p = new Product();
        if (o == null) return p;
        p.url = normalizeUrl(o.optString("url", ""));
        p.title = safe(o.optString("title", ""));
        p.image = normalizeUrl(o.optString("image", ""));
        p.pack = safe(o.optString("pack", ""));
        p.specs = safe(o.optString("specs", ""));
        p.model = safe(o.optString("model", ""));
        p.brand = safe(o.optString("brand", ""));
        p.price = cleanDouble(o.optDouble("price", -1));
        p.moq = o.optInt("moq", -1);
        p.years = o.optInt("years", -1);
        p.rating = cleanDouble(o.optDouble("rating", -1));
        p.side = cleanDouble(o.optDouble("side", -1));
        p.weight = cleanDouble(o.optDouble("weight", -1));
        p.gold = o.optBoolean("gold", false);

        JSONArray imgs = o.optJSONArray("images");
        if (imgs != null) {
            for (int i = 0; i < imgs.length(); i++) {
                String val = normalizeUrl(imgs.optString(i, ""));
                if (!val.isEmpty()) p.images.add(val);
            }
        }

        JSONArray lnks = o.optJSONArray("links");
        if (lnks != null) {
            for (int i = 0; i < lnks.length(); i++) {
                JSONArray item = lnks.optJSONArray(i);
                if (item != null && item.length() >= 2) {
                    p.links.add(new String[] {safe(item.optString(0, "")), normalizeUrl(item.optString(1, ""))});
                }
            }
        }

        JSONArray un = o.optJSONArray("unchecked");
        if (un != null) {
            for (int i = 0; i < un.length(); i++) {
                String val = safe(un.optString(i, ""));
                if (!val.isEmpty()) p.unchecked.add(val);
            }
        }
        return p;
    }
}
