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
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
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

    // Smooth 0f (idle) -> 1f (listening) blend so clicks NEVER jerk or snap
    private var listenBlend = 0f
    private var blendAnimator: ValueAnimator? = null

    // Continuous phase integration so dots accelerate/decelerate smoothly with zero jump
    private var lastFrameMs = 0L
    private var orbitAngle = 0f
    private var wavePhase = 0f
    private var haloDeg = 0f

    private val density = resources.displayMetrics.density

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(24f * density, BlurMaskFilter.Blur.NORMAL)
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
        maskFilter = BlurMaskFilter(4.5f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val sweepMatrix = Matrix()
    private var lastW = 0
    private var lastH = 0
    private var sweepShader: SweepGradient? = null

    private val frameAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 10000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            val dt = if (lastFrameMs == 0L) 16f else (now - lastFrameMs).coerceIn(1L, 50L).toFloat()
            lastFrameMs = now

            // Smoothly interpolate angular speed & wave speed based on listenBlend
            val orbitSpeed = 0.00035f + (0.0011f - 0.00035f) * listenBlend
            val waveSpeed = 0.002f + (0.0042f - 0.002f) * listenBlend
            val haloSpeed = 0.09f + (0.14f - 0.09f) * listenBlend

            orbitAngle += dt * orbitSpeed
            wavePhase += dt * waveSpeed
            haloDeg = (haloDeg + dt * haloSpeed) % 360f
            invalidate()
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animate().cancel()
                animate()
                    .scaleX(0.95f)
                    .scaleY(0.95f)
                    .setDuration(130)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            MotionEvent.ACTION_UP -> {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                animate().cancel()
                animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(190)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            MotionEvent.ACTION_CANCEL -> {
                animate().cancel()
                animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(190)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
        return super.onTouchEvent(event)
    }

    fun setActive(active: Boolean) {
        isActive = active
        syncAnimator()
    }

    fun setListening(listening: Boolean) {
        if (isListening == listening) return
        isListening = listening
        blendAnimator?.cancel()
        blendAnimator = ValueAnimator.ofFloat(listenBlend, if (listening) 1f else 0f).apply {
            duration = 340L
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                listenBlend = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        syncAnimator()
    }

    private fun syncAnimator() {
        val shouldRun = isActive && isAttachedToWindow && visibility == VISIBLE
        if (shouldRun) {
            if (!frameAnimator.isRunning) {
                lastFrameMs = 0L
                frameAnimator.start()
            }
        } else {
            if (frameAnimator.isRunning) frameAnimator.cancel()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimator()
    }

    override fun onDetachedFromWindow() {
        frameAnimator.cancel()
        blendAnimator?.cancel()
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

        // 1. Soft Blurred Rotating Cobalt-Violet Ambient Glow (smoothly blends alpha on click)
        sweepMatrix.setRotate(haloDeg, cx, cy)
        sweepShader?.setLocalMatrix(sweepMatrix)
        glowPaint.shader = sweepShader
        glowPaint.alpha = (88f + (220f - 88f) * listenBlend).toInt()
        canvas.drawCircle(cx, cy, ringRadius * (1.02f + 0.03f * listenBlend), glowPaint)

        // 2. Razor-thin 1.5dp Gradient Outer Border Ring
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        // 3. Deep Frosted Glass Inner Circle + Depth Shadows
        canvas.drawCircle(cx, cy, innerRadius, innerPaint)
        canvas.drawCircle(cx, cy, innerRadius, innerBottomGlowPaint)
        canvas.drawCircle(cx, cy, innerRadius - 0.8f * density, innerTopSheenPaint)

        // 4. 16-Dot Orb (smoothly blended between idle & listening)
        val dotCount = 16
        val baseRadius = innerRadius * 0.48f
        val dotSize = innerRadius * 0.047f

        val waveAmp = 0.06f + (0.20f - 0.06f) * listenBlend
        val phaseSpread = 0.4f + (0.7f - 0.4f) * listenBlend

        for (i in 0 until dotCount) {
            val frac = i.toFloat() / dotCount
            val angle = (frac * Math.PI * 2.0).toFloat() + orbitAngle
            val wave = sin(wavePhase + i * phaseSpread)
            val norm = (wave + 1f) / 2f

            val radius = baseRadius + wave * (baseRadius * waveAmp)
            val r = dotSize * (1f + (0.30f * norm - 0.05f) * listenBlend)
            val alpha = (0.42f + 0.23f * listenBlend) + (0.25f + 0.10f * listenBlend) * norm

            val x = cx + cos(angle) * radius
            val y = cy + sin(angle) * radius

            val aInt = (alpha.coerceIn(0f, 1f) * 255).toInt()
            val color = when (i % 3) {
                0 -> Color.argb(aInt, 143, 168, 255)
                1 -> Color.argb(aInt, 123, 97, 255)
                else -> Color.argb(((alpha + 0.2f).coerceAtMost(1f) * 255).toInt(), 15, 61, 214)
            }

            if (listenBlend > 0.05f) {
                dotGlowPaint.color = color
                dotGlowPaint.alpha = (aInt * 0.55f * listenBlend).toInt()
                canvas.drawCircle(x, y, r * 1.45f, dotGlowPaint)
            }
            dotPaint.color = color
            canvas.drawCircle(x, y, r, dotPaint)
        }
    }
}
