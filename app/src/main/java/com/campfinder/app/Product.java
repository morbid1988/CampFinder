package com.campfinder.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

class Product {
    String url = "", title = "", image = "", model = "", brand = "", specs = "";
    double price = -1, side = -1, weight = -1, rating = -1;
    int moq = -1, years = -1;
    boolean gold;

    /** The pictures of the product page's swipe gallery. */
    final List<String> images = new ArrayList<>();

    // Result of the Iran check. Each link is {site name, url}.
    final List<String[]> links = new ArrayList<>();
    final List<String> unchecked = new ArrayList<>();

    double score() {
        return (years > 0 ? Math.min(years, 10) : 0) + (rating > 0 ? rating * 2 : 0) - price / 10;
    }

    /** 2 = size and weight known, 1 = one of them, 0 = neither. */
    int known() {
        return (side > 0 ? 1 : 0) + (weight > 0 ? 1 : 0);
    }

    String id() {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]{6,})\\.html").matcher(url);
        return m.find() ? m.group(1) : "";
    }

    JSONObject toJson() throws JSONException {
        JSONArray found = new JSONArray();
        for (String[] l : links) found.put(new JSONArray().put(l[0]).put(l[1]));
        return new JSONObject()
            .put("url", url).put("title", title).put("image", image).put("model", model)
            .put("brand", brand).put("specs", specs).put("price", price).put("side", side)
            .put("weight", weight).put("moq", moq).put("years", years).put("gold", gold)
            .put("images", new JSONArray(images)).put("links", found).put("unchecked", new JSONArray(unchecked));
    }

    static Product fromJson(JSONObject o) throws JSONException {
        Product p = new Product();
        p.url = o.getString("url");
        p.title = o.getString("title");
        p.image = o.getString("image");
        p.model = o.getString("model");
        p.brand = o.getString("brand");
        p.specs = o.getString("specs");
        p.price = o.getDouble("price");
        p.side = o.getDouble("side");
        p.weight = o.getDouble("weight");
        p.moq = o.getInt("moq");
        p.years = o.getInt("years");
        p.gold = o.getBoolean("gold");
        JSONArray pictures = o.optJSONArray("images");
        for (int i = 0; pictures != null && i < pictures.length(); i++) p.images.add(pictures.getString(i));
        JSONArray found = o.getJSONArray("links");
        for (int i = 0; i < found.length(); i++) {
            JSONArray l = found.getJSONArray(i);
            p.links.add(new String[] {l.getString(0), l.getString(1)});
        }
        JSONArray missed = o.getJSONArray("unchecked");
        for (int i = 0; i < missed.length(); i++) p.unchecked.add(missed.getString(i));
        return p;
    }
}
