/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

/** Anchored screen corners for the floating mobile video mini-player card. */
enum class PeekVideoMiniCorner {
    TOP_START,
    TOP_END,
    BOTTOM_START,
    BOTTOM_END,
}

fun peekVideoMiniCornerFromStored(value: String): PeekVideoMiniCorner =
    PeekVideoMiniCorner.entries.firstOrNull { it.name == value } ?: PeekVideoMiniCorner.BOTTOM_START

/** Snaps a dragged card center inside the safe bounds to the nearest layout-direction corner. */
fun snapPeekVideoMiniCorner(
    cardCenterX: Float,
    cardCenterY: Float,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float,
    isRtl: Boolean,
): PeekVideoMiniCorner {
    val midX = (minX + maxX) / 2f
    val midY = (minY + maxY) / 2f
    val isTop = cardCenterY < midY
    val isLeft = cardCenterX < midX
    val isStart = if (isRtl) !isLeft else isLeft
    return when {
        isTop && isStart -> PeekVideoMiniCorner.TOP_START
        isTop && !isStart -> PeekVideoMiniCorner.TOP_END
        !isTop && isStart -> PeekVideoMiniCorner.BOTTOM_START
        else -> PeekVideoMiniCorner.BOTTOM_END
    }
}
