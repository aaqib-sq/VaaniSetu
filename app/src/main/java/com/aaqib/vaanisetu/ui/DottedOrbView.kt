package com.aaqib.vaanisetu.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class DottedOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var isListening = false
    private var isActive = true
    private var phase = 0f

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val cobalt = Color.parseColor("#0F3DD6")
    private val violet = Color.parseColor("#7B61FF")
    private val iceBlue = Color.parseColor("#8FA8FF")

    private val animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setActive(active: Boolean) {
        isActive = active
        syncAnimator()
    }

    fun setListening(listening: Boolean) {
        if (isListening == listening) return
        isListening = listening
        animator.duration = if (listening) 1200L else 2800L
        syncAnimator()
        invalidate()
    }

    private fun syncAnimator() {
        val shouldRun = isActive && isAttachedToWindow && visibility == VISIBLE
        if (shouldRun) {
            if (!animator.isRunning) animator.start()
        } else {
            if (animator.isRunning) animator.cancel()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimator()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAnimator()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) * 0.42f
        if (maxR <= 0f) return

        // Subtle AMOLED ambient radial glow
        val glowAlpha = if (isListening) 0.30f else 0.14f
        glowPaint.shader = RadialGradient(
            cx, cy, maxR * 1.1f,
            intArrayOf(
                Color.argb((glowAlpha * 255).toInt(), 123, 97, 255),
                Color.argb((glowAlpha * 140).toInt(), 15, 61, 214),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxR * 1.1f, glowPaint)

        // Core center dot
        val pulse = if (isListening) (1f + 0.25f * sin(phase * 2f)) else (1f + 0.08f * sin(phase))
        dotPaint.color = iceBlue
        dotPaint.alpha = 240
        canvas.drawCircle(cx, cy, maxR * 0.075f * pulse, dotPaint)

        // 3 concentric spherical dot rings: (count, radiusRatio, baseDotRatio, speedMult)
        val rings = arrayOf(
            floatArrayOf(8f, 0.28f, 0.042f, 1f),
            floatArrayOf(14f, 0.54f, 0.036f, -0.7f),
            floatArrayOf(20f, 0.80f, 0.028f, 0.45f)
        )
        val ringColors = intArrayOf(iceBlue, violet, cobalt)

        for (rIdx in rings.indices) {
            val count = rings[rIdx][0].toInt()
            val baseR = maxR * rings[rIdx][1]
            val dotR = maxR * rings[rIdx][2]
            val dir = rings[rIdx][3]
            val color = ringColors[rIdx]

            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count).toFloat() + phase * dir * (if (isListening) 1f else 0.25f)
                val wave = if (isListening) {
                    1f + 0.14f * sin(phase * 2f - rIdx * 1.1f + i * 0.5f)
                } else {
                    1f + 0.04f * sin(phase - rIdx * 0.8f)
                }
                val r = baseR * wave
                val x = cx + r * cos(angle)
                val y = cy + r * sin(angle)

                val sizeScale = if (isListening) {
                    0.85f + 0.35f * (0.5f + 0.5f * sin(phase * 2f + i * 0.6f))
                } else {
                    0.9f + 0.15f * (0.5f + 0.5f * sin(phase + i * 0.4f))
                }
                dotPaint.color = color
                dotPaint.alpha = if (isListening) 235 else (175 + rIdx * 20).coerceAtMost(220)
                canvas.drawCircle(x, y, dotR * sizeScale, dotPaint)
            }
        }
    }
}
