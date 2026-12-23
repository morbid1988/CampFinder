package com.campfinder.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Product {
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
        if (url == null) return "";
        int slash = url.lastIndexOf('/');
        String tail = slash >= 0 ? url.substring(slash + 1) : url;
        int q = tail.indexOf('?');
        if (q >= 0) tail = tail.substring(0, q);
        if (tail.endsWith(".html")) tail = tail.substring(0, tail.length() - 5);
        int dash = tail.lastIndexOf('_');
        return dash >= 0 ? tail.substring(dash + 1) : tail;
    }

    public int known() {
        int n = 0;
        if (side > 0) n++;
        if (weight > 0) n++;
        if (model != null && !model.isEmpty()) n++;
        if (brand != null && !brand.isEmpty()) n++;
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

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("url", url);
            o.put("title", title);
            o.put("image", image);
            o.put("pack", pack);
            o.put("specs", specs);
            o.put("model", model);
            o.put("brand", brand);
            o.put("price", price);
            o.put("moq", moq);
            o.put("years", years);
            o.put("rating", rating);
            o.put("side", side);
            o.put("weight", weight);
            o.put("gold", gold);

            JSONArray imgs = new JSONArray();
            for (String img : images) imgs.put(img);
            o.put("images", imgs);

            JSONArray lnks = new JSONArray();
            for (String[] pair : links) {
                if (pair == null || pair.length < 2) continue;
                JSONArray item = new JSONArray();
                item.put(pair[0]);
                item.put(pair[1]);
                lnks.put(item);
            }
            o.put("links", lnks);

            JSONArray un = new JSONArray();
            for (String u : unchecked) un.put(u);
            o.put("unchecked", un);
        } catch (Exception ignored) {
        }
        return o;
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
        p.price = o.optDouble("price", -1);
        p.moq = o.optInt("moq", -1);
        p.years = o.optInt("years", -1);
        p.rating = o.optDouble("rating", -1);
        p.side = o.optDouble("side", -1);
        p.weight = o.optDouble("weight", -1);
        p.gold = o.optBoolean("gold", false);

        JSONArray imgs = o.optJSONArray("images");
        if (imgs != null) {
            for (int i = 0; i < imgs.length(); i++) p.images.add(imgs.optString(i));
        }

        JSONArray lnks = o.optJSONArray("links");
        if (lnks != null) {
            for (int i = 0; i < lnks.length(); i++) {
                JSONArray item = lnks.optJSONArray(i);
                if (item != null && item.length() >= 2) {
                    p.links.add(new String[] {item.optString(0), item.optString(1)});
                }
            }
        }

        JSONArray un = o.optJSONArray("unchecked");
        if (un != null) {
            for (int i = 0; i < un.length(); i++) p.unchecked.add(un.optString(i));
        }
        return p;
    }
}
