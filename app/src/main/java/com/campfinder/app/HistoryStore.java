package com.campfinder.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public class HistoryStore {

    private static final String PREFS = "camp_history_store";
    private static final String KEY_ITEMS = "items";
    public static final long ONE_WEEK_MS = 7L * 24L * 60L * 60L * 1000L;

    public static class Entry {
        public final String id;
        public final String title;
        public final String priceText;
        public final String imageUrl;
        public final String productUrl;
        public final long foundAtMillis;

        public Entry(String id, String title, String priceText, String imageUrl, String productUrl, long foundAtMillis) {
            this.id = id != null ? id : "";
            this.title = (title != null && !title.trim().isEmpty()) ? title.trim() : "محصول";
            this.priceText = (priceText != null && !priceText.trim().isEmpty()) ? priceText.trim() : "نامشخص";
            this.imageUrl = imageUrl != null ? imageUrl.trim() : "";
            this.productUrl = productUrl != null ? productUrl.trim() : "";
            this.foundAtMillis = foundAtMillis;
        }

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("title", title);
            o.put("priceText", priceText);
            o.put("imageUrl", imageUrl);
            o.put("productUrl", productUrl);
            o.put("foundAtMillis", foundAtMillis);
            return o;
        }

        public static Entry fromJson(JSONObject o) {
            if (o == null) {
                return new Entry("", "محصول", "نامشخص", "", "", 0L);
            }
            return new Entry(
                o.optString("id", ""),
                o.optString("title", "محصول"),
                o.optString("priceText", "نامشخص"),
                o.optString("imageUrl", ""),
                o.optString("productUrl", ""),
                o.optLong("foundAtMillis", 0L)
            );
        }

        public String formattedDate() {
            if (foundAtMillis <= 0L) return "نامشخص";
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.US);
            return fmt.format(new Date(foundAtMillis));
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String normalizeUrl(String url) {
        if (url == null) return "";
        return url.trim().split("\\?")[0];
    }

    public static synchronized List<Entry> loadAndPrune(Context ctx) {
        long now = System.currentTimeMillis();
        String raw = prefs(ctx).getString(KEY_ITEMS, "[]");
        List<Entry> valid = new ArrayList<>();
        boolean changed = false;

        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) {
                    changed = true;
                    continue;
                }
                Entry e = Entry.fromJson(obj);
                boolean expired = e.foundAtMillis <= 0L || (now - e.foundAtMillis) >= ONE_WEEK_MS;
                if (!expired) {
                    valid.add(e);
                } else {
                    changed = true;
                }
            }
        } catch (Exception ignored) {
            changed = true;
        }

        Collections.sort(valid, (a, b) -> Long.compare(b.foundAtMillis, a.foundAtMillis));
        if (changed) {
            saveAll(ctx, valid);
        }
        return valid;
    }

    public static synchronized void add(Context ctx, Entry entry) {
        if (entry == null) return;
        List<Entry> current = loadAndPrune(ctx);
        List<Entry> updated = new ArrayList<>();
        updated.add(entry);

        String entryNormUrl = normalizeUrl(entry.productUrl);
        Iterator<Entry> it = current.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            boolean sameId = !entry.id.isEmpty() && entry.id.equals(e.id);
            boolean sameUrl = !entryNormUrl.isEmpty() && entryNormUrl.equals(normalizeUrl(e.productUrl));
            if (!sameId && !sameUrl) {
                updated.add(e);
            }
        }

        Collections.sort(updated, (a, b) -> Long.compare(b.foundAtMillis, a.foundAtMillis));
        saveAll(ctx, updated);
    }

    public static synchronized void clear(Context ctx) {
        prefs(ctx).edit().remove(KEY_ITEMS).apply();
    }

    private static void saveAll(Context ctx, List<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) {
            try {
                arr.put(e.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs(ctx).edit().putString(KEY_ITEMS, arr.toString()).apply();
    }
}
