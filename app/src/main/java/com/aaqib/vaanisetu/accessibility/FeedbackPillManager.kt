package com.aaqib.vaanisetu.accessibility

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Top-center live feedback pill — TYPE_ACCESSIBILITY_OVERLAY, status bar ke
 * theek neeche, screen ke upar beech mein. Sunte samay neeli border ke saath
 * "सुन रहा है..." + live partial text; command result ya error 2.5 second
 * dikhakar apne aap chhup jata hai. Non-clickable; screen off / cleanup par
 * turant chhup jata hai.
 */
class FeedbackPillManager(private val service: VaaniAccessibilityService) {

    private val windowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var pillView: TextView? = null
    private var hideRunnable: Runnable? = null

    /** Sun raha hai — neeli border ke saath, live partial text bhi. */
    fun showListening(partial: String = "") {
        val text = if (partial.isBlank()) {
            "सुन रहा है..."
        } else {
            "सुन रहा है... $partial"
        }
        show(text, listening = true, autoHideMs = 0)
    }

    /** Command result ya error — 2.5 second dikhakar apne aap chhup jao. */
    fun showMessage(text: String, autoHideMs: Long = 2500) {
        show(text, listening = false, autoHideMs = autoHideMs)
    }

    fun hide() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        pillView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                // Pehle se hata ho to ignore karo.
            }
        }
        pillView = null
    }

    fun isShowing(): Boolean = pillView != null

    private fun show(text: String, listening: Boolean, autoHideMs: Long) {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        val view = pillView ?: createPillView().also { pillView = it }
        view.text = text
        view.background = pillBackground(listening)
        if (view.parent == null) {
            try {
                windowManager.addView(view, pillParams())
            } catch (e: Exception) {
                pillView = null
                return
            }
        }
        if (autoHideMs > 0) {
            val runnable = Runnable { hide() }
            hideRunnable = runnable
            handler.postDelayed(runnable, autoHideMs)
        }
    }

    private fun createPillView(): TextView {
        return TextView(service).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            maxWidth = (service.resources.displayMetrics.widthPixels * 0.92f).roundToInt()
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    private fun pillBackground(listening: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f
            setColor(Color.parseColor("#CC000000"))
            if (listening) {
                setStroke(dp(2), Color.parseColor("#448AFF"))
            }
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
            y = statusBarHeight() + dp(8)
        }
    }

    private fun statusBarHeight(): Int {
        val resId = service.resources.getIdentifier(
            "status_bar_height", "dimen", "android"
        )
        return if (resId > 0) service.resources.getDimensionPixelSize(resId) else 0
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            service.resources.displayMetrics
        ).roundToInt()
    }
}
