package com.aaqib.vaanisetu.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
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

    private val density = resources.displayMetrics.density

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(22f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerBottomGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerTopSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val dotGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(4f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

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

    init {
        // Software layer ensures BlurMaskFilter renders a true soft CSS-like glow on all devices.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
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
        val ringRadius = size * 0.34f
        val innerRadius = ringRadius - (1.5f * density)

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
                floatArrayOf(0f, 0.35f, 0.70f, 1f)
            )
            ringPaint.shader = LinearGradient(
                cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius,
                intArrayOf(
                    Color.argb(90, 143, 168, 255),
                    Color.argb(150, 15, 61, 214),
                    Color.argb(120, 123, 97, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            innerPaint.shader = RadialGradient(
                cx - innerRadius * 0.34f, cy - innerRadius * 0.42f, innerRadius * 1.48f,
                intArrayOf(
                    Color.parseColor("#1E2038"),
                    Color.parseColor("#0D0E18"),
                    Color.parseColor("#06060B")
                ),
                floatArrayOf(0f, 0.70f, 1f),
                Shader.TileMode.CLAMP
            )
            innerBottomGlowPaint.shader = RadialGradient(
                cx, cy + innerRadius * 0.65f, innerRadius * 0.95f,
                intArrayOf(
                    Color.argb(72, 15, 61, 214),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            innerTopSheenPaint.shader = LinearGradient(
                cx, cy - innerRadius, cx, cy + innerRadius,
                intArrayOf(
                    Color.argb(56, 255, 255, 255),
                    Color.argb(10, 255, 255, 255),
                    Color.argb(40, 15, 61, 214)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        // 1. Soft Blurred Rotating Cobalt-Violet Ambient Glow (matches CSS filter: blur(12px))
        val spinDeg = (elapsedMs / 4000f) * 360f % 360f
        sweepMatrix.setRotate(spinDeg, cx, cy)
        sweepShader?.setLocalMatrix(sweepMatrix)
        glowPaint.shader = sweepShader
        glowPaint.alpha = if (isListening) 215 else 95
        canvas.drawCircle(cx, cy, ringRadius * 1.04f, glowPaint)

        // 2. Razor-thin 1.5dp Gradient Outer Border Ring
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        // 3. Deep Frosted Glass Inner Circle + Inner Depth Shadows
        canvas.drawCircle(cx, cy, innerRadius, innerPaint)
        canvas.drawCircle(cx, cy, innerRadius, innerBottomGlowPaint)
        canvas.drawCircle(cx, cy, innerRadius - 0.8f * density, innerTopSheenPaint)

        // 4. 16-Dot Orb inside (exact v8 math)
        val dotCount = 16
        val baseRadius = innerRadius * 0.48f
        val dotSize = innerRadius * 0.047f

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
                alpha = 0.42f + 0.25f * ((breath + 1f) / 2f)
            }

            val x = cx + cos(angle) * radius
            val y = cy + sin(angle) * radius

            val aInt = (alpha.coerceIn(0f, 1f) * 255).toInt()
            val color = when (i % 3) {
                0 -> Color.argb(aInt, 143, 168, 255)
                1 -> Color.argb(aInt, 123, 97, 255)
                else -> Color.argb(((alpha + 0.2f).coerceAtMost(1f) * 255).toInt(), 15, 61, 214)
            }

            if (isListening) {
                dotGlowPaint.color = color
                dotGlowPaint.alpha = (aInt * 0.55f).toInt()
                canvas.drawCircle(x, y, r * 1.45f, dotGlowPaint)
            }
            dotPaint.color = color
            canvas.drawCircle(x, y, r, dotPaint)
        }
    }
}
