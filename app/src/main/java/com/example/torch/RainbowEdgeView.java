
package com.example.torch;

import android.animation.ValueAnimator;
import android.content.Context;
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
    private float rotation = 0f;
    private final float density;

    private final int[] colors = {
        Color.RED,
        0xFFFF00,
        0xFF00FF70,
        0xFF00DFFF,
        0xFF405CFF,
        0xFFB000FF,
        Color.RED
    };

    public RainbowEdgeView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    public void startNeon() {
        if (animator != null) animator.cancel();

        animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(5000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());

        animator.addUpdateListener(a -> {
            rotation = (float) a.getAnimatedValue();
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

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float inset = 5f * density;

        rect.set(
            inset,
            inset,
            getWidth() - inset,
            getHeight() - inset
        );

        SweepGradient gradient = new SweepGradient(
            getWidth() / 2f,
            getHeight() / 2f,
            colors,
            null
        );

        paint.setShader(gradient);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f * density);
        paint.setStrokeCap(Paint.Cap.ROUND);

        canvas.save();
        canvas.rotate(rotation,
                getWidth() / 2f,
                getHeight() / 2f);

        paint.setShadowLayer(
                13f * density, 0f, 0f, Color.WHITE);

        paint.setAlpha(170);

        canvas.drawRoundRect(
                rect, 25f * density,
                25f * density, paint);

        paint.clearShadowLayer();
        paint.setStrokeWidth(1.7f * density);
        paint.setAlpha(255);

        canvas.drawRoundRect(
                rect, 25f * density,
                25f * density, paint);

        canvas.restore();
        paint.setShader(null);
    }
}
