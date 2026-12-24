package com.campfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Rain from above the screen that fills an invisible vessel shaped exactly like the popup. */
class RainFillView extends View {
    private static final float FILL_SECONDS = 2.6f;
    private static final int DROPS = 110;

    private final RectF vessel;
    private final RectF glowBounds;
    private final float dp;
    private final Random random = new Random();
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path(), wave = new Path(), drop = new Path();
    private final float[] x = new float[DROPS], y = new float[DROPS], speed = new float[DROPS], size = new float[DROPS];
    private final float[][] ripple = new float[24][2];
    private int nextRipple;
    private long first, last;
    private Runnable full;
    private boolean detached;
    private boolean completed;

    RainFillView(Context context, RectF vessel) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        this.vessel = (vessel != null && vessel.width() > 4 && vessel.height() > 4)
            ? new RectF(vessel)
            : new RectF(24f * dp, 120f * dp, 340f * dp, 620f * dp);
        this.glowBounds = new RectF(
            this.vessel.left + 2f * dp,
            this.vessel.top + 2f * dp,
            this.vessel.right - 2f * dp,
            this.vessel.bottom - 2f * dp
        );

        clip.addRoundRect(this.vessel, 30f * dp, 30f * dp, Path.Direction.CW);
        water.setShader(new LinearGradient(0f, this.vessel.top, 0f, this.vessel.bottom,
            0xE6F4FAFF, 0xE6A9CFEA, Shader.TileMode.CLAMP));
        glowLine.setStyle(Paint.Style.STROKE);
        glowLine.setStrokeWidth(3f * dp);
        glowLine.setColor(0x3878CCFF);
        line.setStrokeCap(Paint.Cap.ROUND);

        for (int i = 0; i < DROPS; i++) {
            respawn(i);
            y[i] = -random.nextFloat() * 900f * dp;
        }
        for (float[] r : ripple) r[1] = 1f;
    }

    void start(Runnable whenFull) {
        full = whenFull;
        completed = false;
        first = last = 0L;
        detached = false;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        detached = true;
        full = null;
        super.onDetachedFromWindow();
    }

    private void respawn(int i) {
        float viewW = getWidth() > 0 ? getWidth() : vessel.right + 36f * dp;
        float left = Math.max(0f, vessel.left - 36f * dp);
        float right = Math.min(viewW, vessel.right + 36f * dp);
        x[i] = left + random.nextFloat() * Math.max(1f, right - left);
        y[i] = -random.nextFloat() * 260f * dp - 40f * dp;
        size[i] = (1.8f + random.nextFloat() * 3.2f) * dp;
        speed[i] = (280f + random.nextFloat() * 280f) * dp;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (detached) return;
        long now = System.nanoTime();
        if (first == 0L) first = last = now;
        float t = (now - first) / 1e9f;
        float dt = Math.max(0f, Math.min(0.033f, (now - last) / 1e9f));
        last = now;

        float p = Math.min(1f, t / FILL_SECONDS);
        float level = p * p * (3f - 2f * p);
        float surface = vessel.bottom - level * (vessel.height() + 14f * dp);

        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRoundRect(glowBounds, 28f * dp, 28f * dp, glowLine);

        float amp = (9f * (1f - level) + 2f) * dp;
        wave.reset();
        wave.moveTo(vessel.left, vessel.bottom);
        float stepX = 6f * dp;
        for (float px = vessel.left; px <= vessel.right + stepX; px += stepX) {
            float w = (float) (Math.sin(px / (26f * dp) + t * 7f)
                + 0.5f * Math.sin(px / (11f * dp) - t * 11f)) * 0.7f;
            wave.lineTo(px, surface + amp * w);
        }
        wave.lineTo(vessel.right, vessel.bottom);
        wave.close();
        canvas.drawPath(wave, water);

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * dp);
        for (float[] r : ripple) {
            if (r[1] >= 1f) continue;
            r[1] = Math.min(1f, r[1] + dt * 2.2f);
            int alpha = Math.max(0, Math.min(255, Math.round(220f * (1f - r[1]))));
            line.setColor((alpha << 24) | 0xFFFFFF);
            float wide = (4f + 26f * r[1]) * dp;
            canvas.drawOval(r[0] - wide, surface - wide * 0.22f, r[0] + wide, surface + wide * 0.22f, line);
        }
        canvas.restore();

        boolean raining = p < 0.9f;
        float splashLimit = Math.min(surface, vessel.bottom - 2f * dp);
        for (int i = 0; i < DROPS; i++) {
            speed[i] += 1600f * dp * dt;
            y[i] += speed[i] * dt;
            if (Float.isNaN(y[i])) continue;
            if (y[i] >= splashLimit && y[i] > vessel.top) {
                ripple[nextRipple][0] = x[i];
                ripple[nextRipple][1] = 0f;
                nextRipple = (nextRipple + 1) % ripple.length;
                if (raining) respawn(i);
                else y[i] = Float.NaN;
                continue;
            }
            if (y[i] < 0f) continue;

            float r = size[i];
            float tail = r * 3f + speed[i] * 0.022f;
            line.setStrokeWidth(r * 0.5f);
            line.setColor(0x66CFE8FF);
            canvas.drawLine(x[i], y[i] - tail, x[i], y[i] - r, line);

            drop.reset();
            drop.moveTo(x[i], y[i] - r * 2.8f);
            drop.quadTo(x[i] + r * 1.3f, y[i] - r * 0.4f, x[i], y[i] + r);
            drop.quadTo(x[i] - r * 1.3f, y[i] - r * 0.4f, x[i], y[i] - r * 2.8f);
            line.setStyle(Paint.Style.FILL);
            line.setColor(0xCCBFE3FF);
            canvas.drawPath(drop, line);
            line.setColor(0xF2FFFFFF);
            canvas.drawCircle(x[i] - r * 0.25f, y[i], r * 0.25f, line);
            line.setStyle(Paint.Style.STROKE);
        }

        if (p >= 1f && !completed && full != null) {
            completed = true;
            Runnable done = full;
            full = null;
            done.run();
        }
        if (!detached && getAlpha() > 0f && t < FILL_SECONDS + 1f) {
            postInvalidateOnAnimation();
        }
    }
}
