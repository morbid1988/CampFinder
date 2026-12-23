package com.campfinder.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.webkit.CookieManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class Net {
    static final String AGENT = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/130.0 Safari/537.36";

    static final String PHONE_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36";

    private Net() {
    }

    private static String normalizeUrl(String url) {
        if (url == null) return "";
        String clean = url.trim();
        if (clean.startsWith("//")) clean = "https:" + clean;
        return clean;
    }

    static byte[] bytes(String url) throws IOException {
        String clean = normalizeUrl(url);
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) {
            throw new IOException("Invalid URL");
        }
        HttpURLConnection c = (HttpURLConnection) new URL(clean).openConnection();
        c.setConnectTimeout(9000);
        c.setReadTimeout(9000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", AGENT);
        c.setRequestProperty("Accept", "*/*");
        try {
            String cookie = CookieManager.getInstance().getCookie(clean);
            if (cookie != null && !cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
        } catch (Exception ignored) {
        }
        if (clean.contains("alicdn.com")) c.setRequestProperty("Referer", "https://www.alibaba.com/");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0 && out.size() < 4_000_000) out.write(buffer, 0, n);
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    static String text(String url) throws IOException {
        return new String(bytes(url), StandardCharsets.UTF_8);
    }

    /** Returns null when the picture cannot be loaded. */
    static Bitmap image(String url) {
        try {
            byte[] data = bytes(url);
            if (data.length == 0) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 800);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Exception e) {
            return null;
        }
    }
}
