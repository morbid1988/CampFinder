package com.campfinder.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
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
        String clean = url;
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

    private static double cleanDouble(double value) {
        return (Double.isNaN(value) || Double.isInfinite(value)) ? -1 : value;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("url", safe(url));
            o.put("title", safe(title));
            o.put("image", safe(image));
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
                if (img != null && !img.isEmpty()) imgs.put(img);
            }
            o.put("images", imgs);

            JSONArray lnks = new JSONArray();
            for (String[] pair : links) {
                if (pair == null || pair.length < 2) continue;
                JSONArray item = new JSONArray();
                item.put(safe(pair[0]));
                item.put(safe(pair[1]));
                lnks.put(item);
            }
            o.put("links", lnks);

            JSONArray un = new JSONArray();
            for (String u : unchecked) {
                if (u != null && !u.isEmpty()) un.put(u);
            }
            o.put("unchecked", un);
        } catch (Exception ignored) {
        }
        return o;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    public static Product fromJson(JSONObject o) {
        Product p = new Product();
        if (o == null) return p;
        p.url = o.optString("url", "");
        p.title = o.optString("title", "");
        p.image = o.optString("image", "");
        p.pack = o.optString("pack", "");
        p.specs = o.optString("specs", "");
        p.model = o.optString("model", "");
        p.brand = o.optString("brand", "");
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
                String val = imgs.optString(i, "");
                if (!val.isEmpty()) p.images.add(val);
            }
        }

        JSONArray lnks = o.optJSONArray("links");
        if (lnks != null) {
            for (int i = 0; i < lnks.length(); i++) {
                JSONArray item = lnks.optJSONArray(i);
                if (item != null && item.length() >= 2) {
                    p.links.add(new String[] {item.optString(0, ""), item.optString(1, "")});
                }
            }
        }

        JSONArray un = o.optJSONArray("unchecked");
        if (un != null) {
            for (int i = 0; i < un.length(); i++) {
                String val = un.optString(i, "");
                if (!val.isEmpty()) p.unchecked.add(val);
            }
        }
        return p;
    }
}
