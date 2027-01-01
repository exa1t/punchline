package com.pill.island.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent

/**
 * Exists only because an accessibility service may draw above the status bar. It asks for no event
 * types and no window content, so the system never tells it what is on screen.
 */
class PillAccessibilityService : AccessibilityService() {
    private var overlay: OverlayController? = null

    override fun onServiceConnected() {
        overlay?.stop()
        overlay = OverlayController(this).also { it.start() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onConfigurationChanged(newConfig)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    /** Never called, because no event types are requested. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    private fun stopOverlay() {
        overlay?.stop()
        overlay = null
    }
}
