package com.meeqat.app.platform.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class RescheduleWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ScheduleCoordinator.rescheduleAll(applicationContext, reason = "workmanager_failsafe")
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "meeqat_schedule_failsafe"

        fun ensureScheduled(context: Context) {
            val req = PeriodicWorkRequestBuilder<RescheduleWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }
    }
}
