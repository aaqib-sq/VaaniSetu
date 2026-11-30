package com.aaqib.vaanisetu.accessibility

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.aaqib.vaanisetu.R
import com.aaqib.vaanisetu.ui.UiLanguage
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * VaaniSetu v8 Top Feedback Pill:
 * - Soft rotating cobalt-violet blurred glow behind pill
 * - Frosted dark capsule (#161622 -> #0B0B12) with subtle #8FA8FF sheen
 * - Mini 10-dot animated orb (listening) OR animated checkmark (success)
 * - 520ms true center-out clip reveal on every text update
 * - Localized via UiLanguage (English / Hinglish / हिंदी)
 */
class FeedbackPillManager(private val service: VaaniAccessibilityService) {

    private val windowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var pillContainer: PillGlowContainer? = null
    private var hideRunnable: Runnable? = null

    fun showListening(partial: String = "") {
        val base = UiLanguage.t(service, "pillListening")
        val text = if (partial.isBlank()) base else partial
        show(text, mode = PillMode.LISTENING, autoHideMs = 2400)
    }

    fun showStopped() {
        show(UiLanguage.t(service, "pillStopped"), mode = PillMode.NEUTRAL, autoHideMs = 1500)
    }

    fun showMessage(text: String, autoHideMs: Long = 2200) {
        val clean = localizeServiceMessage(text)
        val isSuccess = clean.contains("✓") || clean.startsWith("Opened") || clean.startsWith("Done")
        show(
            clean,
            mode = if (isSuccess) PillMode.SUCCESS else PillMode.NEUTRAL,
            autoHideMs = autoHideMs
        )
    }

    fun hide() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        removeViewNow()
    }

    fun isShowing(): Boolean = pillContainer != null

    private fun localizeServiceMessage(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("सुना:")) {
            val payload = t.removePrefix("सुना:").trim()
            return UiLanguage.t(service, "pillHeardPrefix") + payload
        }
        if (t == "सभी स्टेप पूरे ✓") {
            return UiLanguage.t(service, "pillAllDone")
        }
        return t
    }

    private fun hideAnimated() {
        val view = pillContainer ?: return
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        view.animate().cancel()
        view.animate()
            .translationY(-dp(70).toFloat())
            .alpha(0f)
            .setDuration(280)
            .withEndAction { removeViewNow() }
            .start()
    }

    private fun removeViewNow() {
        pillContainer?.let { view ->
            try {
                view.stopAnimations()
                view.animate().cancel()
            } catch (_: Exception) {}
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {}
        }
        pillContainer = null
    }

    private fun show(text: String, mode: PillMode, autoHideMs: Long) {
        if (!VaaniAccessibilityService.isFeedbackPillEnabled(service)) return
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null

        val existing = pillContainer
        if (existing != null && existing.parent != null) {
            existing.animate().cancel()
            existing.translationY = 0f
            existing.scaleX = 1f
            existing.scaleY = 1f
            existing.alpha = 1f
            existing.updateContent(text, mode)
        } else {
            val view = PillGlowContainer(service).also { pillContainer = it }
            view.updateContent(text, mode)
            try {
                windowManager.addView(view, pillParams())
            } catch (_: Exception) {
                pillContainer = null
                return
            }
            // Center-out capsule expand (~500ms)
            view.post {
                if (view.parent == null) return@post
                view.pivotX = view.width / 2f
                view.pivotY = view.height / 2f
                view.scaleX = 0.34f
                view.scaleY = 0.78f
                view.alpha = 0f
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(500)
                    .setInterpolator(DecelerateInterpolator(1.6f))
                    .start()
            }
        }

        if (autoHideMs > 0) {
            val runnable = Runnable { hideAnimated() }
            hideRunnable = runnable
            handler.postDelayed(runnable, autoHideMs)
        }
    }

    private fun pillParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + dp(4)
        }
    }

    private fun statusBarHeight(): Int {
        val resId = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) service.resources.getDimensionPixelSize(resId) else 0
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            service.resources.displayMetrics
        ).roundToInt()
    }

    private enum class PillMode { LISTENING, SUCCESS, NEUTRAL }

    /**
     * Outer container with rotating blurred cobalt-violet halo + dark frosted pill body.
     */
    private class PillGlowContainer(context: Context) : FrameLayout(context) {

        private val density = resources.displayMetrics.density
        private val padHalo = (10f * density).roundToInt()

        private var mode: PillMode = PillMode.LISTENING
        private var spinDeg = 0f

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(9f * density, BlurMaskFilter.Blur.NORMAL)
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Color.argb(66, 143, 168, 255)
        }
        private val topSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f * density
            color = Color.argb(34, 255, 255, 255)
        }

        private val sweepMatrix = Matrix()
        private var sweepShader: SweepGradient? = null
        private val rect = RectF()
        private var lastW = 0
        private var lastH = 0

        private val miniOrb: MiniOrbView
        private val checkView: AnimatedCheckView
        private val tvText: CenterRevealTextView

        private val spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                spinDeg = it.animatedValue as Float
                invalidate()
            }
        }

        init {
            setWillNotDraw(false)
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            setPadding(padHalo, padHalo, padHalo, padHalo)

            val contentRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (11f * density).roundToInt(),
                    (7f * density).roundToInt(),
                    (15f * density).roundToInt(),
                    (7f * density).roundToInt()
                )
            }

            miniOrb = MiniOrbView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    (18f * density).roundToInt(),
                    (18f * density).roundToInt()
                ).apply { marginEnd = (9f * density).roundToInt() }
            }

            checkView = AnimatedCheckView(context).apply {
                visibility = GONE
                layoutParams = LinearLayout.LayoutParams(
                    (18f * density).roundToInt(),
                    (18f * density).roundToInt()
                ).apply { marginEnd = (9f * density).roundToInt() }
            }

            tvText = CenterRevealTextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxWidth = (resources.displayMetrics.widthPixels * 0.72f).roundToInt()
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                try {
                    typeface = ResourcesCompat.getFont(context, R.font.inter_medium)
                } catch (_: Exception) {}
            }

            contentRow.addView(miniOrb)
            contentRow.addView(checkView)
            contentRow.addView(tvText)
            addView(contentRow)
        }

        fun updateContent(text: String, newMode: PillMode) {
            mode = newMode
            when (newMode) {
                PillMode.LISTENING -> {
                    miniOrb.visibility = VISIBLE
                    miniOrb.startAnim()
                    checkView.visibility = GONE
                    if (!spinAnimator.isRunning) spinAnimator.start()
                }
                PillMode.SUCCESS -> {
                    miniOrb.visibility = GONE
                    miniOrb.stopAnim()
                    checkView.visibility = VISIBLE
                    checkView.play()
                    if (!spinAnimator.isRunning) spinAnimator.start()
                }
                PillMode.NEUTRAL -> {
                    miniOrb.visibility = VISIBLE
                    miniOrb.stopAnim()
                    checkView.visibility = GONE
                    spinAnimator.cancel()
                }
            }
            if (tvText.text.toString() != text) {
                tvText.setTextWithCenterReveal(text)
            }
            invalidate()
        }

        fun stopAnimations() {
            spinAnimator.cancel()
            miniOrb.stopAnim()
            checkView.stop()
            tvText.stopReveal()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width
            val h = height
            if (w <= 0 || h <= 0) {
                super.onDraw(canvas)
                return
            }

            val left = padHalo.toFloat()
            val top = padHalo.toFloat()
            val right = (w - padHalo).toFloat()
            val bottom = (h - padHalo).toFloat()
            val radius = (bottom - top) / 2f

            if (w != lastW || h != lastH || sweepShader == null) {
                lastW = w
                lastH = h
                sweepShader = SweepGradient(
                    w / 2f, h / 2f,
                    intArrayOf(
                        Color.parseColor("#0F3DD6"),
                        Color.parseColor("#7B61FF"),
                        Color.parseColor("#4338CA"),
                        Color.parseColor("#0F3DD6")
                    ),
                    floatArrayOf(0f, 0.33f, 0.66f, 1f)
                )
                bodyPaint.shader = LinearGradient(
                    0f, top, 0f, bottom,
                    Color.argb(248, 22, 22, 34),
                    Color.argb(252, 11, 11, 18),
                    Shader.TileMode.CLAMP
                )
            }

            // 1. Rotating blurred cobalt-violet glow behind pill
            val glowAlpha = when (mode) {
                PillMode.LISTENING -> 215
                PillMode.SUCCESS -> 150
                PillMode.NEUTRAL -> 0
            }
            if (glowAlpha > 0) {
                sweepMatrix.setRotate(spinDeg, w / 2f, h / 2f)
                sweepShader?.setLocalMatrix(sweepMatrix)
                glowPaint.shader = sweepShader
                glowPaint.alpha = glowAlpha
                rect.set(left - 2f * density, top - 2f * density, right + 2f * density, bottom + 2f * density)
                canvas.drawRoundRect(rect, radius + 2f * density, radius + 2f * density, glowPaint)
            }

            // 2. Frosted dark capsule body + border + top sheen
            rect.set(left, top, right, bottom)
            canvas.drawRoundRect(rect, radius, radius, bodyPaint)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)

            rect.set(left + density, top + density, right - density, bottom - density)
            canvas.drawRoundRect(rect, radius, radius, topSheenPaint)

            super.onDraw(canvas)
        }
    }

    /** True center-out horizontal clip reveal (520ms, matches v8 centerOutReveal). */
    private class CenterRevealTextView(context: Context) : TextView(context) {
        private var revealProgress = 1f
        private var revealAnimator: ValueAnimator? = null

        fun setTextWithCenterReveal(newText: String) {
            text = newText
            revealAnimator?.cancel()
            revealProgress = 0.08f
            revealAnimator = ValueAnimator.ofFloat(0.08f, 1f).apply {
                duration = 520L
                interpolator = DecelerateInterpolator(1.7f)
                addUpdateListener {
                    revealProgress = it.animatedValue as Float
                    alpha = 0.15f + 0.85f * revealProgress
                    scaleX = 0.88f + 0.12f * revealProgress
                    invalidate()
                }
                start()
            }
        }

        fun stopReveal() {
            revealAnimator?.cancel()
            revealProgress = 1f
        }

        override fun onDraw(canvas: Canvas) {
            if (revealProgress < 0.999f && width > 0) {
                val cx = width / 2f
                val half = cx * revealProgress
                canvas.save()
                canvas.clipRect(cx - half, 0f, cx + half, height.toFloat())
                super.onDraw(canvas)
                canvas.restore()
            } else {
                super.onDraw(canvas)
            }
        }
    }

    /** 10-dot mini animated orb inside the top feedback pill. */
    private class MiniOrbView(context: Context) : View(context) {
        private var elapsedMs = 0f
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val animator = ValueAnimator.ofFloat(0f, 100000f).apply {
            duration = 100000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                elapsedMs = it.animatedValue as Float
                invalidate()
            }
        }

        fun startAnim() {
            if (!animator.isRunning) animator.start()
        }

        fun stopAnim() {
            animator.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val baseR = min(width, height) * 0.34f
            val dotR = min(width, height) * 0.075f
            val count = 10
            for (i in 0 until count) {
                val frac = i.toFloat() / count
                val wave = sin(elapsedMs * 0.005f + i * 0.7f)
                val angle = (frac * Math.PI * 2.0).toFloat() + elapsedMs * 0.0014f
                val r = baseR + wave * (baseR * 0.2f)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r
                val alpha = ((0.65f + 0.35f * ((wave + 1f) / 2f)) * 255).toInt()
                dotPaint.color = when (i % 3) {
                    0 -> Color.argb(alpha, 143, 168, 255)
                    1 -> Color.argb(alpha, 123, 97, 255)
                    else -> Color.argb(255, 15, 61, 214)
                }
                canvas.drawCircle(x, y, dotR, dotPaint)
            }
        }
    }

    /** Animated SVG-style stroke checkmark for success state. */
    private class AnimatedCheckView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private var progress = 0f
        private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            color = Color.parseColor("#8FA8FF")
            strokeCap = Paint.Cap.ROUND
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * density
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val tickPath = Path()
        private val drawPath = Path()
        private var animator: ValueAnimator? = null

        fun play() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 520L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stop() {
            animator?.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = min(width, height) * 0.42f
            val circleSweep = (progress / 0.6f).coerceIn(0f, 1f) * 360f
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, circleSweep, false, circlePaint)

            if (progress > 0.45f) {
                val tickP = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                tickPath.reset()
                tickPath.moveTo(width * 0.30f, height * 0.52f)
                tickPath.lineTo(width * 0.44f, height * 0.66f)
                tickPath.lineTo(width * 0.72f, height * 0.36f)
                val pm = PathMeasure(tickPath, false)
                drawPath.reset()
                pm.getSegment(0f, pm.length * tickP, drawPath, true)
                canvas.drawPath(drawPath, tickPaint)
            }
        }
    }
}
