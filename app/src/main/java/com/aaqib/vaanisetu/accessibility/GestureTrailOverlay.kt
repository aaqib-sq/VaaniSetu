package com.aaqib.vaanisetu.accessibility

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Non-touchable accessibility overlay showing a brief visual trail after
 * completed Swipe/Scroll/LongPress gestures (approved by Aaqib).
 * Rapid-fire safe: cancels any active animator before starting a new trail.
 */
class GestureTrailOverlay(context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val trailView = TrailView(context)
    private var attached = false

    private fun ensureAttached() {
        if (attached) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        try {
            wm.addView(trailView, params)
            attached = true
        } catch (_: Exception) {
            // Overlay attach fail on restricted window — safe no-op
        }
    }

    fun showLine(startX: Float, startY: Float, endX: Float, endY: Float, fadeMs: Long = 280L) {
        ensureAttached()
        if (attached) {
            trailView.animateLine(startX, startY, endX, endY, fadeMs)
        }
    }

    fun showRing(cx: Float, cy: Float, fadeMs: Long = 400L) {
        ensureAttached()
        if (attached) {
            trailView.animateRing(cx, cy, fadeMs)
        }
    }

    fun hide() {
        trailView.cancelAnim()
        if (attached) {
            try {
                wm.removeView(trailView)
            } catch (_: Exception) {
            }
            attached = false
        }
    }

    private class TrailView(context: Context) : View(context) {
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64B5F6")
            strokeWidth = 10f
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E0E0")
            style = Paint.Style.FILL
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64B5F6")
            strokeWidth = 7f
            style = Paint.Style.STROKE
        }

        private var isLine = false
        private var isRing = false
        private var sx = 0f
        private var sy = 0f
        private var ex = 0f
        private var ey = 0f
        private var rcx = 0f
        private var rcy = 0f
        private var progress = 0f
        private var animator: ValueAnimator? = null

        fun cancelAnim() {
            animator?.cancel()
            animator = null
            isLine = false
            isRing = false
            invalidate()
        }

        fun animateLine(startX: Float, startY: Float, endX: Float, endY: Float, fadeMs: Long) {
            cancelAnim()
            isLine = true
            sx = startX
            sy = startY
            ex = endX
            ey = endY
            progress = 0f
            visibility = VISIBLE
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = fadeMs
                addUpdateListener { anim ->
                    progress = anim.animatedValue as Float
                    if (progress >= 1f) {
                        isLine = false
                        visibility = GONE
                    }
                    invalidate()
                }
                start()
            }
        }

        fun animateRing(cx: Float, cy: Float, fadeMs: Long) {
            cancelAnim()
            isRing = true
            rcx = cx
            rcy = cy
            progress = 0f
            visibility = VISIBLE
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = fadeMs
                addUpdateListener { anim ->
                    progress = anim.animatedValue as Float
                    if (progress >= 1f) {
                        isRing = false
                        visibility = GONE
                    }
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val alpha = ((1f - progress) * 230f).toInt().coerceIn(0, 255)
            if (isLine) {
                linePaint.alpha = alpha
                dotPaint.alpha = alpha
                canvas.drawLine(sx, sy, ex, ey, linePaint)
                canvas.drawCircle(ex, ey, 14f, dotPaint)
            } else if (isRing) {
                ringPaint.alpha = alpha
                val radius = 24f + progress * 34f
                canvas.drawCircle(rcx, rcy, radius, ringPaint)
            }
        }
    }
}
