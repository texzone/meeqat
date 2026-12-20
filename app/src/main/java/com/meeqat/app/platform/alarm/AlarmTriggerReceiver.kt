package com.meeqat.app.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (ScheduleCoordinator.isSkipped(context, intent) || !RepeatScheduler.onDelivery(context, intent)) return
        val isTest = intent.getBooleanExtra(AlarmRingingService.EXTRA_IS_TEST, false)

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
}
