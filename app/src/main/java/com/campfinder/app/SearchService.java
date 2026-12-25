package com.campfinder.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONObject;

import java.util.Locale;

/** Runs product search in a foreground service and stops cleanly once a result or error occurs. */
public class SearchService extends Service implements SearchEngine.Listener {
    interface Screen {
        void refresh();
    }

    static Screen screen;
    static SearchEngine engine;
    private static volatile boolean resultFound;
    private static volatile boolean continuousHistoryEnabled;
    private static int[] lastPicked;

    private final Handler scheduler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;

    static SharedPreferences saved(Context c) {
        return c.getSharedPreferences("search", MODE_PRIVATE);
    }

    static void start(Context c, int[] picked) {
        resultFound = false;
        continuousHistoryEnabled = false;
        if (picked != null) {
            lastPicked = picked.clone();
        }
        saved(c).edit().remove("error").remove("result").apply();

        Intent intent = new Intent(c, SearchService.class).putExtra("picked", lastPicked);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(intent);
        } else {
            c.startService(intent);
        }
    }

    static void stop(Context c) {
        continuousHistoryEnabled = false;
        lastPicked = null;
        stopInternal(c, true, true);
    }

    static void unlockAndStop(Context c) {
        stop(c);
    }

    static void stopAfterFound(Context c) {
        continuousHistoryEnabled = false;
        stopInternal(c, true, false);
    }

    private static void stopInternal(Context c, boolean stopServiceIntent, boolean clearSaved) {
        SearchEngine current = engine;
        engine = null;
        if (current != null) {
            current.cancel();
            try {
                if (current.web != null) {
                    current.web.stopLoading();
                    if (clearSaved) current.web.loadUrl("about:blank");
                }
            } catch (Exception ignored) {
            }
        }
        if (clearSaved) {
            resultFound = false;
            saved(c).edit().clear().apply();
        } else {
            saved(c).edit().remove("error").apply();
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);
        if (stopServiceIntent) {
            try {
                c.stopService(new Intent(c, SearchService.class));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        continuousHistoryEnabled = false;
        scheduler.removeCallbacksAndMessages(null);
        stopInternal(this, false, true);
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager n = getSystemService(NotificationManager.class);
        if (n != null && Build.VERSION.SDK_INT >= 26) {
            n.createNotificationChannel(new NotificationChannel("progress", "در حال جستجو",
                NotificationManager.IMPORTANCE_LOW));
            n.createNotificationChannel(new NotificationChannel("result", "نتیجه جستجو",
                NotificationManager.IMPORTANCE_HIGH));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification ongoing = note("progress", "در حال جستجوی محصول...").setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, ongoing, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(1, ongoing);
        }

        int[] picked = intent == null ? null : intent.getIntArrayExtra("picked");
        if (picked != null) {
            lastPicked = picked.clone();
        } else if (lastPicked == null) {
            continuousHistoryEnabled = false;
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        resultFound = false;
        if (engine != null) engine.cancel();
        engine = new SearchEngine(this, this);
        release();
        acquireWakeLock();

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);

        engine.start(lastPicked);
        return START_NOT_STICKY;
    }

    private void acquireWakeLock() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null) return;
        try {
            if (wake == null) {
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "campfinder:search");
            }
            if (!wake.isHeld()) {
                wake.acquire(15 * 60 * 1000L);
            }
        } catch (Exception ignored) {
        }
    }

    private Notification.Builder note(String channel, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
            new Intent(this, MainActivity.class).putExtra("fromNotification", true),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, channel)
            : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("Camp Finder")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true);
    }

    private void alert(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(2, note("result", text).build());
    }

    private void tell() {
        Screen target = screen;
        if (target != null) {
            scheduler.post(target::refresh);
        }
    }

    @Override
    public void onCaptcha() {
        if (resultFound) return;
        if (screen == null) alert("علی‌بابا تأیید انسانی می‌خواهد. برای ادامه بزن.");
        tell();
    }

    @Override
    public void onCaptchaPassed() {
        if (resultFound) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);
        tell();
    }

    @Override
    public void onFound(Product p, boolean closest) {
        resultFound = true;
        continuousHistoryEnabled = false;
        try {
            JSONObject o = p.toJson().put("closest", closest);
            saved(this).edit().putString("result", o.toString()).remove("error").apply();
        } catch (Exception ignored) {
        }

        String moqText = p.moq > 0 ? p.moq + " عدد" : "";
        String packInfo = (p.pack != null && !p.pack.isEmpty() ? p.pack : (p.side > 0 ? p.side + " cm" : ""))
            + (p.weight > 0 ? " • " + p.weight + " kg" : "");

        HistoryStore.add(this, new HistoryStore.Entry(
            p.url != null ? p.url : String.valueOf(System.currentTimeMillis()),
            p.title != null && !p.title.trim().isEmpty() ? p.title.trim() : "محصول انتخاب‌شده",
            p.price > 0 ? "$" + p.price : "نامشخص",
            p.image != null ? p.image : "",
            p.url != null ? p.url : "",
            System.currentTimeMillis(),
            moqText,
            p.years,
            p.gold,
            packInfo,
            false
        ));

        SearchEngine current = engine;
        engine = null;
        if (current != null) {
            current.cancel();
            try {
                if (current.web != null) current.web.stopLoading();
            } catch (Exception ignored) {
            }
        }

        if (screen == null) alert("محصول پیدا شد: " + p.title);
        tell();
        release();

        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    @Override
    public void onFail(String message) {
        if (resultFound) return;
        continuousHistoryEnabled = false;
        String safeMsg = message != null ? message : "خطای موقت در جستجو";
        saved(this).edit().putString("error", safeMsg).apply();
        boolean isCaptcha = safeMsg.toLowerCase(Locale.ROOT).contains("captcha")
            || safeMsg.contains("کپچا");
        finish(isCaptcha ? null : safeMsg);
    }

    private void finish(String text) {
        if (screen == null && text != null && !text.isEmpty()) alert(text);
        tell();
        release();
        scheduler.removeCallbacksAndMessages(null);
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    private void release() {
        if (wake != null && wake.isHeld()) {
            try {
                wake.release();
            } catch (Exception ignored) {
            }
        }
    }

    public void onTimeout(int startId) {
        if (resultFound) return;
        SearchEngine current = engine;
        if (current != null) current.fail("جستجو بیش از حد طول کشید.");
    }

    @Override
    public void onDestroy() {
        scheduler.removeCallbacksAndMessages(null);
        release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
