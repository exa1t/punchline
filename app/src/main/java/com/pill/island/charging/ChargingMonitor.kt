package com.pill.island.charging

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.pill.island.R
import com.pill.island.island.IslandCharge
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandStateManager
import kotlinx.coroutines.awaitCancellation
import kotlin.math.ceil

/**
 * Shows charging. Battery updates arrive often, so they are only listened to while the phone is
 * plugged in.
 */
class ChargingMonitor(context: Context, private val island: IslandStateManager) {
    private val context = context.applicationContext
    private val battery = context.getSystemService(BatteryManager::class.java)
    private var shown: Triple<Int, Boolean, Int>? = null
    private var listening = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = update(intent)
    }
    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_CONNECTED) listen() else stopListening()
        }
    }

    /** Runs until cancelled. */
    suspend fun run(): Nothing {
        register(
            powerReceiver,
            IntentFilter(Intent.ACTION_POWER_CONNECTED)
                .apply { addAction(Intent.ACTION_POWER_DISCONNECTED) },
        )
        try {
            val now = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if ((now?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0) listen()
            awaitCancellation()
        } finally {
            context.unregisterReceiver(powerReceiver)
            stopListening()
        }
    }

    private fun listen() {
        if (listening) return
        listening = true
        // The system answers at once with the current state.
        register(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun stopListening() {
        if (listening) context.unregisterReceiver(batteryReceiver)
        listening = false
        hide()
    }

    private fun register(receiver: BroadcastReceiver, filter: IntentFilter) {
        ContextCompat.registerReceiver(
            context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun update(intent: Intent) {
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (level < 0 || scale <= 0 || !charging) {
            hide()
            return
        }
        val percent = level * 100 / scale
        // Phones often keep saying "charging" for a while at 100%.
        val full = status == BatteryManager.BATTERY_STATUS_FULL || percent >= 100
        // -1 when the phone can't estimate it.
        val minutes = if (full) -1 else ceil(battery.computeChargeTimeRemaining() / 60_000.0).toInt()
        val next = Triple(percent, full, minutes)
        if (next == shown) return
        shown = next
        island.post(
            IslandItem(
                key = KEY,
                packageName = context.packageName,
                kind = IslandKind.CHARGING,
                appName = context.getString(
                    if (full) R.string.charging_full else R.string.charging,
                ),
                title = context.getString(R.string.percent, percent),
                text = if (minutes > 0) remaining(minutes) else "",
                charge = IslandCharge(percent, full),
                open = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            ),
        )
    }

    private fun remaining(minutes: Int): String =
        if (minutes < 60) {
            context.resources.getQuantityString(R.plurals.full_in_minutes, minutes, minutes)
        } else {
            context.getString(R.string.full_in_hours, minutes / 60, minutes % 60)
        }

    private fun hide() {
        shown = null
        island.remove(KEY)
    }

    private companion object {
        const val KEY = "charging"
    }
}
