package com.meeqat.app.platform.notification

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
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.platform.alarm.AlarmRingingService
import com.meeqat.app.platform.alarm.RepeatScheduler
import com.meeqat.app.platform.alarm.RepeatSpec
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AthanTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!RepeatScheduler.onDelivery(context, intent)) return
        val repeat = RepeatSpec.from(intent)
        val isReminder = intent.getBooleanExtra(EXTRA_IS_REMINDER, false)
        val playAudio = intent.getBooleanExtra(EXTRA_PLAY_AUDIO, true)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: context.getString(R.string.app_name)
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 6001)
        val sound = MeeqatSound.fromStorageKey(intent.getStringExtra(EXTRA_SOUND_KEY))
        val customPath = intent.getStringExtra(EXTRA_CUSTOM_PATH)
        val duration = AudioPlaybackDuration.fromStorageKey(intent.getStringExtra(EXTRA_DURATION_KEY))
        val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)

        NotificationChannelRegistry.ensureAll(context)

        // Check ringing state BEFORE launching FGS to avoid Android 12-15 FGS crash & handle FGS denial gracefully
        val startedFgs = if (!isReminder && playAudio && !AlarmRingingService.isRinging.value) {
            AthanPlaybackService.start(
                context = context,
                title = title,
                body = body,
                sound = sound,
                customAudioPath = customPath,
                duration = duration,
                repeat = repeat,
            )
        } else {
            false
        }

        if (!startedFgs) {
            postSimpleNotification(
                context = context,
                isReminder = isReminder,
                isPopup = intent.getBooleanExtra(EXTRA_IS_POPUP, false),
                popupSound = intent.getBooleanExtra(EXTRA_POPUP_SOUND, true),
                title = title,
                body = body,
                notifId = notifId,
                repeat = repeat,
                systemSound = intent.getBooleanExtra(EXTRA_SYSTEM_SOUND, false),
            )
        }

        if (isTest || RepeatScheduler.isFollowUp(intent)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduleCoordinator.rescheduleAll(context.applicationContext, reason = "athan_fired")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postSimpleNotification(
        context: Context,
        isReminder: Boolean,
        isPopup: Boolean,
        popupSound: Boolean,
        title: String,
        body: String,
        notifId: Int,
        repeat: RepeatSpec?,
        systemSound: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val channel = when {
            isPopup && popupSound -> NotificationChannelRegistry.CHANNEL_POPUP_ALERT
            isPopup -> NotificationChannelRegistry.CHANNEL_POPUP_SILENT
            isReminder -> NotificationChannelRegistry.CHANNEL_PRAYER_REMINDER
            systemSound -> NotificationChannelRegistry.CHANNEL_SYSTEM_ALERT
            else -> NotificationChannelRegistry.CHANNEL_ATHAN_ALERT
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .setCategory(if (isPopup) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (isPopup || !isReminder) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        val manager = NotificationManagerCompat.from(context)
        if (repeat != null) {
            RepeatScheduler.addAction(context, notif, repeat)
            manager.notify(repeat.key, RepeatScheduler.NOTIFICATION_ID, notif.build())
        } else {
            manager.notify(notifId, notif.build())
        }
    }

    companion object {
        const val EXTRA_IS_REMINDER = "extra_is_reminder"
        const val EXTRA_IS_POPUP = "extra_is_popup"
        const val EXTRA_POPUP_SOUND = "extra_popup_sound"
        const val EXTRA_SYSTEM_SOUND = "extra_system_sound"
        const val EXTRA_PLAY_AUDIO = "extra_play_audio"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_CUSTOM_PATH = "extra_custom_path"
        const val EXTRA_DURATION_KEY = "extra_duration_key"
        const val EXTRA_IS_TEST = "extra_is_test"
    }
}
