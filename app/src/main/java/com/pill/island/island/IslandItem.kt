package com.pill.island.island

import android.app.PendingIntent
import androidx.compose.ui.graphics.ImageBitmap

/** In order of priority, highest first. */
enum class IslandKind { CALL, NOTIFICATION, TIMER, MEDIA, CHARGING }

/**
 * Something the pill can show. Deliberately not a data class: the default toString() can't leak
 * notification text into a log. Nothing here is ever written to disk.
 */
class IslandItem(
    val key: String,
    val packageName: String,
    val kind: IslandKind,
    val appName: String = "",
    val icon: ImageBitmap? = null,
    val title: String = "",
    val text: String = "",
    val clock: IslandClock? = null,
    val media: IslandMedia? = null,
    val charge: IslandCharge? = null,
    val open: PendingIntent? = null,
    /** The notification leaves the shade when it is opened. */
    val clearsWhenOpened: Boolean = false,
    val actions: List<IslandAction> = emptyList(),
)

/** A running time: counts down to [time] or up from it, in wall-clock milliseconds. */
class IslandClock(val time: Long, val countsDown: Boolean)

class IslandAction(val label: String, val intent: PendingIntent, val style: Style) {
    enum class Style { NORMAL, ACCEPT, REJECT }
}

class IslandMedia(
    val artwork: ImageBitmap?,
    val playing: Boolean,
    val canSkipBack: Boolean,
    val canSkipForward: Boolean,
    /** True when the app says this is music, as opposed to a video or something unstated. */
    val isMusic: Boolean,
    /** The player's own buttons, such as like, shuffle or repeat. */
    val extras: List<Extra> = emptyList(),
    private val onCommand: (Command) -> Unit = {},
) {
    enum class Command { PLAY_PAUSE, PREVIOUS, NEXT }

    class Extra(val label: String, val icon: ImageBitmap, val run: () -> Unit)

    fun send(command: Command) = onCommand(command)
}

class IslandCharge(val percent: Int, val full: Boolean)

sealed interface IslandState {
    data object Idle : IslandState
    data class Active(val item: IslandItem, val expanded: Boolean) : IslandState
}
