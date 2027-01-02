package com.pill.island.overlay

import androidx.compose.ui.unit.IntSize
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandState
import com.pill.island.settings.PillAdjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandMetricsTest {
    private val metrics = IslandMetrics.portrait(
        idle = PillBounds(427, 7, 227, 81),
        cameraDiameter = 56,
        screenWidth = 1080,
        density = 2.75f,
    )
    private val landscape = IslandMetrics.landscape(screenWidth = 2400, density = 2.75f)

    private fun active(kind: IslandKind, expanded: Boolean) =
        IslandState.Active(IslandItem("k", "app", kind), expanded)

    @Test
    fun `sizes grow from idle to compact to expanded and fit the screen`() {
        val idle = metrics.targetSize(IslandState.Idle, 0)!!
        val call = metrics.targetSize(active(IslandKind.CALL, false), 0)!!
        val note = metrics.targetSize(active(IslandKind.NOTIFICATION, false), 0)!!
        val full = metrics.targetSize(active(IslandKind.NOTIFICATION, true), 500)!!
        assertTrue(idle.width < call.width && note.width < full.width)
        // Right after the clock (ends at 160) and right before the battery (starts at 929). The
        // rounded end must still cover the bottom of the Wi-Fi icon, which reaches 912 there.
        val left = metrics.left(note.width)
        assertTrue(left in 161..170)
        assertTrue(left + note.width in 920..928)
        assertEquals(note, call)
        // 0:10 ends at 130, so the first icon beside it starts around 150.
        val early = metrics.copy(shortClock = true)
            .targetSize(active(IslandKind.NOTIFICATION, false), 0)!!
        assertTrue(metrics.centerX - early.width / 2 in 145..153)
        assertTrue(metrics.centerX + early.width / 2 <= 929)
        assertTrue(full.width < 1080)
        assertEquals(idle.height, note.height)
        assertEquals(500, full.height)
    }

    @Test
    fun `landscape is centred, has no camera gap and doesn't stretch across the screen`() {
        assertEquals(1200, landscape.centerX)
        assertEquals(0, landscape.cameraGap)
        val note = landscape.targetSize(active(IslandKind.NOTIFICATION, false), 0)!!
        val full = landscape.targetSize(active(IslandKind.NOTIFICATION, true), 500)!!
        assertTrue(note.width < full.width)
        assertEquals(1100, full.width)
        assertEquals(landscape.rest, landscape.targetSize(IslandState.Idle, 0))
    }

    @Test
    fun `playing bars stay inside their box`() {
        repeat(4) { bar ->
            repeat(3_000) { step ->
                assertTrue(barLevel(bar, step * 0.066f) in 0.19f..1.01f)
            }
        }
    }

    @Test
    fun `expanding waits until the text is measured`() {
        assertEquals(null, metrics.targetSize(active(IslandKind.NOTIFICATION, true), 0))
    }

    @Test
    fun `the window holds both ends of an animation`() {
        val canvas = metrics.canvas(IntSize(1025, 500), IntSize(227, 81))
        assertTrue(canvas.width > 1025 && canvas.height > 500)
    }

    private fun around(cameraX: Int) = IslandMetrics.portrait(
        idle = PillGeometry.bounds(
            CameraHole(cameraX, 55, 56, detected = true), PillAdjustment(), 2.75f, 1080,
        ),
        cameraDiameter = 56,
        screenWidth = 1080,
        density = 2.75f,
    )

    @Test
    fun `every size stays on screen wherever the camera is`() {
        for (cameraX in 45..1035 step 15) {
            val metrics = around(cameraX)
            val widths = IslandKind.entries.map { metrics.compactWidth(it) } +
                metrics.expandedWidth + metrics.rest.width
            for (width in widths) {
                val left = metrics.left(width)
                assertTrue("$cameraX $width", left >= 0 && left + width <= 1080)
                assertTrue("$cameraX $width", left <= cameraX && cameraX <= left + width)
            }
        }
    }

    @Test
    fun `growing never moves an edge inwards`() {
        for (cameraX in listOf(60, 300, 540, 1020)) {
            val metrics = around(cameraX)
            var previous = metrics.left(metrics.rest.width)..0
            for (width in metrics.rest.width..metrics.expandedWidth) {
                val left = metrics.left(width)
                assertTrue(left <= previous.first && left + width >= previous.last)
                previous = left..left + width
            }
        }
    }

    @Test
    fun `the pill stays put when its window is enlarged around it`() {
        for (cameraX in listOf(60, 540, 1020)) {
            val metrics = around(cameraX)
            val rest = metrics.rest
            val canvas = metrics.canvas(rest, IntSize(metrics.expandedWidth, 500))
            val inCanvas = metrics.windowLeft(canvas.width, isCanvas = true) +
                metrics.offsetInWindow(canvas.width, rest.width)
            assertEquals(metrics.windowLeft(rest.width, isCanvas = false), inCanvas)
            assertEquals(0, metrics.offsetInWindow(rest.width, rest.width))
        }
    }

    @Test
    fun `content is split by a central camera and moves beside a corner one`() {
        val width = metrics.compactWidth(IslandKind.NOTIFICATION)
        val middle = metrics.topRow(width)
        assertEquals(metrics.cameraGap, middle.gap)
        assertEquals(metrics.centerX - metrics.cameraGap / 2, metrics.left(width) + middle.leading)
        val leftCorner = around(60).run { topRow(compactWidth(IslandKind.NOTIFICATION)) }
        assertTrue(leftCorner.gap == 0 && leftCorner.start > 0 && leftCorner.end == 0)
        val rightCorner = around(1020).run { topRow(compactWidth(IslandKind.NOTIFICATION)) }
        assertTrue(rightCorner.gap == 0 && rightCorner.end > 0 && rightCorner.start == 0)
    }
}
