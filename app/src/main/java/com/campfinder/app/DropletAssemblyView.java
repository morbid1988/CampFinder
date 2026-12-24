package com.campfinder.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Rains realistic droplets that coalesce and assemble the product preview sheet. */
class DropletAssemblyView extends View {

    private static final class Drop {
        float x, y, vx, vy, radius, len, alpha, targetX, targetY;
        boolean landed;
        float rippleR, rippleAlpha;
    }

    private final RectF vessel;
    private final Bitmap sheetSnapshot;
    private final Bitmap revealMask;
    private final Canvas maskCanvas;

    private final List<Drop> drops = new ArrayList<>();
    private final Random rnd = new Random();

    private final Paint streakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stampPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheetPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private ValueAnimator animator;
    private Runnable onAssembled;
    private boolean finished;
    private long lastNanos;

    DropletAssemblyView(Context context, RectF vessel, Bitmap sheetSnapshot) {
        super(context);
        this.vessel = new RectF(vessel);
        this.sheetSnapshot = sheetSnapshot;

        int w = Math.max(1, Math.round(vessel.width()));
        int h = Math.max(1, Math.round(vessel.height()));
        this.revealMask = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        this.maskCanvas = new Canvas(revealMask);

        setLayerType(LAYER_TYPE_HARDWARE, null);

        dropPaint.setStyle(Paint.Style.FILL);
        highlightPaint.setStyle(Paint.Style.FILL);
        highlightPaint.setColor(0xB8FFFFFF);

        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(dp(1.2f));

        stampPaint.setStyle(Paint.Style.FILL);
        stampPaint.setColor(0xFFFFFFFF);

        sheetPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
    }

    void start(Runnable onAssembled) {
        this.onAssembled = onAssembled;
        this.finished = false;
        this.lastNanos = System.nanoTime();
        seedDrops(55);

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1550L);
        animator.setInterpolator(new DecelerateInterpolator(0.9f));
        animator.addUpdateListener(anim -> {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastNanos) / 1_000_000_000f));
            lastNanos = now;

            float progress = (Float) anim.getAnimatedValue();
            stepDrops(dt, progress);
            invalidate();

            if (progress >= 1f && !finished) {
                finished = true;
                finishAssembly();
            }
        });
        animator.start();
    }

    private void seedDrops(int count) {
        for (int i = 0; i < count; i++) {
            drops.add(makeDrop(true));
        }
    }

    private Drop makeDrop(boolean randomStartY) {
        Drop d = new Drop();
        float pad = dp(6);
        d.targetX = vessel.left + pad + rnd.nextFloat() * Math.max(1f, vessel.width() - pad * 2f);
        d.targetY = vessel.top + pad + rnd.nextFloat() * Math.max(1f, vessel.height() - pad * 2f);

        d.x = d.targetX + (rnd.nextFloat() - 0.5f) * dp(28);
        float startBand = Math.max(dp(120), vessel.top);
        d.y = randomStartY
            ? -rnd.nextFloat() * startBand
            : -dp(18) - rnd.nextFloat() * dp(90);

        d.vx = (d.targetX - d.x) * 1.4f;
        d.vy = dp(520) + rnd.nextFloat() * dp(460);
        d.radius = dp(3.2f) + rnd.nextFloat() * dp(5.8f);
        d.len = dp(18) + rnd.nextFloat() * dp(32);
        d.alpha = 0.45f + rnd.nextFloat() * 0.45f;
        return d;
    }

    private void stepDrops(float dt, float progress) {
        if (progress > 0.45f) {
            float boost = (progress - 0.45f) / 0.55f;
            stampPaint.setAlpha(Math.min(255, Math.round(90 + boost * 165)));
            float r = dp(16) + boost * dp(48);
            for (int i = 0; i < 6; i++) {
                float cx = rnd.nextFloat() * revealMask.getWidth();
                float cy = rnd.nextFloat() * revealMask.getHeight();
                maskCanvas.drawCircle(cx, cy, r, stampPaint);
            }
        }

        Iterator<Drop> it = drops.iterator();
        while (it.hasNext()) {
            Drop d = it.next();
            if (!d.landed) {
                d.x += d.vx * dt;
                d.y += d.vy * dt;
                d.vy += dp(680) * dt;

                if (d.y >= d.targetY) {
                    d.landed = true;
                    d.x = d.targetX;
                    d.y = d.targetY;
                    d.rippleR = d.radius * 0.9f;
                    d.rippleAlpha = 0.75f;

                    float localX = d.x - vessel.left;
                    float localY = d.y - vessel.top;
                    stampPaint.setAlpha(235);
                    maskCanvas.drawCircle(localX, localY, d.radius * 3.1f, stampPaint);
                }
            } else {
                d.rippleR += dp(46) * dt;
                d.rippleAlpha -= 1.85f * dt;
                if (d.rippleAlpha <= 0f) {
                    it.remove();
                }
            }
        }

        int desired = progress < 0.85f ? 42 : 12;
        while (drops.size() < desired && !finished) {
            drops.add(makeDrop(false));
        }
    }

    private void finishAssembly() {
        stampPaint.setAlpha(255);
        maskCanvas.drawColor(0xFFFFFFFF, PorterDuff.Mode.SRC);
        invalidate();
        animate()
            .alpha(0f)
            .setDuration(220)
            .withEndAction(() -> {
                if (onAssembled != null) onAssembled.run();
            })
            .start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        for (Drop d : drops) {
            if (!d.landed) {
                float tailY = Math.max(0f, d.y - d.len);
                streakPaint.setShader(new LinearGradient(
                    d.x, tailY, d.x, d.y,
                    new int[] {0x00D8F3FF, 0x66B8E6FF, Math.round(d.alpha * 255) << 24 | 0xEBF8FF},
                    null, Shader.TileMode.CLAMP
                ));
                streakPaint.setStrokeWidth(Math.max(1.5f, d.radius * 0.45f));
                canvas.drawLine(d.x, tailY, d.x, d.y, streakPaint);

                dropPaint.setShader(new RadialGradient(
                    d.x - d.radius * 0.3f, d.y - d.radius * 0.3f, d.radius * 1.2f,
                    new int[] {0xE6FFFFFF, 0x88A9DCFF, 0x2256A8E8},
                    null, Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(d.x, d.y, d.radius, dropPaint);
                canvas.drawCircle(d.x - d.radius * 0.32f, d.y - d.radius * 0.32f, d.radius * 0.28f, highlightPaint);
            } else if (d.rippleAlpha > 0.02f) {
                ripplePaint.setColor((Math.round(d.rippleAlpha * 255) << 24) | 0xDDF4FF);
                canvas.drawCircle(d.x, d.y, d.rippleR, ripplePaint);
            }
        }

        if (sheetSnapshot != null && !sheetSnapshot.isRecycled()) {
            int save = canvas.saveLayer(vessel, null);
            canvas.drawBitmap(revealMask, null, vessel, null);
            canvas.drawBitmap(sheetSnapshot, null, vessel, sheetPaint);
            canvas.restoreToCount(save);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
