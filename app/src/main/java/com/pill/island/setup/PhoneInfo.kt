package com.pill.island.setup

import android.content.Context
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import com.pill.island.BuildConfig
import com.pill.island.overlay.CameraLocator
import com.pill.island.overlay.PillGeometry
import com.pill.island.settings.PillSettings
import kotlin.math.roundToInt

/**
 * What is needed to work out why the pill looks wrong on a phone: the model, the system version, the
 * screen and the camera. Nothing about the person, their apps or their notifications.
 */
object PhoneInfo {

    fun describe(
        context: Context,
        settings: PillSettings,
        overlayRunning: Boolean,
        listenerConnected: Boolean,
    ): String {
        val display = context.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
        val density = context.resources.displayMetrics.density
        val statusBar = metrics.windowInsets
            .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
        val cutout = display?.cutout
        val outline = RectF().also { cutout?.cutoutPath?.computeBounds(it, true) }
        val hole = CameraLocator.locate(context)
        val width = CameraLocator.screenWidth(context)
        val pill = PillGeometry.bounds(hole, settings.adjustment, density, width)
        val adjustment = settings.adjustment

        return """
            Punchline: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
            Phone: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})
            Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
            System: ${Build.VERSION.INCREMENTAL}
            Screen: ${metrics.bounds.width()}x${metrics.bounds.height()}, ${(density * 160).roundToInt()} dpi, ${display?.refreshRate?.roundToInt()} Hz, text x${context.resources.configuration.fontScale}
            Status bar: $statusBar px
            Cutout boxes: ${cutout?.boundingRects?.joinToString { it.toShortString() } ?: "none"}
            Cutout outline: ${if (outline.isEmpty) "none" else outline.toShortString()}
            Camera used: ${hole.centerX},${hole.centerY} size ${hole.diameter}, detected ${hole.detected}, height known ${hole.heightKnown}
            Pill: ${pill.x},${pill.y} ${pill.width}x${pill.height}
            Adjusted: x ${adjustment.offsetX}, y ${adjustment.offsetY}, width ${adjustment.width ?: "auto"}, height ${adjustment.height ?: "auto"}
            Running: pill $overlayRunning, notifications $listenerConnected
            Kept when clearing apps: ${Xiaomi.isLocked(context) ?: "unknown"}
            Shown: idle ${settings.showWhenIdle}, music ${settings.showMedia}, charging ${settings.showCharging}
        """.trimIndent()
    }
}
