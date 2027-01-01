package com.pill.island.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import com.pill.island.AppCatalog
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind
import com.pill.island.island.IslandMedia
import com.pill.island.island.IslandStateManager
import com.pill.island.notifications.PillNotificationListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Follows whatever is playing. Only listens for changes, so it does nothing between them. */
class MediaMonitor(
    private val context: Context,
    private val island: IslandStateManager,
    private val disabledApps: Set<String>,
) {
    private class Session(val controller: MediaController, val callback: MediaController.Callback)

    /** What was last shown, to skip the many updates that change nothing visible. */
    private data class Shown(
        val token: MediaSession.Token,
        val metadata: MediaMetadata?,
        val playing: Boolean,
        val canSkipBack: Boolean,
        val canSkipForward: Boolean,
        /** Names and icons only. Players change these when a button is switched on or off. */
        val extras: List<Pair<String, Int>>,
    )

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, PillNotificationListener::class.java)
    private val apps = AppCatalog(context)
    private val artworkPixels = (ARTWORK_DP * context.resources.displayMetrics.density).roundToInt()

    private val sessions = LinkedHashMap<MediaSession.Token, Session>()
    private val changes = Channel<Unit>(Channel.CONFLATED)

    private var current: MediaSession.Token? = null
    private var currentKey: String? = null
    private var shown: Shown? = null
    private var artworkFor: MediaMetadata? = null
    private var artwork: ImageBitmap? = null

    /** Runs until cancelled. */
    suspend fun run(): Nothing = coroutineScope {
        val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener {
            track(it.orEmpty())
        }
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, listener)
            track(manager.getActiveSessions(listener))
            launch { changes.receiveAsFlow().collectLatest { refresh() } }
            awaitCancellation()
        } catch (_: SecurityException) {
            // Notification access was revoked a moment ago. The listener is about to disconnect.
            awaitCancellation()
        } finally {
            manager.removeOnActiveSessionsChangedListener(sessionsChanged)
            sessions.values.forEach { it.controller.unregisterCallback(it.callback) }
            hide()
        }
    }

    private fun track(active: List<MediaController>) {
        val tokens = active.map { it.sessionToken }.toSet()
        (sessions.keys - tokens).forEach(::forget)
        for (controller in active) {
            if (controller.sessionToken in sessions || controller.packageName in disabledApps) continue
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = changed()
                override fun onMetadataChanged(metadata: MediaMetadata?) = changed()
                override fun onSessionDestroyed() {
                    forget(controller.sessionToken)
                    changed()
                }
            }
            controller.registerCallback(callback)
            sessions[controller.sessionToken] = Session(controller, callback)
        }
        changed()
    }

    private fun forget(token: MediaSession.Token) {
        sessions.remove(token)?.let { it.controller.unregisterCallback(it.callback) }
    }

    private fun changed() {
        changes.trySend(Unit)
    }

    /** A newer change cancels this, including while it waits to hide something paused. */
    private suspend fun refresh() {
        // Players send a burst of updates when the track changes.
        delay(SETTLE_MILLIS)
        val controller = pick()
        if (controller == null) {
            hide()
            return
        }
        val phase = phaseOf(controller.playbackState?.state)
        if (phase == Phase.STOPPED) {
            // Some players stop for a moment between two tracks.
            delay(STOPPED_MILLIS)
            hide()
            return
        }
        show(controller, phase == Phase.PLAYING)
        if (phase == Phase.PAUSED) {
            delay(PAUSED_MILLIS)
            hide()
        }
    }

    /** Whatever is playing, otherwise what was playing last. Never something paused from before. */
    private fun pick(): MediaController? {
        val controllers = sessions.values.map { it.controller }
        val playing = controllers.filter { phaseOf(it.playbackState?.state) == Phase.PLAYING }
        return playing.find { it.sessionToken == current }
            ?: playing.firstOrNull()
            ?: controllers.find { it.sessionToken == current }
    }

    private suspend fun show(controller: MediaController, playing: Boolean) {
        val metadata = controller.metadata
        val state = controller.playbackState
        val actions = state?.actions ?: 0
        val extras = state?.customActions.orEmpty().take(MAX_EXTRAS)
        val next = Shown(
            token = controller.sessionToken,
            metadata = metadata,
            playing = playing,
            canSkipBack = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canSkipForward = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            extras = extras.map { it.name.toString() to it.icon },
        )
        if (next == shown) return

        val (app, image, buttons) = withContext(Dispatchers.Default) {
            Triple(
                apps.find(controller.packageName),
                artwork(metadata),
                extras.mapNotNull { controller.button(it) },
            )
        }
        val key = "media:${controller.packageName}"
        if (currentKey != null && currentKey != key) hide()
        current = controller.sessionToken
        currentKey = key
        shown = next
        island.post(
            IslandItem(
                key = key,
                packageName = controller.packageName,
                kind = IslandKind.MEDIA,
                appName = app.name,
                icon = app.icon,
                title = metadata.string(
                    MediaMetadata.METADATA_KEY_DISPLAY_TITLE,
                    MediaMetadata.METADATA_KEY_TITLE,
                ),
                text = metadata.string(
                    MediaMetadata.METADATA_KEY_ARTIST,
                    MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                    MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                ),
                media = IslandMedia(
                    artwork = image,
                    playing = playing,
                    canSkipBack = next.canSkipBack,
                    canSkipForward = next.canSkipForward,
                    isMusic = controller.playbackInfo.audioAttributes?.contentType ==
                        AudioAttributes.CONTENT_TYPE_MUSIC,
                    extras = buttons,
                ) { command -> controller.perform(command) },
                open = controller.sessionActivity,
            ),
        )
    }

    private fun hide() {
        currentKey?.let(island::remove)
        currentKey = null
        current = null
        shown = null
        artworkFor = null
        artwork = null
    }

    private fun MediaController.button(action: PlaybackState.CustomAction): IslandMedia.Extra? {
        val icon = apps.glyph(packageName, action.icon) ?: return null
        return IslandMedia.Extra(action.name.toString(), icon) {
            transportControls.sendCustomAction(action, action.extras)
        }
    }

    private fun MediaController.perform(command: IslandMedia.Command) {
        when (command) {
            IslandMedia.Command.PREVIOUS -> transportControls.skipToPrevious()
            IslandMedia.Command.NEXT -> transportControls.skipToNext()
            IslandMedia.Command.PLAY_PAUSE ->
                if (phaseOf(playbackState?.state) == Phase.PLAYING) transportControls.pause()
                else transportControls.play()
        }
    }

    private fun MediaMetadata?.string(vararg keys: String): String =
        keys.firstNotNullOfOrNull { key -> this?.getText(key)?.toString()?.trim()?.ifEmpty { null } }
            ?.take(MAX_TEXT).orEmpty()

    /** Scaled down once per track. Web addresses are skipped, since Pill has no internet access. */
    private fun artwork(metadata: MediaMetadata?): ImageBitmap? {
        if (metadata == null) return null
        if (metadata === artworkFor) return artwork
        val source = ARTWORK_KEYS.firstNotNullOfOrNull { metadata.getBitmap(it) }
        artworkFor = metadata
        artwork = source?.fit(artworkPixels)?.asImageBitmap()
        return artwork
    }

    private fun Bitmap.fit(pixels: Int): Bitmap {
        val ratio = pixels.toFloat() / minOf(width, height)
        if (ratio >= 1f) return this
        return scale(max(1, (width * ratio).roundToInt()), max(1, (height * ratio).roundToInt()))
    }

    private companion object {
        const val ARTWORK_DP = 64
        const val MAX_TEXT = 120
        const val MAX_EXTRAS = 5
        const val SETTLE_MILLIS = 80L
        const val STOPPED_MILLIS = 2_000L
        const val PAUSED_MILLIS = 30_000L
        val ARTWORK_KEYS = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART,
            MediaMetadata.METADATA_KEY_ART,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON,
        )
    }
}

enum class Phase { PLAYING, PAUSED, STOPPED }

/** Loading and skipping count as playing, so the pill doesn't flicker between tracks. */
fun phaseOf(playbackState: Int?): Phase = when (playbackState) {
    PlaybackState.STATE_PLAYING,
    PlaybackState.STATE_BUFFERING,
    PlaybackState.STATE_CONNECTING,
    PlaybackState.STATE_FAST_FORWARDING,
    PlaybackState.STATE_REWINDING,
    PlaybackState.STATE_SKIPPING_TO_NEXT,
    PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
    PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
    -> Phase.PLAYING
    PlaybackState.STATE_PAUSED -> Phase.PAUSED
    else -> Phase.STOPPED
}
