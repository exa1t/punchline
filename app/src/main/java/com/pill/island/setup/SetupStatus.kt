package com.pill.island.setup

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import com.pill.island.notifications.PillNotificationListener
import com.pill.island.overlay.PillAccessibilityService

/**
 * What the system says about each permission at the moment it was read. Autostart and HyperOS's
 * battery choice are missing because HyperOS 2 blocks apps from reading them.
 */
data class SetupStatus(
    val notificationAccess: Boolean,
    val accessibility: Boolean,
    val batteryExempt: Boolean,
    /** Kept when recent apps are cleared. Null when HyperOS won't say. */
    val locked: Boolean?,
) {
    companion object {
        fun read(context: Context): SetupStatus = SetupStatus(
            notificationAccess = context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(
                    ComponentName(context, PillNotificationListener::class.java),
                ),
            accessibility = isAccessibilityOn(context),
            batteryExempt = context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName),
            locked = Xiaomi.isLocked(context),
        )

        private fun isAccessibilityOn(context: Context): Boolean {
            val own = ComponentName(context, PillAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}

/** "0", "10" and so on: which Android user Pill is installed for, needed by the adb command. */
internal fun currentUserId(): Int = Process.myUid() / 100_000
