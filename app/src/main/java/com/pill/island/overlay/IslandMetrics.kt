package com.pill.island.overlay

import androidx.compose.ui.unit.IntSize
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandState
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Every size and place the pill can have, in pixels. It always keeps its top edge. It grows evenly
 * around the camera until it meets a screen edge, and from there only away from that edge. That way
 * it also works around a camera in a corner.
 */
data class IslandMetrics(
    val landscape: Boolean,
    /** The camera in portrait, the middle of the screen in landscape. */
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
    /** How close to the sides the pill may come. Less than usual if it already rests closer. */
    private val margin: Int
        get() {
            val restLeft = centerX - rest.width / 2
            val restRight = screenWidth - restLeft - rest.width
            return minOf(dp(MARGIN_DP), restLeft, restRight)
        }

    val expandedWidth: Int
        get() = min(screenWidth - 2 * max(margin, 0), dp(MAX_EXPANDED_WIDTH_DP))

    /** Where a pill of this width starts. */
    fun left(width: Int): Int {
        val furthest = max(margin, screenWidth - margin - width)
        return ceil(centerX - width / 2f + nudge(width)).toInt().coerceIn(margin, furthest)
    }

    /**
     * The gap between the clock and the battery isn't quite centred on the camera, so the long pill
     * sits a little to the right. This fades in and out with the width to keep the growth smooth.
     */
    private fun nudge(width: Int): Float {
        if (landscape || shortClock) return 0f
        val small = max(rest.width, dp(SMALL_WIDTH_DP))
        val long = dp(LONG_WIDTH_DP)
        val share = when {
            width <= small || width >= expandedWidth -> 0f
            width <= long -> (width - small).toFloat() / (long - small)
            else -> (expandedWidth - width).toFloat() / (expandedWidth - long)
        }
        return share * NUDGE_DP * density
    }

    /** Where a window of this width starts: around a resting pill, or a canvas around a moving one. */
    fun windowLeft(windowWidth: Int, isCanvas: Boolean): Int =
        if (isCanvas) left(windowWidth - 2 * overshoot) - overshoot else left(windowWidth)

    /**
     * Where a pill of this width starts inside a window of that width. Only a canvas is wider than
     * the pill in it.
     */
    fun offsetInWindow(windowWidth: Int, pillWidth: Int): Int =
        left(pillWidth) - windowLeft(windowWidth, isCanvas = windowWidth > pillWidth)

    /** Splits the top row of a compact or expanded pill around the camera. */
    fun topRow(pillWidth: Int): TopRowLayout {
        if (cameraGap == 0) return TopRowLayout(0, 0, 0)
        val before = centerX - cameraGap / 2 - left(pillWidth)
        val after = pillWidth - before - cameraGap
        val needed = dp(MIN_SIDE_DP)
        return when {
            before < needed -> TopRowLayout(start = before + cameraGap, gap = 0, end = 0)
            after < needed -> TopRowLayout(start = 0, gap = 0, end = after + cameraGap)
            else -> TopRowLayout(0, cameraGap, 0, leading = before)
        }
    }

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
    fun canvas(from: IntSize, to: IntSize): IntSize = IntSize(
        max(from.width, to.width) + 2 * overshoot,
        max(from.height, to.height) + overshoot,
    )

    private val overshoot: Int get() = dp(OVERSHOOT_DP)

    private fun dp(value: Float) = (value * density).roundToInt()

    companion object {
        private const val MARGIN_DP = 10f

        // Room for the app icon. With less than this beside the camera, everything goes on the
        // other side.
        private const val MIN_SIDE_DP = 32f
        private const val MAX_EXPANDED_WIDTH_DP = 400f

        // On a Redmi Note 12 this runs from just after the clock to just before the battery, so it
        // covers whole groups of status bar icons and never cuts one in half.
        private const val LONG_WIDTH_DP = 277f
        private const val NUDGE_DP = 1.5f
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

/**
 * The top row, in pixels. Either the content is split by a [gap] with [leading] before it, or it all
 * sits on one side with [start] or [end] kept clear for the camera.
 */
data class TopRowLayout(val start: Int, val gap: Int, val end: Int, val leading: Int = 0)
