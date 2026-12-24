package com.meeqat.app.platform.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.meeqat.app.data.updater.UpdateCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailyRolloverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduleCoordinator.rescheduleAll(context.applicationContext, reason = "daily_rollover")
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appCtx = context.applicationContext
                runCatching { ScheduleCoordinator.rescheduleAll(appCtx, reason = action) }
                val isUnlocked = (appCtx.getSystemService(Context.USER_SERVICE) as? UserManager)?.isUserUnlocked ?: true
                when (action) {
                    Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        if (isUnlocked) runCatching { UpdateCheckWorker.clearIfInstalled(appCtx) }
                        AlarmPermissions.onAppUpdated(appCtx)
                    }
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                        AlarmPermissions.syncNotification(appCtx, afterUpdate = false)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
