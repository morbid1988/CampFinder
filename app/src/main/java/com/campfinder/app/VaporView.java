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
    private final Bitmap shot;
    private final float left, top;
    private final int cell, cols, rows;
    private final int[] color;
    private final float[] delay, seed;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint[] puffs = new Paint[8];
    private final Rect from = new Rect();
    private final RectF to = new RectF();
    private float time;

    static void play(ViewGroup root, Bitmap shot, float left, float top) {
        play(root, shot, left, top, null);
    }

    static void play(ViewGroup root, Bitmap shot, float left, float top, Runnable onDone) {
        if (root == null || shot == null || shot.getWidth() <= 0 || shot.getHeight() <= 0) {
            if (onDone != null) onDone.run();
            return;
        }
        final VaporView v = new VaporView(root.getContext(), shot, left, top);
        v.setElevation(1000);
        root.addView(v, new ViewGroup.LayoutParams(-1, -1));
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1.55f);
        a.setDuration(1250);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(x -> {
            v.time = (Float) x.getAnimatedValue();
            v.invalidate();
        });
        a.addListener(new AnimatorListenerAdapter() {
            private boolean finished;

            private void finishOnce() {
                if (finished) return;
                finished = true;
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
        cell = Math.max(8, Math.round(9 * context.getResources().getDisplayMetrics().density));
        cols = (shot.getWidth() + cell - 1) / cell;
        rows = (shot.getHeight() + cell - 1) / cell;
        color = new int[cols * rows];
        delay = new float[cols * rows];
        seed = new float[cols * rows];
        Random random = new Random();
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x;
                color[i] = shot.getPixel(Math.min(shot.getWidth() - 1, x * cell + cell / 2),
                    Math.min(shot.getHeight() - 1, y * cell + cell / 2));
                float wave = (float) (Math.sin(x * 0.31 + y * 0.07) + Math.sin(x * 0.13 - y * 0.23));
                delay[i] = Math.max(0f, 0.35f * y / Math.max(1, rows) + 0.06f * wave + 0.08f * random.nextFloat() + 0.05f);
                seed[i] = random.nextFloat() * 6.283f;
            }
        }
        for (int k = 0; k < puffs.length; k++) {
            int tone = 192 + k * 8;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(0, 0, 1, Color.argb(255, tone, tone, Math.min(255, tone + 8)),
                Color.argb(0, tone, tone, tone), Shader.TileMode.CLAMP));
            puffs[k] = p;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float lift = -(time * 3.2f + time * time * 2.1f) * cell;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x;
                if (Color.alpha(color[i]) < 20) continue;
                float px = left + x * cell, py = top + y * cell + lift;
                float age = (time - delay[i]) / 0.68f;
                if (age <= 0) {
                    from.set(x * cell, y * cell, Math.min(shot.getWidth(), (x + 1) * cell),
                        Math.min(shot.getHeight(), (y + 1) * cell));
                    to.set(px, py, px + from.width() + 0.5f, py + from.height() + 0.5f);
                    canvas.drawBitmap(shot, from, to, paint);
                } else if (age < 1 && (x + y) % 2 == 0) {
                    float s = seed[i];
                    float driftX = (float) Math.cos(s) * cell * 4.2f * age;
                    float cx = px + driftX + (float) (Math.sin(age * 4.5f + s) + Math.sin(py * 0.012f + age * 2.5f))
                        * cell * 2.6f * age;
                    float cy = py - age * age * cell * 11f - age * cell * 3f;
                    float radius = cell * (1.1f + age * 3.8f);
                    int brightness = (Color.red(color[i]) + Color.green(color[i]) + Color.blue(color[i])) / 3;
                    Paint p = puffs[brightness * (puffs.length - 1) / 255];
                    p.setAlpha((int) (125 * (1 - age) * (1 - age) * Math.min(1, age * 8 + 0.4f)));
                    canvas.save();
                    canvas.translate(cx, cy);
                    canvas.scale(radius, radius * 1.3f);
                    canvas.drawCircle(0, 0, 1, p);
                    canvas.restore();
                }
            }
        }
    }
}
