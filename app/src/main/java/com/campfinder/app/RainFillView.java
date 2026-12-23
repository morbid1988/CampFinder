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

    RainFillView(Context context, RectF vessel) {
        super(context);
        this.vessel = (vessel != null && vessel.width() > 4 && vessel.height() > 4)
            ? new RectF(vessel)
            : new RectF(24 * context.getResources().getDisplayMetrics().density,
                120 * context.getResources().getDisplayMetrics().density,
                340 * context.getResources().getDisplayMetrics().density,
                620 * context.getResources().getDisplayMetrics().density);
        dp = context.getResources().getDisplayMetrics().density;
        clip.addRoundRect(this.vessel, 30 * dp, 30 * dp, Path.Direction.CW);
        water.setShader(new LinearGradient(0, this.vessel.top, 0, this.vessel.bottom,
            0xE6F4FAFF, 0xE6A9CFEA, Shader.TileMode.CLAMP));
        glowLine.setStyle(Paint.Style.STROKE);
        glowLine.setStrokeWidth(3f * dp);
        glowLine.setColor(0x3878CCFF);
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < DROPS; i++) {
            respawn(i);
            y[i] = -random.nextFloat() * 900 * dp;
        }
        for (float[] r : ripple) r[1] = 1;
    }

    void start(Runnable whenFull) {
        full = whenFull;
        first = last = 0;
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
        float left = Math.max(0f, vessel.left - 36 * dp);
        float right = Math.min(getWidth() > 0 ? getWidth() : vessel.right + 36 * dp, vessel.right + 36 * dp);
        x[i] = left + random.nextFloat() * Math.max(1f, right - left);
        y[i] = -random.nextFloat() * 260 * dp - 40 * dp;
        size[i] = (1.8f + random.nextFloat() * 3.2f) * dp;
        speed[i] = (280 + random.nextFloat() * 280) * dp;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (detached) return;
        long now = System.nanoTime();
        if (first == 0) first = last = now;
        float t = (now - first) / 1e9f;
        float dt = Math.min(0.033f, (now - last) / 1e9f);
        last = now;
        float p = Math.min(1f, t / FILL_SECONDS);
        float level = p * p * (3f - 2f * p);
        float surface = vessel.bottom - level * (vessel.height() + 14 * dp);

        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRoundRect(vessel.left + 2 * dp, vessel.top + 2 * dp,
            vessel.right - 2 * dp, vessel.bottom - 2 * dp, 28 * dp, 28 * dp, glowLine);

        float amp = (9 * (1 - level) + 2) * dp;
        wave.reset();
        wave.moveTo(vessel.left, vessel.bottom);
        for (float px = vessel.left; px <= vessel.right + 6 * dp; px += 6 * dp) {
            wave.lineTo(px, surface + amp * (float) (Math.sin(px / (26 * dp) + t * 7)
                + 0.5 * Math.sin(px / (11 * dp) - t * 11)) * 0.7f);
        }
        wave.lineTo(vessel.right, vessel.bottom);
        wave.close();
        canvas.drawPath(wave, water);

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * dp);
        for (float[] r : ripple) {
            if (r[1] >= 1) continue;
            r[1] += dt * 2.2f;
            line.setColor((Math.max(0, Math.round(220 * (1 - r[1]))) << 24) | 0xFFFFFF);
            float wide = (4 + 26 * r[1]) * dp;
            canvas.drawOval(r[0] - wide, surface - wide * 0.22f, r[0] + wide, surface + wide * 0.22f, line);
        }
        canvas.restore();

        boolean raining = p < 0.9f;
        for (int i = 0; i < DROPS; i++) {
            speed[i] += 1600 * dp * dt;
            y[i] += speed[i] * dt;
            if (y[i] >= Math.min(surface, vessel.bottom - 2 * dp) && y[i] > vessel.top) {
                ripple[nextRipple][0] = x[i];
                ripple[nextRipple][1] = 0;
                nextRipple = (nextRipple + 1) % ripple.length;
                if (raining) respawn(i);
                else y[i] = Float.NaN;
                continue;
            }
            if (Float.isNaN(y[i]) || y[i] < 0) continue;
            float r = size[i];
            float tail = r * 3 + speed[i] * 0.022f;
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

        if (p >= 1f && full != null) {
            Runnable done = full;
            full = null;
            done.run();
        }
        if (!detached && getAlpha() > 0 && t < FILL_SECONDS + 1) postInvalidateOnAnimation();
    }
}
