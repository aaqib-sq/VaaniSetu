package com.aaqib.vaanisetu.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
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
 *
 * Mini diagnostic status pill: bubble se command chale to bubble ke paas
 * 3 second ke liye chhota non-clickable pill dikhta hai —
 * "सुना: '...' → स्टेप 1/2..." ya error ki wajah — phir apne aap gayab.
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

    /** Mini diagnostic status pill — bubble ke paas, 3s ke liye. */
    private var statusPill: TextView? = null
    private var statusPillParams: WindowManager.LayoutParams? = null
    private val statusHandler = Handler(Looper.getMainLooper())
    private var hideStatusRunnable: Runnable? = null

    private val density = service.resources.displayMetrics.density
    private val micSize = (56 * density).toInt()
    private val closeSize = (28 * density).toInt()
    private val boxSize = micSize + closeSize
    private val pillWidth = (260 * density).toInt()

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
        hideStatusRunnable?.let { statusHandler.removeCallbacks(it) }
        hideStatusRunnable = null
        statusPill?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {
                // Pehle se hata hua ho to ignore karo.
            }
        }
        statusPill = null
        statusPillParams = null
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

    // ---- Mini diagnostic status pill ----

    /**
     * Bubble ke paas 3 second ke liye status pill dikhao.
     * Har nayi call purana 3s timer reset kar deti hai — chain chalte
     * samay pill dikhta rehta hai, aakhri update ke 3s baad gayab hota hai.
     */
    fun showStatus(text: String) {
        val pill = statusPill ?: createStatusPill() ?: return
        pill.text = text
        positionStatusPill()
        pill.visibility = View.VISIBLE
        hideStatusRunnable?.let { statusHandler.removeCallbacks(it) }
        val runnable = Runnable { hideStatus() }
        hideStatusRunnable = runnable
        statusHandler.postDelayed(runnable, 3000)
    }

    fun hideStatus() {
        statusPill?.visibility = View.GONE
    }

    private fun createStatusPill(): TextView? {
        if (container == null) return null
        val pill = TextView(service).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(
                (10 * density).toInt(), (6 * density).toInt(),
                (10 * density).toInt(), (6 * density).toInt()
            )
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14 * density
                setColor(Color.parseColor("#CC212121"))
            }
            isClickable = false
            isFocusable = false
            visibility = View.GONE
        }
        val lp = WindowManager.LayoutParams(
            pillWidth, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        try {
            windowManager.addView(pill, lp)
        } catch (e: Exception) {
            return null
        }
        statusPill = pill
        statusPillParams = lp
        return pill
    }

    /** Pill ko bubble ke baayein rakho; jagah na ho to daayein. */
    private fun positionStatusPill() {
        val pill = statusPill ?: return
        val lp = statusPillParams ?: return
        val bubbleParams = params ?: return
        val metrics = service.resources.displayMetrics
        val gap = (12 * density).toInt()
        val leftX = bubbleParams.x - pillWidth - gap
        lp.x = if (leftX >= 0) {
            leftX
        } else {
            minOf(
                bubbleParams.x + boxSize + gap,
                (metrics.widthPixels - pillWidth).coerceAtLeast(0)
            )
        }
        lp.y = bubbleParams.y
        try {
            windowManager.updateViewLayout(pill, lp)
        } catch (e: Exception) {
            // Position update fail ho to purani jagah hi rehne do.
        }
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
                if (statusPill?.visibility == View.VISIBLE) {
                    positionStatusPill()
                }
                if (!moved) onMicTap()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return false
    }
}
