package com.pill.island.overlay

import com.pill.island.settings.PillAdjustment
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The front camera in portrait, in physical pixels from the top-left of the screen. */
data class CameraHole(
    val centerX: Int,
    val centerY: Int,
    val diameter: Int,
    /** False when the phone reported no cutout and this is only a guess. */
    val detected: Boolean,
    /** False when the phone says where the camera is from side to side, but not how high it sits. */
    val heightKnown: Boolean = detected,
)

data class PillBounds(val x: Int, val y: Int, val width: Int, val height: Int)

object PillGeometry {
    private const val PADDING_DP = 9f
    private const val MIN_HEIGHT_DP = 26f
    private const val MAX_HEIGHT_DP = 36f
    // As wide as fits between the status bar icons on a Redmi Note 12 with two SIMs.
    private const val WIDTH_RATIO = 2.8f
    private const val EDGE_DP = 4f

    /**
     * Many phones describe a round hole as a box reaching up to the screen edge. When the box is
     * taller than it is wide, the camera is the round part at the bottom of it.
     *
     * HyperOS on the Redmi Note 12 goes further and reports a strip exactly as tall as the status
     * bar. That says nothing about height, so the middle of the bar is used.
     */
    fun holeFromCutout(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        statusBarHeight: Int,
    ): CameraHole {
        val width = right - left
        val height = bottom - top
        val diameter = min(width, height)
        val reachesEdge = top <= 0 && height > width
        val isStatusBarStrip = reachesEdge && bottom == statusBarHeight
        val centerY =
            if (reachesEdge && !isStatusBarStrip) bottom - diameter / 2 else (top + bottom) / 2
        return CameraHole(
            centerX = (left + right) / 2,
            centerY = centerY,
            diameter = diameter,
            detected = true,
            heightKnown = !isStatusBarStrip,
        )
    }

    fun fallbackHole(screenWidth: Int, statusBarHeight: Int, density: Float) = CameraHole(
        centerX = screenWidth / 2,
        centerY = statusBarHeight / 2,
        diameter = (MIN_HEIGHT_DP * density / 1.3f).roundToInt(),
        detected = false,
    )

    fun autoHeight(hole: CameraHole, density: Float): Int =
        (hole.diameter + PADDING_DP * density)
            .coerceIn(MIN_HEIGHT_DP * density, MAX_HEIGHT_DP * density)
            .roundToInt()

    /** Narrower beside a screen edge, so a pill around a corner camera stays centred on it. */
    private fun autoWidth(height: Int, centerX: Int, screenWidth: Int, density: Float): Int {
        val toEdge = min(centerX, screenWidth - centerX) - (EDGE_DP * density).roundToInt()
        return min((height * WIDTH_RATIO).roundToInt(), 2 * toEdge)
    }

    fun bounds(
        hole: CameraHole,
        adjustment: PillAdjustment,
        density: Float,
        screenWidth: Int,
    ): PillBounds {
        val height = adjustment.height ?: autoHeight(hole, density)
        val centerX = hole.centerX + adjustment.offsetX
        // Never narrower than tall, so the ends stay round.
        val width = max(
            adjustment.width ?: autoWidth(height, centerX, screenWidth, density),
            height,
        )
        return PillBounds(
            x = centerX - width / 2,
            y = hole.centerY + adjustment.offsetY - height / 2,
            width = width,
            height = height,
        )
    }
}
