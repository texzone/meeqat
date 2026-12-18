package com.meeqat.app.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.meeqat.app.platform.notification.AthanPlaybackService

/**
 * Coordinates a short handoff PARTIAL_WAKE_LOCK between BroadcastReceiver and ForegroundService
 * so a Dozing CPU cannot sleep between PendingIntent delivery and Service.onStartCommand().
 */
object AlarmWakeLock {
    private val lock = Any()
    private var handoffLock: PowerManager.WakeLock? = null

    fun acquireHandoff(context: Context, timeoutMs: Long = 15_000L) {
        synchronized(lock) {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            handoffLock?.let { if (it.isHeld) runCatching { it.release() } }
            handoffLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meeqat:alarm_handoff").apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        }
    }

    fun releaseHandoff() {
        synchronized(lock) {
            handoffLock?.let { if (it.isHeld) runCatching { it.release() } }
            handoffLock = null
        }
    }
}

/**
 * Safe BroadcastReceiver for notification action buttons (Dismiss, Snooze, Stop Audio).
 * Avoids background startService() IllegalStateException on Android 8-15 when a service has already stopped.
 */
class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ACKNOWLEDGE -> {
                val spec = RepeatSpec.from(intent) ?: return
                RepeatScheduler.acknowledge(context, spec.key)
            }
            ACTION_DISMISS_ALARM -> {
                AlarmRingingService.dismiss(context)
            }
            ACTION_SNOOZE_ALARM -> {
                val payload = AlarmRingingService.activePayload.value ?: ActiveAlarmPayload(
                    ruleId = intent.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L),
                    prayerKey = intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_KEY) ?: "fajr",
                    prayerName = intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_NAME) ?: "Prayer Alarm",
                    ruleDesc = intent.getStringExtra(AlarmRingingService.EXTRA_RULE_DESC).orEmpty(),
                    windowEndText = intent.getStringExtra(AlarmRingingService.EXTRA_WINDOW_END_TEXT).orEmpty(),
                    soundKey = intent.getStringExtra(AlarmRingingService.EXTRA_SOUND_KEY).orEmpty(),
                    customPath = intent.getStringExtra(AlarmRingingService.EXTRA_CUSTOM_PATH),
                    vibrate = intent.getBooleanExtra(AlarmRingingService.EXTRA_VIBRATE, true),
                    crescendo = intent.getBooleanExtra(AlarmRingingService.EXTRA_CRESCENDO, true),
                    snoozeMinutes = intent.getIntExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, 5).coerceIn(1, 30),
                )
                ScheduleCoordinator.scheduleSnooze(
                    context = context,
                    ruleId = payload.ruleId,
                    prayerKey = payload.prayerKey,
                    prayerName = payload.prayerName,
                    ruleDesc = payload.ruleDesc,
                    windowEndText = payload.windowEndText,
                    soundKey = payload.soundKey,
                    customPath = payload.customPath,
                    vibrate = payload.vibrate,
                    crescendo = payload.crescendo,
                    snoozeMinutes = payload.snoozeMinutes,
                    repeat = payload.repeat,
                )
                AlarmRingingService.stopActive(context)
            }
            ACTION_STOP_ATHAN -> {
                AthanPlaybackService.stop(context)
            }
        }
    }

    companion object {
        const val ACTION_ACKNOWLEDGE = "com.meeqat.app.broadcast.ACKNOWLEDGE"
        const val ACTION_DISMISS_ALARM = "com.meeqat.app.broadcast.DISMISS_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.meeqat.app.broadcast.SNOOZE_ALARM"
        const val ACTION_STOP_ATHAN = "com.meeqat.app.broadcast.STOP_ATHAN"
    }
}
