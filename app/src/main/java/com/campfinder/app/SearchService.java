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
import android.os.IBinder;
import android.os.PowerManager;

import org.json.JSONObject;

/** Keeps the search alive while the app is minimised. Closing the app stops it. */
public class SearchService extends Service implements SearchEngine.Listener {
    interface Screen {
        void refresh();
    }

    static Screen screen;
    static SearchEngine engine;

    private PowerManager.WakeLock wake;

    static SharedPreferences saved(Context c) {
        return c.getSharedPreferences("search", MODE_PRIVATE);
    }

    static void start(Context c, int[] picked) {
        saved(c).edit().clear().apply();
        Intent intent = new Intent(c, SearchService.class).putExtra("picked", picked);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(intent);
        } else {
            c.startService(intent);
        }
    }

    /** Cancels the search and forgets its notifications and result. */
    static void stop(Context c) {
        stopInternal(c, true);
    }

    private static void stopInternal(Context c, boolean stopServiceIntent) {
        SearchEngine current = engine;
        engine = null;
        if (current != null) {
            current.cancel();
            try {
                current.web.stopLoading();
                current.web.loadUrl("about:blank");
            } catch (Exception ignored) {
            }
        }
        saved(c).edit().clear().apply();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);
        if (stopServiceIntent) {
            c.stopService(new Intent(c, SearchService.class));
        }
    }

    /** The app was swiped away from the recent apps. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopInternal(this, false);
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
        if (picked == null) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (engine != null) engine.cancel();
        engine = new SearchEngine(this, this);
        release();
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null) {
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "campfinder:search");
            wake.acquire(15 * 60 * 1000L);
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);
        engine.start(picked);
        return START_NOT_STICKY;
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
        if (target != null) target.refresh();
    }

    @Override
    public void onCaptcha() {
        if (screen == null) alert("علی‌بابا تأیید انسانی می‌خواهد. برای ادامه بزن.");
        tell();
    }

    @Override
    public void onCaptchaPassed() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(2);
        tell();
    }

    @Override
    public void onFound(Product p, boolean closest) {
        try {
            JSONObject o = p.toJson().put("closest", closest);
            saved(this).edit().putString("result", o.toString()).apply();
        } catch (Exception ignored) {
        }
        finish("محصول پیدا شد: " + p.title);
    }

    @Override
    public void onFail(String message) {
        saved(this).edit().putString("error", message).apply();
        finish(message);
    }

    private void finish(String text) {
        if (screen == null) alert(text);
        tell();
        release();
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

    /** Android limits how long this kind of service may run. */
    public void onTimeout(int startId) {
        if (engine != null) engine.fail("جستجو بیش از حد طول کشید.");
    }

    @Override
    public void onDestroy() {
        release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
