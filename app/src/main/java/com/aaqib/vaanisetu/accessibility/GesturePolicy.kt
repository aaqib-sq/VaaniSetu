package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.ScrollDirection

enum class GestureKind {
    SCROLL,
    SWIPE
}

data class GesturePoints(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float
)

/**
 * Pure-Kotlin gesture coordinate calculator for Scroll vs Swipe (Phase 5 Batch 1).
 *
 * Scroll moves the viewport toward the requested direction (finger drags opposite):
 * - Scroll(DOWN)  -> finger UP    (0.76h -> 0.24h)
 * - Scroll(UP)    -> finger DOWN  (0.26h -> 0.76h)
 * - Scroll(LEFT)  -> finger RIGHT (0.18w -> 0.82w)
 * - Scroll(RIGHT) -> finger LEFT  (0.82w -> 0.18w)
 *
 * Swipe drags the finger directly in the requested direction:
 * - Swipe(DOWN)   -> finger DOWN  (0.26h -> 0.76h)
 * - Swipe(UP)     -> finger UP    (0.76h -> 0.24h)
 * - Swipe(LEFT)   -> finger LEFT  (0.82w -> 0.18w)
 * - Swipe(RIGHT)  -> finger RIGHT (0.18w -> 0.82w)
 */
object GesturePolicy {
    const val GESTURE_DURATION_MS = 260L
    const val ITEM_SWIPE_PADDING_FRAC = 0.15f
    const val MIN_ITEM_SWIPE_PX = 20
    const val LONG_PRESS_HOLD_MARGIN_MS = 150L

    fun computePoints(
        kind: GestureKind,
        direction: ScrollDirection,
        width: Float,
        height: Float
    ): GesturePoints? {
        if (width <= 0f || height <= 0f) return null
        val fingerDir = when (kind) {
            GestureKind.SCROLL -> when (direction) {
                ScrollDirection.DOWN -> ScrollDirection.UP
                ScrollDirection.UP -> ScrollDirection.DOWN
                ScrollDirection.LEFT -> ScrollDirection.RIGHT
                ScrollDirection.RIGHT -> ScrollDirection.LEFT
            }
            GestureKind.SWIPE -> direction
        }
        return when (fingerDir) {
            ScrollDirection.UP -> GesturePoints(width * 0.5f, height * 0.76f, width * 0.5f, height * 0.24f)
            ScrollDirection.DOWN -> GesturePoints(width * 0.5f, height * 0.26f, width * 0.5f, height * 0.76f)
            ScrollDirection.LEFT -> GesturePoints(width * 0.82f, height * 0.5f, width * 0.18f, height * 0.5f)
            ScrollDirection.RIGHT -> GesturePoints(width * 0.18f, height * 0.5f, width * 0.82f, height * 0.5f)
        }
    }

    fun computeItemSwipePoints(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        direction: ScrollDirection
    ): GesturePoints? {
        val w = right - left
        val h = bottom - top
        if (w < MIN_ITEM_SWIPE_PX || h < MIN_ITEM_SWIPE_PX) return null
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        return when (direction) {
            ScrollDirection.LEFT -> {
                val pad = w * ITEM_SWIPE_PADDING_FRAC
                GesturePoints(right - pad, cy, left + pad, cy)
            }
            ScrollDirection.RIGHT -> {
                val pad = w * ITEM_SWIPE_PADDING_FRAC
                GesturePoints(left + pad, cy, right - pad, cy)
            }
            ScrollDirection.UP -> {
                val pad = h * ITEM_SWIPE_PADDING_FRAC
                GesturePoints(cx, bottom - pad, cx, top + pad)
            }
            ScrollDirection.DOWN -> {
                val pad = h * ITEM_SWIPE_PADDING_FRAC
                GesturePoints(cx, top + pad, cx, bottom - pad)
            }
        }
    }
}
