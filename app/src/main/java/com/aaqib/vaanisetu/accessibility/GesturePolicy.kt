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
}
