
package com.example.torch;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.LinearInterpolator;

public class RainbowEdgeView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path borderPath = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();
    private final Path lightPath = new Path();

    private ValueAnimator animator;

    private float progress = 0f;
    private float hueShift = 0f;
    private float density;
    private float perimeter;

    public RainbowEdgeView(Context context) {
        super(context);

        density = getResources().getDisplayMetrics().density;

        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);

        float inset = 2.5f * density;

        rect.set(
            inset,
            inset,
            w - inset,
            h - inset
        );

        borderPath.reset();

        borderPath.addRoundRect(
            rect,
            25f * density,
            25f * density,
            Path.Direction.CW
        );

        pathMeasure.setPath(borderPath, true);
        perimeter = pathMeasure.getLength();
    }

    public void startNeon() {
        stopNeon();

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(14000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());

        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            hueShift = progress * 360f;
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

    private void drawGlow(Canvas canvas, Path path,
                          int color, float width,
                          float blur, int alpha) {

        paint.setShader(null);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setAlpha(alpha);

        if (blur > 0) {
            paint.setMaskFilter(
                new BlurMaskFilter(
                    blur * density,
                    BlurMaskFilter.Blur.NORMAL
                )
            );
        } else {
            paint.setMaskFilter(null);
        }

        canvas.drawPath(path, paint);
        paint.setMaskFilter(null);
    }

    private void drawMovingLight(Canvas canvas) {

        if (perimeter <= 0) return;

        float chunk = perimeter * 0.018f;
        float head = progress * perimeter;

        // Multiple soft light sections follow each other
        for (int i = 11; i >= 0; i--) {

            float end = head - (i * chunk);
            float start = end - chunk;

            while (start < 0) {
                start += perimeter;
                end += perimeter;
            }

            lightPath.reset();

            if (end <= perimeter) {
                pathMeasure.getSegment(
                    start,
                    end,
                    lightPath,
                    true
                );
            } else {
                pathMeasure.getSegment(
                    start,
                    perimeter,
                    lightPath,
                    true
                );

                Path second = new Path();

                pathMeasure.getSegment(
                    0,
                    end - perimeter,
                    second,
                    true
                );

                lightPath.addPath(second);
            }

            float fade = 1f - (i / 12f);

            float hue = (hueShift + i * 5f) % 360f;

            int color = Color.HSVToColor(
                255,
                new float[]{hue, 0.58f, 1f}
            );

            // Soft outer glow
            drawGlow(
                canvas,
                lightPath,
                color,
                8f,
                13f,
                (int) (75 * fade)
            );

            // Inner concentrated glow
            drawGlow(
                canvas,
                lightPath,
                color,
                5f,
                5f,
                (int) (150 * fade)
            );

            // Bright neon core
            drawGlow(
                canvas,
                lightPath,
                Color.WHITE,
                2.2f,
                1.5f,
                (int) (210 * fade)
            );
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (perimeter <= 0) return;

        // Soft stationary rainbow tube
        int[] colors = {
            0xFFFFB8C6,
            0xFFFFD6A5,
            0xFFE7E6A8,
            0xFFA8E6CF,
            0xFFA8D8EA,
            0xFFC9B6FF,
            0xFFFFB8C6
        };

        SweepGradient gradient = new SweepGradient(
            getWidth() / 2f,
            getHeight() / 2f,
            colors,
            null
        );

        paint.setShader(gradient);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);

        // Ambient tube glow
        paint.setStrokeWidth(5.5f * density);
        paint.setAlpha(100);
        paint.setMaskFilter(
            new BlurMaskFilter(
                14f * density,
                BlurMaskFilter.Blur.NORMAL
            )
        );
        canvas.drawPath(borderPath, paint);

        // Main luminous tube
        paint.setMaskFilter(null);
        paint.setStrokeWidth(4f * density);
        paint.setAlpha(220);
        canvas.drawPath(borderPath, paint);

        // Circulating light
        paint.setShader(null);
        drawMovingLight(canvas);

        paint.setShader(null);
        paint.setMaskFilter(null);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopNeon();
        super.onDetachedFromWindow();
    }
}
