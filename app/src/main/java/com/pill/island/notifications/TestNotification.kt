package com.pill.island.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.annotation.RequiresPermission
import com.pill.island.MainActivity
import com.pill.island.R
import java.util.Date

/** A real notification, so the test covers the whole path from the system to the pill. */
object TestNotification {
    private const val CHANNEL = "test"
    private const val ID = 1

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun send(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.test_channel),
                // Not high, or HyperOS would also show its own banner over the pill.
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val clear = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ClearReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // The time makes each test different, so it isn't dropped as a duplicate.
        val time = DateFormat.format("HH:mm:ss", Date())
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.test_title))
                .setContentText(context.getString(R.string.test_text, time))
                .setStyle(
                    Notification.BigTextStyle()
                        .bigText(context.getString(R.string.test_text, time)),
                )
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        context.getString(R.string.test_clear),
                        clear,
                    ).build(),
                )
                .build(),
        )
    }

    /** Handles the test notification's button. */
    class ClearReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            context.getSystemService(NotificationManager::class.java).cancel(ID)
        }
    }
}
