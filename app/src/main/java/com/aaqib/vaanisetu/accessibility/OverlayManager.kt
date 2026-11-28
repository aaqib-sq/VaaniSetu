package com.aaqib.vaanisetu.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Number overlay — TYPE_ACCESSIBILITY_OVERLAY se screen ke clickable
 * nodes par 1, 2, 3... laal gol badge dikhata hai.
 *
 * Overlay sirf AccessibilityService se joda ja sakta hai, isliye yeh
 * class service ke context mein chalti hai. Badge touch nahi lete
 * (FLAG_NOT_TOUCHABLE), sirf dikhane ke liye hain.
 */
class OverlayManager(private val service: AccessibilityService) {

    private val windowManager: WindowManager =
        service.getSystemService(WindowManager::class.java)
    private var container: FrameLayout? = null

    fun isShowing(): Boolean = container != null

    fun showNumbers(nodes: List<AccessibilityNodeInfo>) {
        hideNumbers()
        if (nodes.isEmpty()) return
        val density = service.resources.displayMetrics.density
        val badgeSize = (30 * density).toInt()
        val screenWidth = service.resources.displayMetrics.widthPixels
        val screenHeight = service.resources.displayMetrics.heightPixels

        val frame = FrameLayout(service)
        nodes.forEachIndexed { index, node ->
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() <= 0 || bounds.height() <= 0) return@forEachIndexed

            val badge = TextView(service).apply {
                text = (index + 1).toString()
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#D32F2F"))
                    setStroke((1.5f * density).toInt(), Color.WHITE)
                }
            }
            val params = FrameLayout.LayoutParams(badgeSize, badgeSize).apply {
                // Node ke upar-bayein kone par badge — screen se bahar na jaye.
                leftMargin = bounds.left.coerceIn(0, (screenWidth - badgeSize).coerceAtLeast(0))
                topMargin = bounds.top.coerceIn(0, (screenHeight - badgeSize).coerceAtLeast(0))
            }
            frame.addView(badge, params)
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            windowManager.addView(frame, layoutParams)
            container = frame
        } catch (e: Exception) {
            container = null
        }
    }

    fun hideNumbers() {
        val frame = container ?: return
        container = null
        try {
            windowManager.removeView(frame)
        } catch (e: Exception) {
            // Pehle hi hata diya gaya ho to chup-chaap chhodo.
        }
    }
}
