package com.pill.island.island

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Decides the one thing the pill shows. Priority: calls, then a new notification, then timers,
 * media, charging, and finally idle. Main thread only.
 */
class IslandStateManager(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<IslandState>(IslandState.Idle)
    val state: StateFlow<IslandState> = _state.asStateFlow()

    /** How long a new notification stays before the pill collapses. */
    var timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS

    /** Set while notification access is connected. Removes a notification from the shade. */
    var clearNotification: ((key: String) -> Unit)? = null

    /** Everything that stays until it ends, newest last. */
    private val lasting = LASTING_KINDS.associateWith { LinkedHashMap<String, IslandItem>() }

    /** Lasting items that were swiped away. They stay hidden until they end. */
    private val dismissed = HashSet<String>()

    private var notification: IslandItem? = null

    /** Arrived while something else was expanded, so it waits instead of replacing it. */
    private var waiting: IslandItem? = null
    private var expandedKey: String? = null
    private var timeout: Job? = null

    /** False on the lock screen. Notifications arriving then are not kept for later. */
    private var canShow = true
    private var landscape = false
    private var positioning = false

    /** Adds something new, or replaces a lasting item that changed. */
    fun post(item: IslandItem) {
        // A call that ends can come back as an ordinary notification under the same key.
        lasting.forEach { (kind, items) -> if (kind != item.kind) items.remove(item.key) }
        val items = lasting[item.kind]
        when {
            items != null -> {
                items[item.key] = item
                if (item.kind == IslandKind.CALL && item.key !in dismissed) clearNotifications()
            }
            !canShow || shown(IslandKind.CALL) != null -> Unit
            expandedKey != null && expandedKey != item.key -> waiting = item
            else -> {
                notification = item
                restartTimeout()
            }
        }
        publish()
    }

    /** Refreshes a notification that is already in the pill, without bringing a closed one back. */
    fun update(item: IslandItem) {
        if (notification?.key == item.key) notification = item
        if (waiting?.key == item.key) waiting = item
        publish()
    }

    fun remove(key: String) {
        lasting.values.forEach { it.remove(key) }
        dismissed.remove(key)
        if (waiting?.key == key) waiting = null
        if (notification?.key == key) advance()
        publish()
    }

    fun expand() {
        val item = (_state.value as? IslandState.Active)?.item ?: return
        expandedKey = item.key
        timeout?.cancel()
        publish()
    }

    /** A tap outside the expanded pill. */
    fun collapse() {
        if (expandedKey == null) return
        if (notification?.key == expandedKey) advance()
        expandedKey = null
        publish()
    }

    /** A swipe. An expanded lasting item goes back to its small form first. */
    fun dismiss() {
        val shown = _state.value as? IslandState.Active ?: return
        when {
            shown.item.kind == IslandKind.NOTIFICATION -> advance()
            !shown.expanded -> dismissed += shown.item.key
        }
        expandedKey = null
        publish()
    }

    /** The item or one of its buttons was used. */
    fun used(item: IslandItem) {
        if (notification?.key == item.key) advance()
        expandedKey = null
        publish()
    }

    fun setCanShow(value: Boolean) {
        canShow = value
        if (!value) {
            clearNotifications()
            expandedKey = null
            publish()
        }
    }

    fun setLandscape(value: Boolean) {
        landscape = value
        publish()
    }

    /** While the user lines the pill up with the camera, the idle pill has to be visible. */
    fun setPositioning(value: Boolean) {
        positioning = value
        publish()
    }

    /** Notification access was lost, so nothing that depends on it can be trusted to end. */
    fun clearNotificationAccess() {
        lasting.filterKeys { it != IslandKind.CHARGING }.values.forEach { items ->
            dismissed.removeAll(items.keys)
            items.clear()
        }
        clearNotifications()
        publish()
    }

    private fun shown(kind: IslandKind): IslandItem? = lasting[kind]?.values?.lastOrNull {
        it.key !in dismissed &&
            (!landscape || it.fitsLandscape()) &&
            (!positioning || kind == IslandKind.CALL)
    }

    /** Landscape usually means a video or game, so the less urgent things keep out of the way. */
    private fun IslandItem.fitsLandscape() = when (kind) {
        IslandKind.CHARGING -> false
        IslandKind.MEDIA -> media?.isMusic == true
        else -> true
    }

    private fun clearNotifications() {
        timeout?.cancel()
        notification = null
        waiting = null
    }

    private fun advance() {
        timeout?.cancel()
        if (expandedKey == notification?.key) expandedKey = null
        notification = waiting
        waiting = null
        if (notification != null) restartTimeout()
    }

    private fun restartTimeout() {
        timeout?.cancel()
        if (expandedKey != null && expandedKey == notification?.key) return
        timeout = scope.launch {
            delay(timeoutMillis)
            advance()
            publish()
        }
    }

    private fun publish() {
        val top = shown(IslandKind.CALL)
            ?: notification
            ?: shown(IslandKind.TIMER)
            ?: shown(IslandKind.MEDIA)
            ?: shown(IslandKind.CHARGING)
        if (top?.key != expandedKey) expandedKey = null
        if (expandedKey == null && notification == null && waiting != null) {
            advance()
            return publish()
        }
        _state.value =
            if (top == null) IslandState.Idle else IslandState.Active(top, expandedKey != null)
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 5_000L
        private val LASTING_KINDS = IslandKind.entries - IslandKind.NOTIFICATION
    }
}
