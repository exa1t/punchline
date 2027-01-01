package com.pill.island.overlay

import androidx.compose.ui.unit.IntSize
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Every size the pill can have, in pixels. All of them share one top edge and one centre line, so
 * the pill only ever grows outwards and downwards.
 */
data class IslandMetrics(
    val landscape: Boolean,
    val centerX: Int,
    val top: Int,
    /** Size when idle. In landscape it is a dot, because there the idle pill is hidden. */
    val rest: IntSize,
    val rowHeight: Int,
    /** Kept empty in the middle of the top row for the camera. Zero where there is no camera. */
    val cameraGap: Int,
    val screenWidth: Int,
    val density: Float,
    /** True while the status bar clock has a one-digit hour, which leaves more room beside it. */
    val shortClock: Boolean = false,
) {
    val expandedWidth: Int
        get() = min(screenWidth - dp(2 * EXPANDED_MARGIN_DP), dp(MAX_EXPANDED_WIDTH_DP))

    fun compactWidth(kind: IslandKind): Int {
        val long = if (shortClock) LONG_WIDTH_SHORT_CLOCK_DP else LONG_WIDTH_DP
        val width = when (kind) {
            IslandKind.NOTIFICATION ->
                if (landscape) LANDSCAPE_NOTIFICATION_WIDTH_DP else long
            IslandKind.CALL, IslandKind.TIMER ->
                if (landscape) LANDSCAPE_CLOCK_WIDTH_DP else long
            IslandKind.MEDIA, IslandKind.CHARGING ->
                if (landscape) LANDSCAPE_SMALL_WIDTH_DP else SMALL_WIDTH_DP
        }
        return max(rest.width, dp(width)).coerceAtMost(expandedWidth)
    }

    /** Null while an expanded pill's text hasn't been measured yet. */
    fun targetSize(state: IslandState, expandedHeight: Int): IntSize? = when (state) {
        IslandState.Idle -> rest
        is IslandState.Active -> when {
            !state.expanded -> IntSize(compactWidth(state.item.kind), rowHeight)
            expandedHeight > 0 -> IntSize(expandedWidth, expandedHeight)
            else -> null
        }
    }

    /** Window size that holds both ends of an animation plus the spring's overshoot. */
    fun canvas(from: IntSize, to: IntSize): IntSize {
        val margin = dp(OVERSHOOT_DP)
        return IntSize(max(from.width, to.width) + 2 * margin, max(from.height, to.height) + margin)
    }

    private fun dp(value: Float) = (value * density).roundToInt()

    companion object {
        private const val EXPANDED_MARGIN_DP = 10f
        private const val MAX_EXPANDED_WIDTH_DP = 400f

        // On a Redmi Note 12 this runs from just after the clock to just before the battery, so it
        // covers whole groups of status bar icons and never cuts one in half.
        private const val LONG_WIDTH_DP = 272f
        private const val LONG_WIDTH_SHORT_CLOCK_DP = 282f

        // Fits between those icons without covering any.
        private const val SMALL_WIDTH_DP = 120f
        private const val OVERSHOOT_DP = 16f
        private const val CAMERA_GAP_DP = 12f

        // Narrower, because there is no camera to leave room for.
        private const val LANDSCAPE_NOTIFICATION_WIDTH_DP = 210f
        private const val LANDSCAPE_CLOCK_WIDTH_DP = 120f
        private const val LANDSCAPE_SMALL_WIDTH_DP = 96f
        private const val LANDSCAPE_ROW_HEIGHT_DP = 32f
        private const val LANDSCAPE_TOP_DP = 8f

        /** Around the camera. */
        fun portrait(idle: PillBounds, cameraDiameter: Int, screenWidth: Int, density: Float) =
            IslandMetrics(
                landscape = false,
                centerX = idle.x + idle.width / 2,
                top = idle.y,
                rest = IntSize(idle.width, idle.height),
                rowHeight = idle.height,
                cameraGap = cameraDiameter + (CAMERA_GAP_DP * density).roundToInt(),
                screenWidth = screenWidth,
                density = density,
            )

        /** At the top centre. The camera is on the short side of the screen, out of reach. */
        fun landscape(screenWidth: Int, density: Float) = IslandMetrics(
            landscape = true,
            centerX = screenWidth / 2,
            top = (LANDSCAPE_TOP_DP * density).roundToInt(),
            rest = IntSize(2, 2),
            rowHeight = (LANDSCAPE_ROW_HEIGHT_DP * density).roundToInt(),
            cameraGap = 0,
            screenWidth = screenWidth,
            density = density,
        )
    }
}
