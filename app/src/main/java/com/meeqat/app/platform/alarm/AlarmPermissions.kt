package com.meeqat.app.platform.alarm

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.meeqat.app.BuildConfig
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.localized
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import com.meeqat.app.ui.ReliabilityStatus

/**
 * Permissions required for reliable on-time prayer alarms, lock-screen full-screen ringing,
 * and Athan notifications. Ordered by alarm impact so lock-screen full-screen intent is
 * surfaced first when missing (especially after sideloaded APK updates on Android 14+).
 */
enum class RequiredPermission(@StringRes val labelRes: Int) {
    FULL_SCREEN_INTENT(R.string.lock_alarms),
    EXACT_ALARMS(R.string.exact_alarms),
    NOTIFICATIONS(R.string.notifications),
    BATTERY_OPTIMIZATION(R.string.battery);

    companion object {
        fun fromName(name: String?): RequiredPermission? =
            entries.firstOrNull { it.name == name }
    }
}

object AlarmPermissions {
    private const val PREFS_NAME = "meeqat_permission_reminders"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    private const val KEY_LAST_NOTIFIED_MISSING = "last_notified_missing"
    private const val KEY_DISMISSED_BANNER_VERSION = "dismissed_banner_version"
    private const val KEY_DISMISSED_BANNER_PERMS = "dismissed_banner_perms"
    private const val KEY_UPDATED_PENDING_VERSION = "updated_pending_version"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_version"

    const val NOTIF_ID = 7301
    private const val REQ_OPEN_PERMISSIONS = 7302
    private const val REQ_GRANT_BASE = 7310

    private fun prefs(context: Context) =
        context.applicationContext
            .createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun status(context: Context): ReliabilityStatus {
        val appCtx = context.applicationContext
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val exactGranted = ScheduleCoordinator.canScheduleExactAlarms(appCtx)
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val fullScreenGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm?.canUseFullScreenIntent() ?: true
        } else {
            true
        }
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(appCtx.packageName) ?: false
        val canInstall = appCtx.packageManager.canRequestPackageInstalls()
        return ReliabilityStatus(
            notificationsGranted = notifGranted,
            exactAlarmsGranted = exactGranted,
            fullScreenIntentGranted = fullScreenGranted,
            ignoringBatteryOptimizations = ignoringBattery,
            canInstallUnknownApps = canInstall,
        )
    }

    fun missing(status: ReliabilityStatus): List<RequiredPermission> = buildList {
        if (!status.fullScreenIntentGranted) add(RequiredPermission.FULL_SCREEN_INTENT)
        if (!status.exactAlarmsGranted) add(RequiredPermission.EXACT_ALARMS)
        if (!status.notificationsGranted) add(RequiredPermission.NOTIFICATIONS)
        if (!status.ignoringBatteryOptimizations) add(RequiredPermission.BATTERY_OPTIMIZATION)
    }

    fun missing(context: Context): List<RequiredPermission> = missing(status(context))

    /**
     * Stable fingerprint of the currently installed APK build that changes on every update
     * or reinstall (even when versionCode is unchanged during local/debug updates).
     */
    fun currentInstallStamp(context: Context): String {
        val appCtx = context.applicationContext
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appCtx.packageManager.getPackageInfo(
                    appCtx.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
            }
        }.getOrNull()
        val versionName = info?.versionName ?: BuildConfig.VERSION_NAME
        val versionCode = info?.let(PackageInfoCompat::getLongVersionCode) ?: BuildConfig.VERSION_CODE.toLong()
        val updatedAt = info?.lastUpdateTime ?: 0L
        return "$versionName:$versionCode:$updatedAt"
    }

    private fun missingKey(missing: List<RequiredPermission>): String =
        missing.joinToString(",") { it.name }

    /** Ordered list of Settings intents to grant [permission], from most specific to App Info. */
    internal fun grantCandidates(context: Context, permission: RequiredPermission): List<Intent> {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val primary = when (permission) {
            RequiredPermission.FULL_SCREEN_INTENT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).setData(pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(pkgUri)
            }
            RequiredPermission.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(pkgUri)
            }
            RequiredPermission.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            RequiredPermission.BATTERY_OPTIMIZATION ->
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(pkgUri)
        }
        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(pkgUri)
        return buildList {
            add(primary)
            if (permission == RequiredPermission.BATTERY_OPTIMIZATION) {
                add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            if (primary.action != appDetails.action) add(appDetails)
        }
    }

    /** Launches the best available Settings screen to grant [permission]. */
    fun launchGrant(context: Context, permission: RequiredPermission): Boolean {
        val needsNewTask = context !is Activity
        for (candidate in grantCandidates(context, permission)) {
            if (needsNewTask) candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(candidate) }.isSuccess) return true
        }
        return false
    }

    /** Resolves a direct Android Settings intent (for inspection/tests), with safe fallback. */
    fun grantIntent(context: Context, permission: RequiredPermission): Intent {
        val candidates = grantCandidates(context, permission)
        val match = candidates.firstOrNull { it.resolveActivity(context.packageManager) != null }
            ?: candidates.first()
        return match.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openPermissionsIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PERMISSIONS, true)
        }

    /**
     * Activity PendingIntent target for notification action buttons. Routes via [MainActivity]
     * so tapping a notification grant button clears [NOTIF_ID], launches Android's Settings screen
     * cleanly above Meeqat, and lets Back return directly to Meeqat to re-verify permissions.
     */
    fun grantViaActivityIntent(context: Context, permission: RequiredPermission): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_GRANT_PERMISSION, permission.name)
        }

    /**
     * Called from [SystemEventReceiver] on `ACTION_MY_PACKAGE_REPLACED` immediately after every update.
     * Clears any prior version dismissal and notifies right away if any required permissions are missing.
     */
    fun onAppUpdated(context: Context, installStamp: String = currentInstallStamp(context)): Boolean {
        val store = prefs(context)
        store.edit()
            .putString(KEY_UPDATED_PENDING_VERSION, installStamp)
            .putString(KEY_LAST_SEEN_VERSION, installStamp)
            .remove(KEY_DISMISSED_BANNER_VERSION)
            .remove(KEY_DISMISSED_BANNER_PERMS)
            .remove(KEY_LAST_NOTIFIED_VERSION)
            .remove(KEY_LAST_NOTIFIED_MISSING)
            .apply()
        return syncNotification(context, afterUpdate = true, force = true, installStamp = installStamp)
    }

    /**
     * Detects an app update even if Android skipped/delayed `MY_PACKAGE_REPLACED`, and returns
     * whether this launch should highlight the post-update permission reminder.
     */
    fun recordAppOpen(context: Context, installStamp: String = currentInstallStamp(context)): Boolean {
        val store = prefs(context)
        val previousSeen = store.getString(KEY_LAST_SEEN_VERSION, null)
        val wasUpdated = (previousSeen != null && previousSeen != installStamp) ||
            store.getString(KEY_UPDATED_PENDING_VERSION, null) == installStamp
        if (previousSeen != installStamp) {
            store.edit()
                .putString(KEY_LAST_SEEN_VERSION, installStamp)
                .apply {
                    if (previousSeen != null) {
                        putString(KEY_UPDATED_PENDING_VERSION, installStamp)
                        remove(KEY_DISMISSED_BANNER_VERSION)
                        remove(KEY_DISMISSED_BANNER_PERMS)
                    }
                }
                .apply()
        }
        return wasUpdated
    }

    fun shouldShowBanner(
        context: Context,
        status: ReliabilityStatus,
        installStamp: String = currentInstallStamp(context),
    ): Boolean {
        val list = missing(status)
        if (list.isEmpty()) return false
        val store = prefs(context)
        if (store.getString(KEY_DISMISSED_BANNER_VERSION, null) != installStamp) return true
        val dismissed = store.getStringSet(KEY_DISMISSED_BANNER_PERMS, emptySet()).orEmpty()
        return list.any { it.name !in dismissed }
    }

    fun isPostUpdateReminderPending(
        context: Context,
        installStamp: String = currentInstallStamp(context),
    ): Boolean = prefs(context).getString(KEY_UPDATED_PENDING_VERSION, null) == installStamp

    fun dismissBannerForCurrentVersion(
        context: Context,
        status: ReliabilityStatus,
        installStamp: String = currentInstallStamp(context),
    ) {
        val list = missing(status)
        val store = prefs(context)
        val existing = if (store.getString(KEY_DISMISSED_BANNER_VERSION, null) == installStamp) {
            store.getStringSet(KEY_DISMISSED_BANNER_PERMS, emptySet()).orEmpty()
        } else {
            emptySet()
        }
        store.edit()
            .putString(KEY_DISMISSED_BANNER_VERSION, installStamp)
            .putStringSet(KEY_DISMISSED_BANNER_PERMS, existing + list.map { it.name })
            .remove(KEY_UPDATED_PENDING_VERSION)
            .apply()
    }

    fun clearNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
    }

    private fun isNotificationActive(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.activeNotifications.any { it.id == NOTIF_ID } }.getOrDefault(false)
    }

    /**
     * Synchronizes the missing-permissions system notification:
     * - Cancels immediately and resets dismissal/update flags when all required permissions are granted.
     * - When [onlyIfActive] is true (foreground resume), silently updates an existing notification
     *   in place without popping a loud heads-up alert while the user is actively in the app.
     * - Otherwise posts (or updates) with direct grant action buttons if any required permissions
     *   are missing and `POST_NOTIFICATIONS` is granted.
     *
     * Returns true if a notification was posted/updated, false otherwise.
     */
    fun syncNotification(
        context: Context,
        afterUpdate: Boolean = false,
        force: Boolean = false,
        onlyIfActive: Boolean = false,
        installStamp: String = currentInstallStamp(context),
        statusOverride: ReliabilityStatus? = null,
    ): Boolean {
        val current = statusOverride ?: status(context)
        val missingList = missing(current)
        val store = prefs(context)
        if (missingList.isEmpty()) {
            clearNotification(context)
            store.edit()
                .remove(KEY_LAST_NOTIFIED_VERSION)
                .remove(KEY_LAST_NOTIFIED_MISSING)
                .remove(KEY_UPDATED_PENDING_VERSION)
                .remove(KEY_DISMISSED_BANNER_VERSION)
                .remove(KEY_DISMISSED_BANNER_PERMS)
                .apply()
            return false
        }

        // Cannot post a system notification without POST_NOTIFICATIONS; the in-app banner handles it.
        if (!current.notificationsGranted) {
            return false
        }

        if (onlyIfActive && !isNotificationActive(context)) {
            return false
        }

        val key = missingKey(missingList)
        val alreadyNotified = !force &&
            store.getString(KEY_LAST_NOTIFIED_VERSION, null) == installStamp &&
            store.getString(KEY_LAST_NOTIFIED_MISSING, null) == key
        if (alreadyNotified) return false

        NotificationChannelRegistry.ensureAll(context)
        val strings = context.localized()
        val names = missingList.joinToString(", ") { strings.getString(it.labelRes) }
        val title = strings.getString(
            if (afterUpdate) R.string.notif_perm_updated_title else R.string.notif_perm_title,
        )
        val body = when {
            afterUpdate -> strings.getString(R.string.notif_perm_updated_body, names)
            missingList.size == 1 && missingList.single() == RequiredPermission.FULL_SCREEN_INTENT ->
                strings.getString(R.string.notif_perm_fullscreen_body)
            missingList.size == 1 ->
                strings.getString(R.string.notif_perm_single_body, names)
            else ->
                strings.getString(R.string.notif_perm_multi_body, names)
        }

        val openPi = PendingIntent.getActivity(
            context,
            REQ_OPEN_PERMISSIONS,
            openPermissionsIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelRegistry.CHANNEL_PERMISSIONS)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(onlyIfActive || !afterUpdate)
            .setSilent(onlyIfActive)
            .setContentIntent(openPi)

        // Direct grant action buttons route through MainActivity (Activity PendingIntent, no trampoline)
        // so the notification clears immediately and Back returns cleanly to Meeqat to verify.
        val grantable = missingList.filter { it != RequiredPermission.NOTIFICATIONS }.take(3)
        for (perm in grantable) {
            val actionLabel = if (grantable.size == 1) {
                strings.getString(R.string.perm_allow_item, strings.getString(perm.labelRes))
            } else {
                strings.getString(perm.labelRes)
            }
            val pi = PendingIntent.getActivity(
                context,
                REQ_GRANT_BASE + perm.ordinal,
                grantViaActivityIntent(context, perm),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, actionLabel, pi)
        }

        return try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, builder.build())
            store.edit()
                .putString(KEY_LAST_NOTIFIED_VERSION, installStamp)
                .putString(KEY_LAST_NOTIFIED_MISSING, key)
                .apply()
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
