package com.pill.island.overlay

import com.pill.island.settings.PillAdjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillGeometryTest {
    private val density = 2.75f

    @Test
    fun `a true hole outline uses its own centre`() {
        val hole = PillGeometry.holeFromCutout(505, 20, 575, 90, statusBarHeight = 110)
        assertEquals(CameraHole(540, 55, 70, detected = true), hole)
    }

    @Test
    fun `a box reaching the screen edge puts the camera at its rounded bottom`() {
        val hole = PillGeometry.holeFromCutout(505, 0, 575, 90, statusBarHeight = 110)
        assertEquals(540, hole.centerX)
        assertEquals(55, hole.centerY)
        assertEquals(70, hole.diameter)
    }

    @Test
    fun `a wide box at the edge uses its middle`() {
        assertEquals(40, PillGeometry.holeFromCutout(440, 0, 640, 80, 80).centerY)
    }

    @Test
    fun `Redmi Note 12 status bar strip uses the middle of the bar`() {
        val hole = PillGeometry.holeFromCutout(512, 0, 568, 94, statusBarHeight = 94)
        assertEquals(CameraHole(540, 47, 56, detected = true, heightKnown = false), hole)
        assertEquals(PillBounds(427, 7, 227, 81), PillGeometry.bounds(hole, PillAdjustment(), density, 1080))
    }

    @Test
    fun `automatic pill is centred on the camera and covers it`() {
        val hole = CameraHole(540, 55, 70, detected = true)
        val pill = PillGeometry.bounds(hole, PillAdjustment(), density, 1080)
        assertTrue(pill.height > hole.diameter)
        assertEquals(540, pill.x + pill.width / 2)
        assertTrue(kotlin.math.abs(55 - (pill.y + pill.height / 2)) <= 1)
    }

    @Test
    fun `offsets move the pill and resizing keeps its centre`() {
        val hole = CameraHole(540, 55, 70, detected = true)
        val pill = PillGeometry.bounds(hole, PillAdjustment(10, -5, 200, 80), density, 1080)
        assertEquals(PillBounds(450, 10, 200, 80), pill)
        val wider = PillGeometry.bounds(hole, PillAdjustment(10, -5, 300, 80), density, 1080)
        assertEquals(pill.x + pill.width / 2, wider.x + wider.width / 2)
    }

    @Test
    fun `pill is never narrower than it is tall`() {
        val hole = CameraHole(540, 55, 70, detected = true)
        val pill = PillGeometry.bounds(hole, PillAdjustment(width = 60, height = 120), density, 1080)
        assertEquals(120, pill.width)
    }

    @Test
    fun `no cutout falls back to the middle of the status bar`() {
        val hole = PillGeometry.fallbackHole(1080, 96, density)
        assertEquals(540, hole.centerX)
        assertEquals(48, hole.centerY)
        assertFalse(hole.detected)
    }

    @Test
    fun `a corner camera gets a narrower pill that stays on screen and centred on it`() {
        for (x in listOf(70, 1010)) {
            val pill = PillGeometry.bounds(
                CameraHole(x, 55, 70, detected = true), PillAdjustment(), density, 1080,
            )
            assertTrue(pill.x >= 0 && pill.x + pill.width <= 1080)
            assertTrue(kotlin.math.abs(x - (pill.x + pill.width / 2)) <= 1)
        }
    }
}
