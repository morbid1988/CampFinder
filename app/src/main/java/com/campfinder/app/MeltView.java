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
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Breaks views into water drops that run off the screen, or rains them back into place. */
class MeltView extends View {
    private static final float FLIGHT = 0.75f, SPREAD = 0.8f;
    private static final int MAX_CELLS = 3600;

    private static class Cell {
        final Bitmap shot;
        final Rect from;
        final RectF home;
        final float delay, drift;
        final int color;

        Cell(Bitmap shot, Rect from, RectF home, float delay, float drift, int color) {
            this.shot = shot;
            this.from = from;
            this.home = home;
            this.delay = delay;
            this.drift = drift;
            this.color = color;
        }
    }

    private final List<Bitmap> shots = new ArrayList<>();
    private final List<Cell> cells = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF oval = new RectF();
    private final boolean back;
    private final float dp;
    private long first;
    private boolean detached;
    private boolean finished;
    private Runnable end;

    MeltView(Context context, View root, View[] views, boolean back) {
        super(context);
        this.back = back;
        dp = context.getResources().getDisplayMetrics().density;
        if (root == null || views == null) return;

        Random random = new Random();
        int baseStep = Math.max(8, Math.round(9f * dp));
        int[] base = new int[2];
        int[] at = new int[2];
        root.getLocationInWindow(base);

        List<Bitmap> tempShots = new ArrayList<>();
        List<int[]> tempPos = new ArrayList<>();
        int totalEstimatedCells = 0;

        for (View view : views) {
            if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) continue;
            Bitmap shot = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(shot));
            view.getLocationInWindow(at);
            tempShots.add(shot);
            tempPos.add(new int[] {at[0] - base[0], at[1] - base[1]});
            totalEstimatedCells += ((shot.getWidth() + baseStep - 1) / baseStep)
                * ((shot.getHeight() + baseStep - 1) / baseStep);
        }

        int step = baseStep;
        if (totalEstimatedCells > MAX_CELLS) {
            double scale = Math.sqrt((double) totalEstimatedCells / MAX_CELLS);
            step = Math.max(baseStep, (int) Math.ceil(baseStep * scale));
        }

        Set<Bitmap> usedShots = new HashSet<>();
        for (int idx = 0; idx < tempShots.size(); idx++) {
            Bitmap shot = tempShots.get(idx);
            int offsetX = tempPos.get(idx)[0];
            int offsetY = tempPos.get(idx)[1];
            int w = shot.getWidth();
            int h = shot.getHeight();

            for (int y = 0; y < h; y += step) {
                int y2 = Math.min(y + step, h);
                float row = 1f - (float) y / Math.max(1, h);
                for (int x = 0; x < w; x += step) {
                    int x2 = Math.min(x + step, w);
                    Rect from = new Rect(x, y, x2, y2);
                    int c = shot.getPixel(from.centerX(), from.centerY());
                    if (Color.alpha(c) < 20) continue;

                    RectF home = new RectF(x + offsetX, y + offsetY, x2 + offsetX, y2 + offsetY);
                    float delay = row * SPREAD * 0.7f + SPREAD * 0.3f
                        * (float) (0.5 + 0.3 * Math.sin(x / (23f * dp)) + 0.2 * random.nextDouble());
                    float drift = (random.nextFloat() - 0.5f) * 24f * dp;
                    cells.add(new Cell(shot, from, home, delay, drift, c));
                    usedShots.add(shot);
                }
            }
        }

        for (Bitmap s : tempShots) {
            if (usedShots.contains(s)) {
                shots.add(s);
            } else if (!s.isRecycled()) {
                s.recycle();
            }
        }
    }

    void start(Runnable whenDone) {
        end = whenDone;
        first = 0L;
        detached = false;
        finished = false;
        postInvalidateOnAnimation();
    }

    private void releaseBitmaps() {
        cells.clear();
        for (Bitmap s : shots) {
            if (s != null && !s.isRecycled()) {
                s.recycle();
            }
        }
        shots.clear();
    }

    @Override
    protected void onDetachedFromWindow() {
        detached = true;
        end = null;
        releaseBitmaps();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (detached || cells.isEmpty()) return;
        if (first == 0L) first = System.nanoTime();
        float t = (System.nanoTime() - first) / 1e9f;
        int viewH = Math.max(1, getHeight());
        float invFlight = 1f / FLIGHT;

        for (int i = 0; i < cells.size(); i++) {
            Cell c = cells.get(i);
            if (c.shot == null || c.shot.isRecycled()) continue;

            float raw = Math.max(0f, Math.min(1f, (t - c.delay) * invFlight));
            if (!back && raw == 0f) {
                canvas.drawBitmap(c.shot, c.from, c.home, bitmapPaint);
                continue;
            }
            if (!back && raw >= 1f) continue;
            if (back && raw >= 1f) {
                canvas.drawBitmap(c.shot, c.from, c.home, bitmapPaint);
                continue;
            }

            float away = back ? (1f - raw) : raw;
            float fall = away * away;
            float x = c.home.centerX() + c.drift * away;
            float y;
            if (back) {
                float startY = -c.home.height() - 24f * dp;
                y = startY + (c.home.centerY() - startY) * (1f - fall);
            } else {
                float travel = (viewH - c.home.top) + 24f * dp;
                y = c.home.centerY() + travel * fall;
            }

            float r = c.home.width() * 0.42f;
            float tall = r * (1f + 2.2f * away);
            float halfW = r * (1f - 0.45f * away);
            oval.set(x - halfW, y - tall, x + halfW, y + r);

            float wet = Math.min(1f, away * 2.5f);
            int srcA = Color.alpha(c.color);
            int srcR = Color.red(c.color);
            int srcG = Color.green(c.color);
            int srcB = Color.blue(c.color);
            paint.setColor(Color.argb(
                Math.round(srcA * (1f - wet) + 190f * wet),
                Math.round(srcR * (1f - wet) + 190f * wet),
                Math.round(srcG * (1f - wet) + 225f * wet),
                Math.round(srcB * (1f - wet) + 255f * wet)
            ));
            canvas.drawOval(oval, paint);
        }

        if (t < FLIGHT + SPREAD + 0.05f) {
            postInvalidateOnAnimation();
        } else if (!finished) {
            finished = true;
            Runnable done = end;
            end = null;
            if (done != null) post(done);
        }
    }
}
