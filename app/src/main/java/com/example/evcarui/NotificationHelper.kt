package com.example.evcarui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.evcarui.settings.SettingsRepository

/**
 * Posts app notifications, respecting the Notifications setting and,
 * on Android 13+, the system notification permission.
 *
 * Future modules (charging complete, reservation reminders...) should send
 * their notifications through [notify] so the setting applies everywhere.
 */
object NotificationHelper {

    const val CHANNEL_VEHICLE_ALERTS = "vehicle_alerts"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_VEHICLE_ALERTS,
            context.getString(R.string.notification_channel_vehicle),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_vehicle_description)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    /** True when the system allows this app to post notifications. */
    fun hasSystemPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    /** True when both the in-app setting and the system permission allow notifications. */
    fun canNotify(context: Context): Boolean =
        SettingsRepository(context).notificationsEnabled && hasSystemPermission(context)

    /** Shows a notification if allowed; silently does nothing otherwise. */
    fun notify(context: Context, id: Int, title: String, message: String) {
        if (!canNotify(context)) return

        val notification = NotificationCompat.Builder(context, CHANNEL_VEHICLE_ALERTS)
            .setSmallIcon(R.drawable.ic_alarm_vector)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and the call; ignore.
        }
    }
}
