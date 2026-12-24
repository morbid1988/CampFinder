package com.campfinder.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/** Turns a picture of the popup or slider into steam that spreads, curls and fades in place. */
class VaporView extends View {
    private static final int PUFF_BUCKETS = 8;

    private final Bitmap shot;
    private final float left, top;
    private final int cell, cols, rows;
    private final int[] color;
    private final float[] delay, seed;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint[] puffs = new Paint[PUFF_BUCKETS];
    private final Rect from = new Rect();
    private final RectF to = new RectF();
    private float time;
    private ValueAnimator animator;

    static void play(ViewGroup root, Bitmap shot, float left, float top) {
        play(root, shot, left, top, null);
    }

    static void play(ViewGroup root, Bitmap shot, float left, float top, Runnable onDone) {
        if (root == null || shot == null || shot.isRecycled() || shot.getWidth() <= 0 || shot.getHeight() <= 0) {
            if (onDone != null) onDone.run();
            return;
        }
        final VaporView v = new VaporView(root.getContext(), shot, left, top);
        v.setElevation(1000f);
        root.addView(v, new ViewGroup.LayoutParams(-1, -1));

        ValueAnimator a = ValueAnimator.ofFloat(0f, 1.55f);
        v.animator = a;
        a.setDuration(1180);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(x -> {
            if (v.shot.isRecycled()) return;
            v.time = (Float) x.getAnimatedValue();
            v.invalidate();
        });
        a.addListener(new AnimatorListenerAdapter() {
            private boolean finished;

            private void finishOnce() {
                if (finished) return;
                finished = true;
                v.animator = null;
                if (v.getParent() != null) root.removeView(v);
                if (onDone != null) onDone.run();
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                finishOnce();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                finishOnce();
            }
        });
        a.start();
    }

    private VaporView(Context context, Bitmap shot, float left, float top) {
        super(context);
        this.shot = shot;
        this.left = left;
        this.top = top;

        float density = context.getResources().getDisplayMetrics().density;
        int baseCell = Math.max(8, Math.round(9f * density));
        int estCols = Math.max(1, (shot.getWidth() + baseCell - 1) / baseCell);
        int estRows = Math.max(1, (shot.getHeight() + baseCell - 1) / baseCell);
        // Cap total cells to keep software/hardware frame times smooth on large popups.
        int maxCells = 4800;
        if (estCols * estRows > maxCells) {
            double factor = Math.sqrt((double) (estCols * estRows) / maxCells);
            baseCell = Math.max(baseCell, (int) Math.ceil(baseCell * factor));
            estCols = Math.max(1, (shot.getWidth() + baseCell - 1) / baseCell);
            estRows = Math.max(1, (shot.getHeight() + baseCell - 1) / baseCell);
        }

        cell = baseCell;
        cols = estCols;
        rows = estRows;
        int total = cols * rows;
        color = new int[total];
        delay = new float[total];
        seed = new float[total];

        Random random = new Random();
        int maxX = shot.getWidth() - 1;
        int maxY = shot.getHeight() - 1;
        for (int y = 0; y < rows; y++) {
            int sy = Math.min(maxY, y * cell + cell / 2);
            float rowRatio = 0.35f * y / Math.max(1, rows);
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x;
                int sx = Math.min(maxX, x * cell + cell / 2);
                color[i] = shot.getPixel(sx, sy);
                float wave = (float) (Math.sin(x * 0.31 + y * 0.07) + Math.sin(x * 0.13 - y * 0.23));
                delay[i] = Math.max(0f, rowRatio + 0.06f * wave + 0.08f * random.nextFloat() + 0.05f);
                seed[i] = random.nextFloat() * 6.2831853f;
            }
        }

        for (int k = 0; k < PUFF_BUCKETS; k++) {
            int tone = 196 + k * 7;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(
                0f, 0f, 1f,
                Color.argb(255, tone, tone, Math.min(255, tone + 8)),
                Color.argb(0, tone, tone, tone),
                Shader.TileMode.CLAMP
            ));
            puffs[k] = p;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shot == null || shot.isRecycled()) return;

        float lift = -(time * 3.2f + time * time * 2.1f) * cell;
        float invDuration = 1f / 0.68f;
        float cell42 = cell * 4.2f;
        float cell26 = cell * 2.6f;
        float cell11 = cell * 11f;
        float cell3 = cell * 3f;

        for (int y = 0; y < rows; y++) {
            int yOffset = y * cols;
            int topPx = y * cell;
            int botPx = Math.min(shot.getHeight(), (y + 1) * cell);
            float basePy = top + topPx + lift;

            for (int x = 0; x < cols; x++) {
                int i = yOffset + x;
                int c = color[i];
                if (Color.alpha(c) < 20) continue;

                float px = left + x * cell;
                float age = (time - delay[i]) * invDuration;

                if (age <= 0f) {
                    from.set(x * cell, topPx, Math.min(shot.getWidth(), (x + 1) * cell), botPx);
                    to.set(px, basePy, px + from.width() + 0.5f, basePy + from.height() + 0.5f);
                    canvas.drawBitmap(shot, from, to, paint);
                } else if (age < 1f && ((x + y) & 1) == 0) {
                    float s = seed[i];
                    float invAge = 1f - age;
                    float driftX = (float) Math.cos(s) * cell42 * age;
                    float curl = (float) (Math.sin(age * 4.5f + s) + Math.sin(basePy * 0.012f + age * 2.5f));
                    float cx = px + driftX + curl * cell26 * age;
                    float cy = basePy - age * age * cell11 - age * cell3;
                    float radius = cell * (1.1f + age * 3.8f);

                    int brightness = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3;
                    int bucket = Math.min(PUFF_BUCKETS - 1, Math.max(0, brightness * (PUFF_BUCKETS - 1) / 255));
                    Paint p = puffs[bucket];
                    int alpha = (int) (125f * invAge * invAge * Math.min(1f, age * 8f + 0.4f));
                    p.setAlpha(Math.max(0, Math.min(255, alpha)));

                    canvas.save();
                    canvas.translate(cx, cy);
                    canvas.scale(radius, radius * 1.3f);
                    canvas.drawCircle(0f, 0f, 1f, p);
                    canvas.restore();
                }
            }
        }
    }
}
