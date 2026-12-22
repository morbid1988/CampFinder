package com.example.torch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin

class LiquidGlassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint3 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 255, 255, 255)
    }

    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 8000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        bgPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            Color.parseColor("#0B1A16"),
            Color.parseColor("#0F2E26"),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        drawBlob(
            canvas, blobPaint1,
            w * (0.3f + 0.15f * cos(phase)),
            h * (0.3f + 0.18f * sin(phase)),
            w * 0.55f, "#1E6F5C", "#001E6F5C"
        )
        drawBlob(
            canvas, blobPaint2,
            w * (0.7f + 0.18f * sin(phase * 1.3f)),
            h * (0.65f + 0.15f * cos(phase * 1.1f)),
            w * 0.6f, "#29BB89", "#0029BB89"
        )
        drawBlob(
            canvas, blobPaint3,
            w * (0.5f + 0.2f * cos(phase * 0.8f)),
            h * (0.85f - 0.12f * sin(phase * 1.5f)),
            w * 0.5f, "#289672", "#00289672"
        )

        canvas.drawRect(0f, 0f, w, h, glassOverlayPaint)
    }

    private fun drawBlob(
        canvas: Canvas,
        paint: Paint,
        cx: Float,
        cy: Float,
        radius: Float,
        startColor: String,
        endColor: String
    ) {
        paint.shader = RadialGradient(
            cx, cy, radius,
            Color.parseColor(startColor),
            Color.parseColor(endColor),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, paint)
    }
}
