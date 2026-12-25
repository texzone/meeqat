package com.meeqat.app.platform.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (ScheduleCoordinator.isSkipped(context, intent) || !RepeatScheduler.onDelivery(context, intent)) return
        val isTest = intent.getBooleanExtra(AlarmRingingService.EXTRA_IS_TEST, false)
        val deliveryMode = AlarmDeliveryMode.fromStorageKey(intent.getStringExtra(EXTRA_DELIVERY_MODE))

        if (deliveryMode == AlarmDeliveryMode.POPUP_NOTIFICATION) {
            postPopupNotification(context, intent)
        } else {
            // Hold short CPU WakeLock across BroadcastReceiver -> ForegroundService handoff
            AlarmWakeLock.acquireHandoff(context)

            val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START
                putExtras(intent)
            }
            val started = runCatching {
                context.startForegroundService(serviceIntent)
                true
            }.getOrDefault(false)

            if (!started) {
                AlarmWakeLock.releaseHandoff()
            }
        }

        if (isTest || RepeatScheduler.isFollowUp(intent)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduleCoordinator.rescheduleAll(context.applicationContext, reason = "alarm_fired")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postPopupNotification(context: Context, intent: Intent) {
        NotificationChannelRegistry.ensureAll(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val silent = intent.getBooleanExtra(EXTRA_SILENT_POPUP, false)
        val channel = if (silent) {
            NotificationChannelRegistry.CHANNEL_POPUP_SILENT
        } else {
            NotificationChannelRegistry.CHANNEL_POPUP_ALERT
        }
        val prayerName = intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_NAME)
            ?: context.getString(R.string.app_name)
        val desc = intent.getStringExtra(AlarmRingingService.EXTRA_RULE_DESC).orEmpty()
        val ruleId = intent.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L)
        val notifId = 55_000 + ((ruleId.coerceAtLeast(0L) % 4_000L).toInt())
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_ALARMS, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val repeat = RepeatSpec.from(intent)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(prayerName)
            .setContentText(desc.ifBlank { context.getString(R.string.prayer_alarms_title) })
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        val manager = NotificationManagerCompat.from(context)
        if (repeat != null && repeat.minutes > 0) {
            RepeatScheduler.addAction(context, builder, repeat)
            manager.notify(repeat.key, RepeatScheduler.NOTIFICATION_ID, builder.build())
        } else {
            manager.notify(notifId, builder.build())
        }
    }

    companion object {
        const val EXTRA_DELIVERY_MODE = "extra_delivery_mode"
        const val EXTRA_SILENT_POPUP = "extra_silent_popup"
    }
}
