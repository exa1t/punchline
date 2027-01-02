package com.pill.island.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Manual corrections, in physical pixels because they describe where a piece of hardware is.
 * A null size means "work it out from the camera".
 */
data class PillAdjustment(
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val width: Int? = null,
    val height: Int? = null,
)

data class PillSettings(
    val adjustment: PillAdjustment = PillAdjustment(),
    val showWhenIdle: Boolean = true,
    val timeoutSeconds: Int = 5,
    val showMedia: Boolean = true,
    /** Redraws the music bars more often, for phones with power to spare. */
    val smoothBars: Boolean = false,
    val showCharging: Boolean = true,
    /** Apps whose notifications, calls, timers and music the pill ignores. */
    val disabledApps: Set<String> = emptySet(),
    val autostartConfirmed: Boolean = false,
    val batteryConfirmed: Boolean = false,
    val lockConfirmed: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    /** The newest slider values, kept in memory so a drag doesn't write to disk on every step. */
    private val liveAdjustment = MutableStateFlow<PillAdjustment?>(null)

    /** True while the position screen is open: the pill is shown in colour, even if hidden when idle. */
    val calibrating = MutableStateFlow(false)

    val settings: Flow<PillSettings> = combine(
        store.data.map { prefs ->
            PillSettings(
                adjustment = PillAdjustment(
                    offsetX = prefs[OFFSET_X] ?: 0,
                    offsetY = prefs[OFFSET_Y] ?: 0,
                    width = prefs[WIDTH],
                    height = prefs[HEIGHT],
                ),
                showWhenIdle = prefs[SHOW_WHEN_IDLE] ?: true,
                timeoutSeconds = prefs[TIMEOUT_SECONDS] ?: 5,
                showMedia = prefs[SHOW_MEDIA] ?: true,
                smoothBars = prefs[SMOOTH_BARS] ?: false,
                showCharging = prefs[SHOW_CHARGING] ?: true,
                disabledApps = prefs[DISABLED_APPS].orEmpty(),
                autostartConfirmed = prefs[AUTOSTART_CONFIRMED] ?: false,
                batteryConfirmed = prefs[BATTERY_CONFIRMED] ?: false,
                lockConfirmed = prefs[LOCK_CONFIRMED] ?: false,
            )
        },
        liveAdjustment,
    ) { saved, live ->
        if (live == null) saved else saved.copy(adjustment = live)
    }.distinctUntilChanged()

    fun previewAdjustment(adjustment: PillAdjustment) {
        liveAdjustment.value = adjustment
    }

    suspend fun saveAdjustment(adjustment: PillAdjustment) {
        liveAdjustment.value = adjustment
        store.edit { prefs ->
            prefs[OFFSET_X] = adjustment.offsetX
            prefs[OFFSET_Y] = adjustment.offsetY
            if (adjustment.width == null) prefs.remove(WIDTH) else prefs[WIDTH] = adjustment.width
            if (adjustment.height == null) prefs.remove(HEIGHT) else prefs[HEIGHT] = adjustment.height
        }
    }

    suspend fun setShowWhenIdle(value: Boolean) {
        store.edit { it[SHOW_WHEN_IDLE] = value }
    }

    suspend fun setAppEnabled(packageName: String, enabled: Boolean) {
        store.edit { prefs ->
            val disabled = prefs[DISABLED_APPS].orEmpty()
            prefs[DISABLED_APPS] = if (enabled) disabled - packageName else disabled + packageName
        }
    }

    suspend fun setShowMedia(value: Boolean) {
        store.edit { it[SHOW_MEDIA] = value }
    }

    suspend fun setSmoothBars(value: Boolean) {
        store.edit { it[SMOOTH_BARS] = value }
    }

    suspend fun setShowCharging(value: Boolean) {
        store.edit { it[SHOW_CHARGING] = value }
    }

    suspend fun setTimeoutSeconds(value: Int) {
        store.edit { it[TIMEOUT_SECONDS] = value }
    }

    suspend fun setAutostartConfirmed(value: Boolean) {
        store.edit { it[AUTOSTART_CONFIRMED] = value }
    }

    suspend fun setBatteryConfirmed(value: Boolean) {
        store.edit { it[BATTERY_CONFIRMED] = value }
    }

    suspend fun setLockConfirmed(value: Boolean) {
        store.edit { it[LOCK_CONFIRMED] = value }
    }

    private companion object {
        val OFFSET_X = intPreferencesKey("offset_x")
        val OFFSET_Y = intPreferencesKey("offset_y")
        val WIDTH = intPreferencesKey("width")
        val HEIGHT = intPreferencesKey("height")
        val SHOW_WHEN_IDLE = booleanPreferencesKey("show_when_idle")
        val DISABLED_APPS = stringSetPreferencesKey("disabled_apps")
        val SHOW_MEDIA = booleanPreferencesKey("show_media")
        val SMOOTH_BARS = booleanPreferencesKey("smooth_bars")
        val SHOW_CHARGING = booleanPreferencesKey("show_charging")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val AUTOSTART_CONFIRMED = booleanPreferencesKey("autostart_confirmed")
        val LOCK_CONFIRMED = booleanPreferencesKey("lock_confirmed")
        val BATTERY_CONFIRMED = booleanPreferencesKey("battery_confirmed")
    }
}
