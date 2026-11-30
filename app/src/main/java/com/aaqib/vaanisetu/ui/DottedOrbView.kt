package com.aaqib.vaanisetu.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Dotted orb — Stage C Mic tab ka center piece. Pure View + Canvas +
 * ValueAnimator, koi library nahi. Logo wali 9-dot bridge arch.
 *
 * 2 states: Idle (saans jaisi halki breathing) aur Listening (ripple
 * rings + tez pulse). Animator sirf tab chalta hai jab view attached +
 * visible + active ho — chhupa/detached ho to animator band, idle CPU 0%.
 */
class DottedOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = Color.parseColor("#8FA8FF")
    }

    /** 9 dots — beech wala sabse bada, kinare chhote (logo jaisa). */
    private val dotColors = intArrayOf(
        Color.parseColor("#0F3DD6"),
        Color.parseColor("#2446E2"),
        Color.parseColor("#4651EE"),
        Color.parseColor("#675CF9"),
        Color.parseColor("#8FA8FF"),
        Color.parseColor("#7B61FF"),
        Color.parseColor("#685DF9"),
        Color.parseColor("#7B8FFF"),
        Color.parseColor("#8FA8FF")
    )

    private var phase = 0f
    private var listening = false
    private var active = false
    private var animator: ValueAnimator? = null

    fun setListening(listening: Boolean) {
        if (this.listening == listening) return
        this.listening = listening
        animator?.duration = if (listening) 1200L else 2400L
        invalidate()
    }

    /** Activity ke onResume/onPause se chalao — band ho to animator ruk jaye. */
    fun setActive(active: Boolean) {
        if (this.active == active) return
        this.active = active
        updateAnimator()
    }

    private fun updateAnimator() {
        val shouldRun = active && isAttachedToWindow && visibility == VISIBLE
        if (shouldRun && animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (listening) 1200L else 2400L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (!shouldRun) {
            animator?.cancel()
            animator = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimator()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimator()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val want = dp(220f).toInt()
        val w = resolveSize(want, widthMeasureSpec)
        val h = resolveSize(want, heightMeasureSpec)
        val size = min(w, h)
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val archR = min(width, height) * 0.34f
        if (listening) {
            // Ripple — 2 chhalle, ek ke peeche ek, beech se bahar.
            for (i in 0 until 2) {
                val frac = (phase + i * 0.5f) % 1f
                val r = archR * (0.55f + frac * 0.75f)
                ringPaint.alpha = ((1f - frac) * 140f).toInt()
                canvas.drawCircle(cx, cy, r, ringPaint)
            }
        }
        // 9 dots — upar ki arch (200° se 340°), beech wala sabse upar.
        val breathe = 1f + (if (listening) 0.10f else 0.05f) *
            sin(phase * 2f * PI.toFloat()).toFloat()
        for (i in 0 until 9) {
            val angleDeg = 200f + i * 17.5f
            val angle = Math.toRadians(angleDeg.toDouble())
            val x = cx + archR * cos(angle).toFloat()
            val y = cy + archR * sin(angle).toFloat()
            val baseR = dp(3.2f + (4 - kotlin.math.abs(i - 4)) * 0.5f)
            dotPaint.color = dotColors[i]
            dotPaint.alpha = (220 + 35 *
                sin(phase * 2f * PI.toFloat() + i * 0.5f).toFloat()).toInt()
                .coerceIn(0, 255)
            canvas.drawCircle(x, y, baseR * breathe, dotPaint)
        }
    }

    private fun dp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )
    }
}
