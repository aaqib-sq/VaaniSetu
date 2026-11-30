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
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Top-center live feedback pill — TYPE_ACCESSIBILITY_OVERLAY, status bar ke
 * theek neeche, screen ke upar beech mein. Pill kabhi screen par chipki
 * nahi rehti: har message 2 second (band hone par 1.5 second) dikhakar
 * upar ki or slide-up animation se chhup jata hai. Sunte samay ice-blue
 * (#8FA8FF) border ke saath "सुन रहा है..." + live partial text. Nayi
 * pill center-out reveal (520ms) se khulti hai; pehle se dikh rahi pill
 * ka text/border seedha update hota hai (zero flicker). Non-clickable;
 * screen off / cleanup par turant (bina animation) chhup jata hai.
 */
class FeedbackPillManager(private val service: VaaniAccessibilityService) {

    private val windowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var pillView: TextView? = null
    private var hideRunnable: Runnable? = null

    /** Pill par abhi kaun sa border hai — baar-baar badalne se flicker hota hai. */
    private var lastListeningState: Boolean? = null

    /** Sun raha hai — ice-blue border ke saath, live partial text bhi (2s timer). */
    fun showListening(partial: String = "") {
        val text = if (partial.isBlank()) {
            "सुन रहा है..."
        } else {
            "सुन रहा है... $partial"
        }
        show(text, listening = true, autoHideMs = 2000)
    }

    /** Mic band hua — 1.5 second dikhakar slide-up se chhup jao. */
    fun showStopped() {
        show("वाणीसेतु सुनना बंद", listening = false, autoHideMs = 1500)
    }

    /** Command result ya error — 2 second dikhakar apne aap chhup jao. */
    fun showMessage(text: String, autoHideMs: Long = 2000) {
        show(text, listening = false, autoHideMs = autoHideMs)
    }

    /** Turant chhupao (bina animation) — screen off / cleanup ke liye. */
    fun hide() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        removeViewNow()
    }

    fun isShowing(): Boolean = pillView != null

    /** Slide-up animation se chhupao — auto-hide ke liye. */
    private fun hideAnimated() {
        val view = pillView ?: return
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        view.animate().cancel()
        view.animate()
            .translationY(-dp(80).toFloat())
            .alpha(0f)
            .setDuration(300)
            .withEndAction { removeViewNow() }
            .start()
    }

    private fun removeViewNow() {
        pillView?.let { view ->
            try {
                view.animate().cancel()
            } catch (e: Exception) {
                // Ignore karo.
            }
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                // Pehle se hata ho to ignore karo.
            }
        }
        pillView = null
        lastListeningState = null
    }

    private fun show(text: String, listening: Boolean, autoHideMs: Long) {
        // Pill switch band ho to kuch mat dikhao.
        if (!VaaniAccessibilityService.isFeedbackPillEnabled(service)) return
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        val existing = pillView
        if (existing != null && existing.parent != null) {
            // Pill pehle se dikh rahi hai — text aur border seedha update
            // karo, hatakar dobara add mat karo (flicker nahi dikhega).
            // Border sirf tab badlo jab sunne ki haalat badli ho — har
            // live shabd par naya drawable lagane se hi jhatka dikhta tha.
            existing.animate().cancel()
            existing.translationY = 0f
            existing.scaleX = 1f
            existing.alpha = 1f
            existing.text = text
            if (lastListeningState != listening) {
                existing.background = pillBackground(listening)
                lastListeningState = listening
            }
        } else {
            val view = createPillView().also { pillView = it }
            view.text = text
            view.background = pillBackground(listening)
            lastListeningState = listening
            try {
                windowManager.addView(view, pillParams())
            } catch (e: Exception) {
                pillView = null
                lastListeningState = null
                return
            }
            // Center-out reveal — pill beech se khulti hui aaye (520ms).
            view.post {
                if (view.parent == null) return@post
                view.pivotX = view.width / 2f
                view.scaleX = 0.30f
                view.alpha = 0f
                view.animate()
                    .scaleX(1f)
                    .alpha(1f)
                    .setDuration(520)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
        if (autoHideMs > 0) {
            val runnable = Runnable { hideAnimated() }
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
                setStroke(dp(2), Color.parseColor("#8FA8FF"))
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
