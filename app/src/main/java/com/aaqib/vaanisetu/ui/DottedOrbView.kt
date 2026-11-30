package com.aaqib.vaanisetu.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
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
    private var elapsedMs = 0f

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val sweepMatrix = Matrix()
    private var lastW = 0
    private var lastH = 0
    private var sweepShader: SweepGradient? = null

    private val animator = ValueAnimator.ofFloat(0f, 100000f).apply {
        duration = 100000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            elapsedMs = it.animatedValue as Float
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
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val cx = w / 2f
        val cy = h / 2f
        val size = min(w, h).toFloat()
        val ringRadius = size * 0.36f
        val innerRadius = ringRadius - (resources.displayMetrics.density * 1.5f)

        if (w != lastW || h != lastH || sweepShader == null) {
            lastW = w
            lastH = h
            sweepShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.parseColor("#0F3DD6"),
                    Color.parseColor("#7B61FF"),
                    Color.parseColor("#1E1B4B"),
                    Color.parseColor("#0F3DD6")
                ),
                floatArrayOf(0f, 0.33f, 0.66f, 1f)
            )
            ringPaint.shader = android.graphics.LinearGradient(
                cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius,
                intArrayOf(
                    Color.argb(82, 143, 168, 255),
                    Color.argb(140, 15, 61, 214),
                    Color.argb(115, 123, 97, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            innerPaint.shader = RadialGradient(
                cx - innerRadius * 0.36f, cy - innerRadius * 0.48f, innerRadius * 1.45f,
                intArrayOf(
                    Color.parseColor("#1C1E33"),
                    Color.parseColor("#0D0E18"),
                    Color.parseColor("#07070D")
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        // 1. Rotating cobalt-violet ambient glow halo behind the orb
        val spinDeg = (elapsedMs / 4000f) * 360f % 360f
        sweepMatrix.setRotate(spinDeg, cx, cy)
        sweepShader?.setLocalMatrix(sweepMatrix)
        haloPaint.shader = sweepShader
        haloPaint.alpha = if (isListening) 160 else 58
        canvas.drawCircle(cx, cy, ringRadius * 1.24f, haloPaint)

        // Soft fade mask around halo edge so it looks blurred like CSS filter: blur(12px)
        haloPaint.shader = RadialGradient(
            cx, cy, ringRadius * 1.26f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(if (isListening) 90 else 45, 15, 61, 214),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.72f, 0.86f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, ringRadius * 1.26f, haloPaint)

        // 2. 1.5dp gradient outer border ring
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        // 3. Dark frosted glass inner circle
        canvas.drawCircle(cx, cy, innerRadius, innerPaint)
        innerHighlightPaint.strokeWidth = resources.displayMetrics.density * 1f
        innerHighlightPaint.color = Color.argb(36, 255, 255, 255)
        canvas.drawCircle(cx, cy, innerRadius - 1f, innerHighlightPaint)

        // 4. 16-Dot Orb inside (exact drawOrb() math from v8 HTML)
        val dotCount = 16
        val baseRadius = innerRadius * 0.48f
        val dotSize = innerRadius * 0.048f

        for (i in 0 until dotCount) {
            val frac = i.toFloat() / dotCount
            var angle = (frac * Math.PI * 2.0).toFloat()
            val radius: Float
            val r: Float
            val alpha: Float

            if (isListening) {
                val wave = sin(elapsedMs * 0.004f + i * 0.7f)
                angle += elapsedMs * 0.0011f
                radius = baseRadius + wave * (baseRadius * 0.20f)
                r = dotSize * (0.95f + 0.35f * ((wave + 1f) / 2f))
                alpha = 0.65f + 0.35f * ((wave + 1f) / 2f)
            } else {
                angle += elapsedMs * 0.00035f
                val breath = sin(elapsedMs * 0.002f + i * 0.4f)
                radius = baseRadius + breath * (baseRadius * 0.06f)
                r = dotSize
                alpha = 0.40f + 0.25f * ((breath + 1f) / 2f)
            }

            val x = cx + cos(angle) * radius
            val y = cy + sin(angle) * radius

            val aInt = (alpha.coerceIn(0f, 1f) * 255).toInt()
            dotPaint.color = when (i % 3) {
                0 -> Color.argb(aInt, 143, 168, 255) // #8FA8FF Ice-Blue
                1 -> Color.argb(aInt, 123, 97, 255)  // #7B61FF Violet
                else -> Color.argb(((alpha + 0.2f).coerceAtMost(1f) * 255).toInt(), 15, 61, 214) // #0F3DD6 Cobalt
            }
            canvas.drawCircle(x, y, r, dotPaint)
        }
    }
}
