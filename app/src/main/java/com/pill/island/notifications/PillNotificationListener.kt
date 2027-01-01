package com.pill.island.notifications

import android.app.NotificationManager
import android.content.ComponentName
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pill.island.ServiceStatus
import com.pill.island.island.IslandKind
import com.pill.island.islandState
import com.pill.island.media.MediaMonitor
import com.pill.island.pillSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Passes notifications worth showing to the pill. Text stays in memory and is never logged. */
class PillNotificationListener : NotificationListenerService() {

    private sealed interface Event {
        class Show(val sbn: StatusBarNotification, val kind: IslandKind, val quiet: Boolean) : Event
        class Remove(val key: String) : Event
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** One queue, so a removal can't overtake the notification whose icon is still loading. */
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val duplicates = DuplicateFilter()
    private val ranking = Ranking()
    private val reader by lazy { NotificationReader(this) }
    private var settingsJob: Job? = null
    private var disabledApps = emptySet<String>()

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (event in events) handle(event)
        }
    }

    override fun onListenerConnected() {
        ServiceStatus.listenerConnected.value = true
        islandState.clearNotification = ::cancelNotification
        settingsJob?.cancel()
        settingsJob = scope.launch {
            launch {
                pillSettings.settings.map { it.disabledApps }.distinctUntilChanged().collect {
                    disabledApps = it
                    syncRunning()
                }
            }
            pillSettings.settings.map { it.showMedia to it.disabledApps }.distinctUntilChanged()
                .collectLatest { (on, disabled) ->
                    if (on) MediaMonitor(this@PillNotificationListener, islandState, disabled).run()
                }
        }
    }

    /**
     * Picks up calls and timers that are already running and drops those of apps that were turned
     * off. Other notifications that are already in the shade are not replayed.
     */
    private fun syncRunning() {
        val active = try {
            activeNotifications.orEmpty()
        } catch (_: SecurityException) {
            // Access was revoked a moment ago.
            return
        }
        for (sbn in active) {
            val kind = kindOf(sbn)
            if (kind == IslandKind.CALL || kind == IslandKind.TIMER) {
                events.trySend(Event.Show(sbn, kind, quiet = false))
            } else if (kind == null) {
                events.trySend(Event.Remove(sbn.key))
            } else {
                duplicates.check(sbn.key, reader.contentHash(sbn), SystemClock.elapsedRealtime())
            }
        }
    }

    /** Null for anything the pill ignores, including a notification too broken to read. */
    private fun kindOf(sbn: StatusBarNotification): IslandKind? {
        if (sbn.packageName in disabledApps) return null
        return try {
            classify(reader.traits(sbn))
        } catch (_: RuntimeException) {
            // Other apps control this data, and a malformed one must not take the pill down.
            null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val kind = kindOf(sbn)
        if (kind == null) {
            // It may have been a call or timer until this update.
            events.trySend(Event.Remove(sbn.key))
            return
        }
        if (kind != IslandKind.NOTIFICATION) {
            events.trySend(Event.Show(sbn, kind, quiet = false))
            return
        }
        // Respect Do Not Disturb and channels the user set to minimal.
        if (rankingMap.getRanking(sbn.key, ranking) &&
            (!ranking.matchesInterruptionFilter() ||
                ranking.importance <= NotificationManager.IMPORTANCE_MIN)
        ) {
            return
        }
        val result =
            duplicates.check(sbn.key, reader.contentHash(sbn), SystemClock.elapsedRealtime())
        if (result == DuplicateFilter.Result.DUPLICATE) return
        val quiet = result == DuplicateFilter.Result.CHANGED && reader.isQuietUpdate(sbn)
        events.trySend(Event.Show(sbn, kind, quiet))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        duplicates.forget(sbn.key)
        events.trySend(Event.Remove(sbn.key))
    }

    override fun onListenerDisconnected() {
        disconnect()
        // Ignored by the system if the user has revoked access.
        requestRebind(ComponentName(this, PillNotificationListener::class.java))
    }

    override fun onDestroy() {
        disconnect()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun handle(event: Event) {
        when (event) {
            is Event.Remove -> islandState.remove(event.key)
            is Event.Show -> {
                val item = withContext(Dispatchers.Default) {
                    try {
                        reader.read(event.sbn, event.kind)
                    } catch (_: RuntimeException) {
                        null
                    }
                }
                when {
                    item == null -> islandState.remove(event.sbn.key)
                    event.quiet -> islandState.update(item)
                    else -> islandState.post(item)
                }
            }
        }
    }

    private fun disconnect() {
        ServiceStatus.listenerConnected.value = false
        settingsJob?.cancel()
        islandState.clearNotification = null
        islandState.clearNotificationAccess()
    }
}
