package com.campfinder.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Breaks views into water drops that run off the screen, or rains them back into place. */
class MeltView extends View {
    private static final float FLIGHT = 0.75f, SPREAD = 0.8f;

    private static class Cell {
        Bitmap shot;
        Rect from;
        RectF home;
        float delay, drift;
        int color;
    }

    private final List<Cell> cells = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final boolean back;
    private final float dp;
    private long first;
    private boolean detached;
    private Runnable end;

    MeltView(Context context, View root, View[] views, boolean back) {
        super(context);
        this.back = back;
        dp = context.getResources().getDisplayMetrics().density;
        if (root == null || views == null) return;
        Random random = new Random();
        int step = Math.max(8, Math.round(9 * dp));
        int[] base = new int[2], at = new int[2];
        root.getLocationInWindow(base);
        for (View view : views) {
            if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) continue;
            Bitmap shot = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(shot));
            view.getLocationInWindow(at);
            for (int y = 0; y < shot.getHeight(); y += step) {
                for (int x = 0; x < shot.getWidth(); x += step) {
                    Cell c = new Cell();
                    c.shot = shot;
                    c.from = new Rect(x, y, Math.min(x + step, shot.getWidth()), Math.min(y + step, shot.getHeight()));
                    c.color = shot.getPixel(c.from.centerX(), c.from.centerY());
                    if (Color.alpha(c.color) < 20) continue;
                    c.home = new RectF(c.from);
                    c.home.offset(at[0] - base[0], at[1] - base[1]);
                    float row = 1f - (float) y / shot.getHeight();
                    c.delay = row * SPREAD * 0.7f + SPREAD * 0.3f
                        * (float) (0.5 + 0.3 * Math.sin(x / (23 * dp)) + 0.2 * random.nextDouble());
                    c.drift = (random.nextFloat() - 0.5f) * 24 * dp;
                    cells.add(c);
                }
            }
        }
    }

    void start(Runnable whenDone) {
        end = whenDone;
        first = 0;
        detached = false;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        detached = true;
        end = null;
        cells.clear();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (detached) return;
        if (first == 0) first = System.nanoTime();
        float t = (System.nanoTime() - first) / 1e9f;
        for (Cell c : cells) {
            float raw = Math.max(0f, Math.min(1f, (t - c.delay) / FLIGHT));
            if (!back && raw == 0f) {
                paint.setColorFilter(null);
                paint.setAlpha(255);
                canvas.drawBitmap(c.shot, c.from, c.home, paint);
                continue;
            }
            if (!back && raw >= 1f) continue;

            if (back && raw >= 1f) {
                paint.setColorFilter(null);
                paint.setAlpha(255);
                canvas.drawBitmap(c.shot, c.from, c.home, paint);
                continue;
            }

            float away = back ? (1f - raw) : raw;
            float fall = away * away;
            float targetY = back ? (-c.home.bottom - 20f * dp) : (getHeight() - c.home.top + 20f * dp);
            float x = c.home.centerX() + c.drift * away;
            float y = c.home.centerY() + targetY * fall;
            float r = c.home.width() * 0.42f;
            float tall = r * (1f + 2.2f * away);
            oval.set(x - r * (1f - 0.45f * away), y - tall, x + r * (1f - 0.45f * away), y + r);
            float wet = Math.min(1f, away * 2.5f);
            paint.setColorFilter(null);
            paint.setColor(Color.argb(
                Math.round(Color.alpha(c.color) * (1f - wet) + 190f * wet),
                Math.round(Color.red(c.color) * (1f - wet) + 190f * wet),
                Math.round(Color.green(c.color) * (1f - wet) + 225f * wet),
                Math.round(Color.blue(c.color) * (1f - wet) + 255f * wet)
            ));
            canvas.drawOval(oval, paint);
        }
        if (t < FLIGHT + SPREAD + 0.05f) {
            postInvalidateOnAnimation();
        } else if (end != null) {
            Runnable done = end;
            end = null;
            post(done);
        }
    }
}
