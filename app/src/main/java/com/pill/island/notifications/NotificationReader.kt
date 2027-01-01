package com.pill.island.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.res.Resources
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.pill.island.AppCatalog
import com.pill.island.R
import com.pill.island.island.IslandAction
import com.pill.island.island.IslandClock
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandKind

/** Turns system notifications into pill items. */
class NotificationReader(private val context: Context) {
    private val apps = AppCatalog(context)
    private val redactedText = systemRedactedText()

    fun traits(sbn: StatusBarNotification): NotificationTraits {
        val notification = sbn.notification
        val extras = notification.extras
        return NotificationTraits(
            ongoing = sbn.isOngoing ||
                notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            groupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            callCategory = notification.category == Notification.CATEGORY_CALL,
            callStyle = extras.getString(Notification.EXTRA_TEMPLATE) == CALL_STYLE,
            fullScreen = notification.fullScreenIntent != null,
            media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
                notification.category == Notification.CATEGORY_TRANSPORT,
            stopwatchCategory = notification.category == Notification.CATEGORY_STOPWATCH,
            countsDown = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
                extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
            fromClockApp = sbn.packageName in CLOCK_APPS,
            hasText = title(extras).isNotEmpty() || text(extras).isNotEmpty(),
        )
    }

    /** Identifies the content for duplicate checks without keeping it. */
    fun contentHash(sbn: StatusBarNotification): Int {
        val extras = sbn.notification.extras
        return arrayOf(sbn.packageName, title(extras), text(extras)).contentHashCode()
    }

    /** An update that isn't worth popping up again for. */
    fun isQuietUpdate(sbn: StatusBarNotification): Boolean =
        sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 ||
            sbn.notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0

    /** Loads the app's icon, so call this off the main thread. */
    fun read(sbn: StatusBarNotification, kind: IslandKind): IslandItem {
        val notification = sbn.notification
        val extras = notification.extras
        val app = apps.find(sbn.packageName, notification.smallIcon)
        val text = text(extras)
        // Android 15 replaces one-time codes and similar before listeners see them.
        val redacted = redactedText != null && text == redactedText
        return IslandItem(
            key = sbn.key,
            packageName = sbn.packageName,
            kind = kind,
            appName = app.name,
            icon = app.icon,
            title = if (redacted) app.name else title(extras),
            text = if (redacted) context.getString(R.string.hidden_by_android) else text,
            clock = clock(notification),
            open = notification.contentIntent,
            clearsWhenOpened = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            actions = actions(notification),
        )
    }

    private fun title(extras: Bundle): String =
        (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)).clean(MAX_TITLE)

    private fun text(extras: Bundle): String =
        (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)).clean(MAX_TEXT)

    private fun CharSequence?.clean(limit: Int) = this?.take(limit)?.toString()?.trim().orEmpty()

    private fun clock(notification: Notification): IslandClock? {
        val extras = notification.extras
        if (!extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || notification.`when` <= 0) {
            return null
        }
        return IslandClock(
            time = notification.`when`,
            countsDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
        )
    }

    private fun actions(notification: Notification): List<IslandAction> {
        val extras = notification.extras
        fun system(key: String, label: Int, style: IslandAction.Style) =
            extras.getParcelable(key, PendingIntent::class.java)
                ?.let { IslandAction(context.getString(label), it, style) }

        val call = listOfNotNull(
            system(Notification.EXTRA_DECLINE_INTENT, R.string.call_decline, IslandAction.Style.REJECT),
            system(Notification.EXTRA_HANG_UP_INTENT, R.string.call_hang_up, IslandAction.Style.REJECT),
            system(Notification.EXTRA_ANSWER_INTENT, R.string.call_answer, IslandAction.Style.ACCEPT),
        )
        val own = notification.actions.orEmpty()
            // The pill can't take keyboard focus, so a typed reply has to happen in the app.
            .filter { action -> action.remoteInputs.isNullOrEmpty() }
            .mapNotNull { action ->
                val label = action.title.clean(MAX_TITLE)
                val intent = action.actionIntent
                if (label.isEmpty() || intent == null) {
                    null
                } else {
                    IslandAction(label, intent, IslandAction.Style.NORMAL)
                }
            }
        return (call + own).distinctBy { it.intent }.take(MAX_ACTIONS)
    }

    /** The system's own wording, which is the only public sign that text was hidden. */
    @SuppressLint("DiscouragedApi")
    private fun systemRedactedText(): String? {
        val resources = Resources.getSystem()
        val id = resources.getIdentifier("redacted_notification_message", "string", "android")
        return if (id == 0) null else resources.getString(id)
    }

    private companion object {
        const val CALL_STYLE = "android.app.Notification\$CallStyle"
        const val MAX_TITLE = 80
        const val MAX_TEXT = 400
        const val MAX_ACTIONS = 3
        val CLOCK_APPS = setOf("com.android.deskclock", "com.google.android.deskclock")
    }
}
