package com.pill.island.overlay

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager

object CameraLocator {

    /** The short side of the screen, which is its width in portrait. */
    fun screenWidth(context: Context): Int {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return minOf(bounds.width(), bounds.height())
    }

    /** Only meaningful in portrait, which is the only orientation the pill is shown in. */
    fun locate(context: Context): CameraHole {
        val display = context.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics

        val statusBar = metrics.windowInsets
            .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top

        val box = display?.cutout?.let { cutout ->
            // The path is the real outline of the hole. The bounding box may reach the screen edge.
            val outline = RectF()
            cutout.cutoutPath?.computeBounds(outline, true)
            if (outline.isEmpty) {
                cutout.boundingRectTop
            } else {
                Rect().also { outline.roundOut(it) }
            }
        }
        if (box != null && !box.isEmpty && box.top < metrics.bounds.height() / 4) {
            return PillGeometry.holeFromCutout(box.left, box.top, box.right, box.bottom, statusBar)
        }

        return PillGeometry.fallbackHole(
            screenWidth = metrics.bounds.width(),
            statusBarHeight = statusBar,
            density = context.resources.displayMetrics.density,
        )
    }
}
