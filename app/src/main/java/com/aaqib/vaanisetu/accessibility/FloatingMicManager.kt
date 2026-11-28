package com.aaqib.vaanisetu.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Draggable Tap-to-Listen floating mic bubble.
 *
 * TYPE_ACCESSIBILITY_OVERLAY use karta hai — isliye alag overlay
 * permission (SYSTEM_ALERT_WINDOW) nahi lagti; sirf AccessibilityService
 * se chalta hai. Bubble hamesha on nahi rehta: tap par hi sunta hai,
 * command milte hi band ho jata hai (battery bachane ke liye).
 *
 * Number overlay dikh raha ho to bubble ke paas ek chhota "✕" button
 * bhi dikhta hai — ek tap mein number hatane ke liye.
 */
class FloatingMicManager(
    private val service: AccessibilityService,
    private val onMicTap: () -> Unit,
    private val onCloseNumbersTap: () -> Unit
) {

    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)

    private var container: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var micBadge: TextView? = null
    private var closeButton: TextView? = null
    private var listening = false

    private val density = service.resources.displayMetrics.density
    private val micSize = (56 * density).toInt()
    private val closeSize = (28 * density).toInt()
    private val boxSize = micSize + closeSize

    fun isShowing(): Boolean = container != null

    fun show() {
        if (container != null) return
        val frame = FrameLayout(service)

        micBadge = TextView(service).apply {
            text = "🎙"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
            background = micBackground()
        }
        closeButton = TextView(service).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#424242"))
                setStroke((1.5f * density).toInt(), Color.WHITE)
            }
            visibility = View.GONE
            setOnClickListener { onCloseNumbersTap() }
        }

        frame.addView(
            micBadge,
            FrameLayout.LayoutParams(micSize, micSize).apply {
                leftMargin = closeSize / 2
                topMargin = closeSize / 2
            }
        )
        frame.addView(
            closeButton,
            FrameLayout.LayoutParams(closeSize, closeSize).apply {
                leftMargin = micSize
                topMargin = 0
            }
        )
        frame.setOnTouchListener { _, event -> handleTouch(event) }

        val metrics = service.resources.displayMetrics
        val layoutParams = WindowManager.LayoutParams(
            boxSize,
            boxSize,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - boxSize - (16 * density).toInt()
            y = metrics.heightPixels / 3
        }

        try {
            windowManager.addView(frame, layoutParams)
            container = frame
            params = layoutParams
        } catch (e: Exception) {
            container = null
            params = null
        }
    }

    fun hide() {
        val frame = container ?: return
        container = null
        params = null
        micBadge = null
        closeButton = null
        try {
            windowManager.removeView(frame)
        } catch (e: Exception) {
            // Pehle hi hata diya gaya ho to chup-chaap chhodo.
        }
    }

    /** Sunte samay bubble hara, warna neela. */
    fun setListening(isListening: Boolean) {
        listening = isListening
        micBadge?.background = micBackground()
    }

    /** Number overlay dikh raha ho to "✕" dikhao, warna chhipao. */
    fun setNumbersVisible(visible: Boolean) {
        closeButton?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun micBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                if (listening) Color.parseColor("#43A047")
                else Color.parseColor("#1976D2")
            )
            setStroke((1.5f * density).toInt(), Color.WHITE)
        }
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var downParamsX = 0
    private var downParamsY = 0
    private var moved = false

    private fun handleTouch(event: MotionEvent): Boolean {
        val layoutParams = params ?: return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downParamsX = layoutParams.x
                downParamsY = layoutParams.y
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downRawX).toInt()
                val dy = (event.rawY - downRawY).toInt()
                if (abs(dx) > 8 * density || abs(dy) > 8 * density) moved = true
                if (moved) {
                    val metrics = service.resources.displayMetrics
                    layoutParams.x = (downParamsX + dx).coerceIn(
                        0, (metrics.widthPixels - boxSize).coerceAtLeast(0)
                    )
                    layoutParams.y = (downParamsY + dy).coerceIn(
                        0, (metrics.heightPixels - boxSize).coerceAtLeast(0)
                    )
                    try {
                        windowManager.updateViewLayout(container, layoutParams)
                    } catch (e: Exception) {
                        // View hat chuka ho to ignore karo.
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) onMicTap()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return false
    }
}
