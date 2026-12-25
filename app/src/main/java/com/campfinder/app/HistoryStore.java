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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
        public final String moqText;
        public final int supplierYears;
        public final boolean goldSupplier;
        public final String packageInfo;
        public final boolean starred;
        public final double hybridScore;

        public Entry(String id, String title, String priceText, String imageUrl, String productUrl, long foundAtMillis) {
            this(id, title, priceText, imageUrl, productUrl, foundAtMillis, "", -1, false, "", false, -1.0);
        }

        public Entry(String id, String title, String priceText, String imageUrl, String productUrl, long foundAtMillis,
                     String moqText, int supplierYears, boolean goldSupplier, String packageInfo, boolean starred) {
            this(id, title, priceText, imageUrl, productUrl, foundAtMillis,
                moqText, supplierYears, goldSupplier, packageInfo, starred, -1.0);
        }

        public Entry(String id, String title, String priceText, String imageUrl, String productUrl, long foundAtMillis,
                     String moqText, int supplierYears, boolean goldSupplier, String packageInfo, boolean starred,
                     double hybridScore) {
            this.id = id != null ? id : "";
            this.title = (title != null && !title.trim().isEmpty()) ? title.trim() : "محصول";
            this.priceText = (priceText != null && !priceText.trim().isEmpty()) ? priceText.trim() : "نامشخص";
            this.imageUrl = imageUrl != null ? imageUrl.trim() : "";
            this.productUrl = productUrl != null ? productUrl.trim() : "";
            this.foundAtMillis = foundAtMillis;
            this.moqText = moqText != null ? moqText.trim() : "";
            this.supplierYears = supplierYears;
            this.goldSupplier = goldSupplier;
            this.packageInfo = packageInfo != null ? packageInfo.trim() : "";
            this.starred = starred;
            this.hybridScore = (Double.isNaN(hybridScore) || Double.isInfinite(hybridScore)) ? -1.0 : hybridScore;
        }

        public Entry withStarred(boolean nextStarred) {
            return new Entry(id, title, priceText, imageUrl, productUrl, foundAtMillis,
                moqText, supplierYears, goldSupplier, packageInfo, nextStarred, hybridScore);
        }

        public Entry withHybridScore(double score) {
            return new Entry(id, title, priceText, imageUrl, productUrl, foundAtMillis,
                moqText, supplierYears, goldSupplier, packageInfo, starred, score);
        }

        public double numericPrice() {
            if (priceText == null) return Double.MAX_VALUE;
            Matcher m = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)").matcher(priceText);
            if (!m.find()) return Double.MAX_VALUE;
            try {
                return Double.parseDouble(m.group(1));
            } catch (Exception ignored) {
                return Double.MAX_VALUE;
            }
        }

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("title", title);
            o.put("priceText", priceText);
            o.put("imageUrl", imageUrl);
            o.put("productUrl", productUrl);
            o.put("foundAtMillis", foundAtMillis);
            o.put("moqText", moqText);
            o.put("supplierYears", supplierYears);
            o.put("goldSupplier", goldSupplier);
            o.put("packageInfo", packageInfo);
            o.put("starred", starred);
            o.put("hybridScore", hybridScore);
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
                o.optLong("foundAtMillis", 0L),
                o.optString("moqText", ""),
                o.optInt("supplierYears", -1),
                o.optBoolean("goldSupplier", false),
                o.optString("packageInfo", ""),
                o.optBoolean("starred", false),
                o.optDouble("hybridScore", -1.0)
            );
        }

        public String formattedDate() {
            if (foundAtMillis <= 0L) return "نامشخص";
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.US);
            return fmt.format(new Date(foundAtMillis));
        }

        public String relativeTimeText() {
            if (foundAtMillis <= 0L) return "نامشخص";
            long diff = Math.max(0L, System.currentTimeMillis() - foundAtMillis);
            long mins = diff / (60L * 1000L);
            if (mins < 1) return "همین الان";
            if (mins < 60) return mins + " دقیقه پیش";
            long hours = mins / 60L;
            if (hours < 24) return hours + " ساعت پیش";
            long days = hours / 24L;
            return days + " روز پیش";
        }

        public String remainingDaysText() {
            if (starred) return "ستاره‌دار (دائمی)";
            if (foundAtMillis <= 0L) return "";
            long elapsed = Math.max(0L, System.currentTimeMillis() - foundAtMillis);
            long remMs = Math.max(0L, ONE_WEEK_MS - elapsed);
            long days = Math.max(1L, (long) Math.ceil(remMs / (24.0 * 60.0 * 60.0 * 1000.0)));
            return days + " روز تا حذف";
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
                boolean expired = !e.starred && (e.foundAtMillis <= 0L || (now - e.foundAtMillis) >= ONE_WEEK_MS);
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

    public static synchronized List<Entry> loadSorted(Context ctx, boolean cheapestFirst) {
        List<Entry> list = loadAndPrune(ctx);
        Collections.sort(list, (a, b) -> {
            if (a.starred != b.starred) return a.starred ? -1 : 1;
            if (cheapestFirst) {
                int cmp = Double.compare(a.numericPrice(), b.numericPrice());
                if (cmp != 0) return cmp;
            }
            return Long.compare(b.foundAtMillis, a.foundAtMillis);
        });
        return list;
    }

    public static synchronized List<Entry> loadTopScored(Context ctx, int limit) {
        List<Entry> list = new ArrayList<>(loadAndPrune(ctx));
        Collections.sort(list, (a, b) -> {
            int cmp = Double.compare(b.hybridScore, a.hybridScore);
            if (cmp != 0) return cmp;
            return Long.compare(b.foundAtMillis, a.foundAtMillis);
        });
        if (limit > 0 && list.size() > limit) {
            return new ArrayList<>(list.subList(0, limit));
        }
        return list;
    }

    public static synchronized void add(Context ctx, Entry entry) {
        if (entry == null) return;
        List<Entry> current = loadAndPrune(ctx);
        boolean keepStarred = false;
        String entryNormUrl = normalizeUrl(entry.productUrl);

        List<Entry> updated = new ArrayList<>();
        Iterator<Entry> it = current.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            boolean sameId = !entry.id.isEmpty() && entry.id.equals(e.id);
            boolean sameUrl = !entryNormUrl.isEmpty() && entryNormUrl.equals(normalizeUrl(e.productUrl));
            if (sameId || sameUrl) {
                if (e.starred) keepStarred = true;
            } else {
                updated.add(e);
            }
        }

        Entry merged = (keepStarred && !entry.starred) ? entry.withStarred(true) : entry;
        updated.add(merged);

        Collections.sort(updated, (a, b) -> Long.compare(b.foundAtMillis, a.foundAtMillis));
        saveAll(ctx, updated);
    }

    public static synchronized boolean toggleStar(Context ctx, String id) {
        if (id == null || id.isEmpty()) return false;
        List<Entry> list = loadAndPrune(ctx);
        boolean nowStarred = false;
        List<Entry> updated = new ArrayList<>(list.size());
        for (Entry e : list) {
            if (id.equals(e.id)) {
                Entry next = e.withStarred(!e.starred);
                nowStarred = next.starred;
                updated.add(next);
            } else {
                updated.add(e);
            }
        }
        saveAll(ctx, updated);
        return nowStarred;
    }

    public static synchronized void remove(Context ctx, String id) {
        if (id == null || id.isEmpty()) return;
        List<Entry> list = loadAndPrune(ctx);
        List<Entry> updated = new ArrayList<>();
        for (Entry e : list) {
            if (!id.equals(e.id)) updated.add(e);
        }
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
