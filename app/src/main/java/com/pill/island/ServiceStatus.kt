package com.pill.island

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Whether the system is actually running each service right now. A service can be switched on in
 * Settings yet not running, which is what happens when HyperOS kills the app.
 */
object ServiceStatus {
    val overlayRunning = MutableStateFlow(false)
    val listenerConnected = MutableStateFlow(false)
}
