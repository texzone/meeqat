package com.meeqat.app.platform.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.clockFormat
import com.meeqat.app.localized
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import java.time.Instant

internal object SnoozeNotice {
    private const val ID = 7202
    const val DISMISS = "com.meeqat.app.broadcast.DISMISS_SNOOZE"
    const val DEADLINE = "snooze_deadline"

    fun clear(context: Context, key: String) {
        NotificationManagerCompat.from(context).cancel(key, ID)
    }

    fun show(context: Context, payload: ActiveAlarmPayload, due: Long) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val strings = context.localized()
        val time = clockFormat(java.time.ZoneId.systemDefault(), strings.resources.configuration.locales[0], DateFormat.is24HourFormat(strings))
        val spec = payload.occurrence
        val dismiss = Intent(context, AlarmActionReceiver::class.java).apply {
            action = DISMISS
            data = Uri.parse("meeqat://dismiss-snooze/${spec.key}/$due")
            spec.putInto(this)
            putExtra(DEADLINE, due)
        }
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_ALARMS, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val notification = NotificationCompat.Builder(context, NotificationChannelRegistry.CHANNEL_SNOOZED)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(payload.prayerName)
            .setContentText(strings.getString(R.string.snoozed_until, time.format(Instant.ofEpochMilli(due))))
            .setContentIntent(PendingIntent.getActivity(context, ID, open, PendingIntent.FLAG_IMMUTABLE))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .addAction(0, strings.getString(R.string.dismiss_alarm),
                PendingIntent.getBroadcast(context, 0, dismiss, PendingIntent.FLAG_IMMUTABLE))
            .build()
        NotificationManagerCompat.from(context).notify(spec.key, ID, notification)
    }
}
