package com.meeqat.app.data.updater

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meeqat.app.BuildConfig
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.localized
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repoStore = SettingsRepository(applicationContext)
        val settings = repoStore.getCurrent()
        if (settings.updateCheckInterval == UpdateCheckInterval.OFF) {
            return Result.success()
        }

        val token = SecureTokenStore(applicationContext).readToken()
        val currentVersion = BuildConfig.VERSION_NAME.removeSuffix("-debug")
        val outcome = GitHubReleaseClient.checkLatestRelease(BuildConfig.DEFAULT_GITHUB_REPO, currentVersion, token)
        return handleOutcome(outcome, previouslyNotifiedTag = settings.availableUpdateTag, onPersistTag = { newTag ->
            repoStore.update { it.copy(availableUpdateTag = newTag) }
        }, onNotify = { tag, body ->
            postUpdateNotification(tag, body)
        })
    }

    private fun postUpdateNotification(tag: String, notes: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationChannelRegistry.ensureAll(applicationContext)
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val preview = notes.lineSequence().firstOrNull { it.isNotBlank() }?.take(120)
            ?: applicationContext.localized().getString(R.string.notif_update_body)

        val notif = NotificationCompat.Builder(applicationContext, NotificationChannelRegistry.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(applicationContext.localized().getString(R.string.notif_update_title, tag))
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIF_ID, notif)
    }

    companion object {
        private const val WORK_NAME = "meeqat_github_release_poll"
        internal const val NOTIF_ID = 9001

        /** Clears stale update badges/notifications once the announced version is installed. */
        suspend fun clearIfInstalled(
            context: Context,
            currentVersion: String = BuildConfig.VERSION_NAME.removeSuffix("-debug"),
        ) {
            val appCtx = context.applicationContext
            val repo = SettingsRepository(appCtx)
            val tag = repo.getCurrent().availableUpdateTag
            if (tag == null || !SemVer.isNewer(tag, currentVersion)) {
                if (tag != null) repo.update { it.copy(availableUpdateTag = null) }
                NotificationManagerCompat.from(appCtx).cancel(NOTIF_ID)
            }
        }

        internal suspend fun handleOutcome(
            outcome: UpdateCheckOutcome,
            previouslyNotifiedTag: String?,
            onPersistTag: suspend (String?) -> Unit,
            onNotify: (tag: String, body: String) -> Unit,
        ): Result = when (outcome) {
            is UpdateCheckOutcome.UpdateAvailable -> {
                val tag = outcome.release.tagName
                val isNewDiscovery = previouslyNotifiedTag != tag
                if (isNewDiscovery) {
                    onPersistTag(tag)
                    onNotify(tag, outcome.release.body)
                }
                Result.success()
            }
            is UpdateCheckOutcome.UpToDate -> {
                if (previouslyNotifiedTag != null) onPersistTag(null)
                Result.success()
            }
            is UpdateCheckOutcome.Error -> {
                if (outcome.isPermanent || GitHubReleaseClient.isPermanentHttpError(outcome.httpCode)) {
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }

        fun syncSchedule(
            context: Context,
            interval: UpdateCheckInterval,
            wifiOnly: Boolean,
        ) {
            val wm = WorkManager.getInstance(context.applicationContext)
            val hours = interval.hours
            if (hours == null) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(hours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
