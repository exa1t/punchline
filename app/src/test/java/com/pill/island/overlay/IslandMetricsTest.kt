package com.pill.island.overlay

import androidx.compose.ui.unit.IntSize
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandState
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
        // Right after the clock (ends at 160) and right before the battery (starts at 929).
        assertTrue(metrics.centerX - note.width / 2 in 161..170)
        assertTrue(metrics.centerX + note.width / 2 in 905..928)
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
}
