package com.meeqat.app.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.meeqat.app.R
import com.meeqat.app.localized

object NotificationChannelRegistry {
    const val CHANNEL_PRAYER_ALARM = "meeqat_prayer_alarm_v1"
    const val CHANNEL_SYSTEM_ALERT = "meeqat_system_alert_v1"
    const val CHANNEL_ATHAN_ALERT = "meeqat_athan_alert_v1"
    const val CHANNEL_PRAYER_REMINDER = "meeqat_prayer_reminder_v1"
    const val CHANNEL_POPUP_ALERT = "meeqat_popup_alert_v1"
    const val CHANNEL_POPUP_SILENT = "meeqat_popup_silent_v1"
    const val CHANNEL_PLAYBACK_ONGOING = "meeqat_playback_ongoing_v1"
    const val CHANNEL_SNOOZED = "meeqat_snoozed_v1"
    const val CHANNEL_UPDATES = "meeqat_app_updates_v1"
    const val CHANNEL_PERMISSIONS = "meeqat_permissions_v1"

    fun ensureAll(context: Context) {
        val strings = context.localized()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val alarmChannel = NotificationChannel(
            CHANNEL_PRAYER_ALARM,
            strings.getString(R.string.prayer_alarms_title),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = strings.getString(R.string.alarm_profiles)
            setSound(null, null) // AlarmRingingService plays AudioAttributes.USAGE_ALARM directly
            enableVibration(false) // Managed by AlarmRingingService per-rule toggle
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val snoozedChannel = NotificationChannel(
            CHANNEL_SNOOZED, strings.getString(R.string.snoozed), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val athanChannel = NotificationChannel(
            CHANNEL_ATHAN_ALERT,
            strings.getString(R.string.prayer_notifications),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = strings.getString(R.string.prayer_notification)
            setSound(null, null) // AthanPlaybackService handles audio duration & reciter switching
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val systemChannel = NotificationChannel(
            CHANNEL_SYSTEM_ALERT,
            strings.getString(R.string.notification_sound),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = strings.getString(R.string.android_notification)
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_PRAYER_REMINDER,
            strings.getString(R.string.early_reminder),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = strings.getString(R.string.one_before)
            enableVibration(true)
        }

        val popupChannel = NotificationChannel(
            CHANNEL_POPUP_ALERT,
            strings.getString(R.string.alarm_delivery_notification),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = strings.getString(R.string.bpe_section_title)
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val popupSilentChannel = NotificationChannel(
            CHANNEL_POPUP_SILENT,
            strings.getString(R.string.alarm_delivery_notification) + " (" + strings.getString(R.string.silent) + ")",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = strings.getString(R.string.bpe_section_title)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val playbackChannel = NotificationChannel(
            CHANNEL_PLAYBACK_ONGOING,
            strings.getString(R.string.playback),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = strings.getString(R.string.stop_audio)
            setSound(null, null)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            strings.getString(R.string.updates_title),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = strings.getString(R.string.notif_update_body)
        }

        val permissionsChannel = NotificationChannel(
            CHANNEL_PERMISSIONS,
            strings.getString(R.string.reliability_title),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = strings.getString(R.string.notif_perm_fullscreen_body)
        }

        nm.createNotificationChannels(
            listOf(alarmChannel, snoozedChannel, athanChannel, systemChannel, reminderChannel, popupChannel, popupSilentChannel, playbackChannel, updatesChannel, permissionsChannel),
        )
    }
}
