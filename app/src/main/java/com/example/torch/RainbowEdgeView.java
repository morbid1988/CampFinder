
package com.example.torch;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.LinearInterpolator;

public class RainbowEdgeView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private ValueAnimator animator;
    private float hueShift = 0f;
    private final float density;

    private final float[] rainbowHues = {
        0f, 45f, 90f, 145f, 195f, 245f, 290f, 330f, 360f
    };

    public RainbowEdgeView(Context context) {
        super(context);

        density = getResources().getDisplayMetrics().density;

        // Software rendering for realistic neon glow
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setWillNotDraw(false);
    }

    public void startNeon() {
        stopNeon();

        animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(18000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());

        animator.addUpdateListener(a -> {
            hueShift = (float) a.getAnimatedValue();
            invalidate();
        });

        animator.start();
    }

    public void stopNeon() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private int[] createRainbowColors() {
        int[] colors = new int[rainbowHues.length];

        for (int i = 0; i < rainbowHues.length; i++) {
            float hue = (rainbowHues[i] + hueShift) % 360f;

            colors[i] = Color.HSVToColor(
                255,
                new float[]{hue, 0.72f, 1f}
            );
        }

        return colors;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float inset = 7f * density;

        rect.set(
            inset,
            inset,
            getWidth() - inset,
            getHeight() - inset
        );

        SweepGradient gradient = new SweepGradient(
            getWidth() / 2f,
            getHeight() / 2f,
            createRainbowColors(),
            null
        );

        paint.setShader(gradient);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);

        float radius = 30f * density;

        // Layer 1: wide, soft ambient glow
        paint.setStrokeWidth(5.5f * density);
        paint.setAlpha(85);
        paint.setMaskFilter(
            new BlurMaskFilter(
                19f * density,
                BlurMaskFilter.Blur.NORMAL
            )
        );

        canvas.drawRoundRect(rect, radius, radius, paint);

        // Layer 2: concentrated neon glow
        paint.setStrokeWidth(4.5f * density);
        paint.setAlpha(155);
        paint.setMaskFilter(
            new BlurMaskFilter(
                8f * density,
                BlurMaskFilter.Blur.NORMAL
            )
        );

        canvas.drawRoundRect(rect, radius, radius, paint);

        // Layer 3: bright neon tube
        paint.setMaskFilter(null);
        paint.setStrokeWidth(3.5f * density);
        paint.setAlpha(255);

        canvas.drawRoundRect(rect, radius, radius, paint);

        // Layer 4: subtle luminous inner highlight
        paint.setStrokeWidth(1.1f * density);
        paint.setAlpha(180);

        canvas.drawRoundRect(rect, radius, radius, paint);

        paint.setShader(null);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopNeon();
        super.onDetachedFromWindow();
    }
}
