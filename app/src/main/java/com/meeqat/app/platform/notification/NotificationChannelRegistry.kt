package com.meeqat.app.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationChannelRegistry {
    const val CHANNEL_PRAYER_ALARM = "meeqat_prayer_alarm_v1"
    const val CHANNEL_SYSTEM_ALERT = "meeqat_system_alert_v1"
    const val CHANNEL_ATHAN_ALERT = "meeqat_athan_alert_v1"
    const val CHANNEL_PRAYER_REMINDER = "meeqat_prayer_reminder_v1"
    const val CHANNEL_PLAYBACK_ONGOING = "meeqat_playback_ongoing_v1"
    const val CHANNEL_UPDATES = "meeqat_app_updates_v1"

    fun ensureAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val alarmChannel = NotificationChannel(
            CHANNEL_PRAYER_ALARM,
            "Prayer Alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Native daily auto-updating prayer wake-up and reminder alarms."
            setSound(null, null) // AlarmRingingService plays AudioAttributes.USAGE_ALARM directly
            enableVibration(false) // Managed by AlarmRingingService per-rule toggle
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val athanChannel = NotificationChannel(
            CHANNEL_ATHAN_ALERT,
            "Prayer Time Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifications when each daily prayer window enters."
            setSound(null, null) // AthanPlaybackService handles audio duration & reciter switching
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val systemChannel = NotificationChannel(
            CHANNEL_SYSTEM_ALERT,
            "Standard prayer notifications",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Prayer notifications with the Android notification sound."
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_PRAYER_REMINDER,
            "Pre-Prayer Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Early heads-up notifications before a prayer begins."
            enableVibration(true)
        }

        val playbackChannel = NotificationChannel(
            CHANNEL_PLAYBACK_ONGOING,
            "Audio Playback Controls",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Active audio playback controls while Athan or chime plays."
            setSound(null, null)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            "App Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications when a new Meeqat release is published on GitHub."
        }

        nm.createNotificationChannels(
            listOf(alarmChannel, athanChannel, systemChannel, reminderChannel, playbackChannel, updatesChannel),
        )
    }
}
