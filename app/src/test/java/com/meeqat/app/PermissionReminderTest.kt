package com.meeqat.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.data.updater.UpdateCheckWorker
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.platform.alarm.AlarmPermissions
import com.meeqat.app.platform.alarm.RequiredPermission
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.ReliabilityStatus
import com.meeqat.app.ui.UpdaterUiState
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.theme.MeeqatTheme
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
class PermissionReminderTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clearPrefs() {
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences("meeqat_permission_reminders", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AlarmPermissions.clearNotification(context)
    }

    @Before
    fun setUp() {
        clearPrefs()
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotificationChannelRegistry.ensureAll(context)
    }

    @After
    fun tearDown() {
        clearPrefs()
    }

    @Test
    fun missingPermissionsPrioritizeFullScreenAndExactAlarms() {
        val allMissing = ReliabilityStatus(
            notificationsGranted = false,
            exactAlarmsGranted = false,
            fullScreenIntentGranted = false,
            ignoringBatteryOptimizations = false,
            canInstallUnknownApps = false,
        )
        assertEquals(
            listOf(
                RequiredPermission.FULL_SCREEN_INTENT,
                RequiredPermission.EXACT_ALARMS,
                RequiredPermission.NOTIFICATIONS,
                RequiredPermission.BATTERY_OPTIMIZATION,
            ),
            AlarmPermissions.missing(allMissing),
        )
        val allGranted = ReliabilityStatus(true, true, true, true, false)
        assertTrue(AlarmPermissions.missing(allGranted).isEmpty())
    }

    @Test
    fun notificationIncludesDirectGrantActionAndAutoClearsWhenGranted() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val missingFullScreen = ReliabilityStatus(
            notificationsGranted = true,
            exactAlarmsGranted = true,
            fullScreenIntentGranted = false,
            ignoringBatteryOptimizations = true,
            canInstallUnknownApps = false,
        )

        assertTrue(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = false,
                installStamp = "1.0.20:20:1000",
                statusOverride = missingFullScreen,
            ),
        )
        val active = nm.activeNotifications.single { it.id == AlarmPermissions.NOTIF_ID }.notification
        assertEquals(NotificationChannelRegistry.CHANNEL_PERMISSIONS, active.channelId)
        assertEquals(context.getString(R.string.notif_perm_title), active.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals(1, active.actions.size)
        assertEquals("Allow Lock screen alarms", active.actions[0].title.toString())

        val bodyIntent = shadowOf(active.contentIntent).savedIntent
        assertTrue(bodyIntent.getBooleanExtra(MainActivity.EXTRA_OPEN_PERMISSIONS, false))
        val singleActionIntent = shadowOf(active.actions[0].actionIntent).savedIntent
        assertEquals(MainActivity::class.java.name, singleActionIntent.component?.className)
        assertEquals(
            RequiredPermission.FULL_SCREEN_INTENT.name,
            singleActionIntent.getStringExtra(MainActivity.EXTRA_GRANT_PERMISSION),
        )

        // Duplicate sync for the same version + missing set does not spam.
        assertFalse(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = false,
                installStamp = "1.0.20:20:1000",
                statusOverride = missingFullScreen,
            ),
        )

        // When multiple permissions are missing, each gets a direct grant action button.
        val missingAllThree = ReliabilityStatus(
            notificationsGranted = true,
            exactAlarmsGranted = false,
            fullScreenIntentGranted = false,
            ignoringBatteryOptimizations = false,
            canInstallUnknownApps = false,
        )
        assertTrue(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = false,
                installStamp = "1.0.20:20:1000",
                statusOverride = missingAllThree,
            ),
        )
        val multi = nm.activeNotifications.single { it.id == AlarmPermissions.NOTIF_ID }.notification
        assertEquals(3, multi.actions.size)
        assertEquals(
            listOf("Lock screen alarms", "Exact alarms", "Battery use"),
            multi.actions.map { it.title.toString() },
        )
        assertEquals(
            listOf(
                RequiredPermission.FULL_SCREEN_INTENT.name,
                RequiredPermission.EXACT_ALARMS.name,
                RequiredPermission.BATTERY_OPTIMIZATION.name,
            ),
            multi.actions.map { shadowOf(it.actionIntent).savedIntent.getStringExtra(MainActivity.EXTRA_GRANT_PERMISSION) },
        )

        // Once all required permissions are granted, the notification is cancelled automatically.
        val allGranted = ReliabilityStatus(true, true, true, true, false)
        assertFalse(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = false,
                installStamp = "1.0.20:20:1000",
                statusOverride = allGranted,
            ),
        )
        assertTrue(nm.activeNotifications.none { it.id == AlarmPermissions.NOTIF_ID })
    }

    @Test
    fun appUpdateResetsDismissalAndRemindsAgain() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val missingFullScreen = ReliabilityStatus(true, true, false, true, false)
        val v19 = "1.0.19:19:1000"
        val v20 = "1.0.20:20:2000"

        assertFalse(AlarmPermissions.recordAppOpen(context, v19))
        assertTrue(AlarmPermissions.shouldShowBanner(context, missingFullScreen, v19))
        assertTrue(AlarmPermissions.syncNotification(context, afterUpdate = false, installStamp = v19, statusOverride = missingFullScreen))

        // Dismissing hides banner on v19.
        AlarmPermissions.dismissBannerForCurrentVersion(context, missingFullScreen, v19)
        assertFalse(AlarmPermissions.shouldShowBanner(context, missingFullScreen, v19))

        // After an app update to v20, dismissal resets and both banner and notification re-trigger!
        assertTrue(AlarmPermissions.recordAppOpen(context, v20))
        assertTrue(AlarmPermissions.isPostUpdateReminderPending(context, v20))
        assertTrue(AlarmPermissions.shouldShowBanner(context, missingFullScreen, v20))
        assertTrue(AlarmPermissions.syncNotification(context, afterUpdate = true, installStamp = v20, statusOverride = missingFullScreen))
        val updatedNotif = nm.activeNotifications.single { it.id == AlarmPermissions.NOTIF_ID }.notification
        assertEquals(
            context.getString(R.string.notif_perm_updated_title),
            updatedNotif.extras.getString(NotificationCompat.EXTRA_TITLE),
        )
        assertEquals(1, updatedNotif.actions.size)
    }

    @Test
    fun deniedNotificationPermissionSkipsSystemNotificationButStillShowsBanner() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val missingNotif = ReliabilityStatus(false, true, false, true, false)
        assertFalse(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = false,
                installStamp = "1.0.20:20:1000",
                statusOverride = missingNotif,
            ),
        )
        assertTrue(nm.activeNotifications.none { it.id == AlarmPermissions.NOTIF_ID })
        assertTrue(AlarmPermissions.shouldShowBanner(context, missingNotif, "1.0.20:20:1000"))
    }

    @Test
    fun grantIntentTargetsExpectedAndroidSettingsActions() {
        // Register matching handlers in Robolectric package manager so resolveActivity succeeds.
        val pm = shadowOf(context.packageManager)
        val actions = listOf(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        )
        actions.forEach { action ->
            val info = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = "com.android.settings"
                    name = "com.android.settings.$action"
                }
            }
            pm.addResolveInfoForIntent(Intent(action), info)
            pm.addResolveInfoForIntent(Intent(action).setData(android.net.Uri.parse("package:${context.packageName}")), info)
        }
        assertEquals(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            AlarmPermissions.grantIntent(context, RequiredPermission.FULL_SCREEN_INTENT).action,
        )
        assertEquals(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            AlarmPermissions.grantIntent(context, RequiredPermission.EXACT_ALARMS).action,
        )
        assertEquals(
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            AlarmPermissions.grantIntent(context, RequiredPermission.NOTIFICATIONS).action,
        )
        assertEquals(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            AlarmPermissions.grantIntent(context, RequiredPermission.BATTERY_OPTIMIZATION).action,
        )
    }

    @Test
    fun staleUpdateTagClearsOnceInstalled() = runBlocking {
        val repo = SettingsRepository(context)
        repo.update { it.copy(availableUpdateTag = "v1.0.19") }
        assertTrue(AppSettings(availableUpdateTag = "v1.0.20").hasNewerUpdate("1.0.19"))
        assertFalse(AppSettings(availableUpdateTag = "v1.0.19").hasNewerUpdate("1.0.19"))

        val notif = NotificationCompat.Builder(context, NotificationChannelRegistry.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle("Meeqat v1.0.19 Available")
            .build()
        NotificationManagerCompat.from(context).notify(UpdateCheckWorker.NOTIF_ID, notif)

        UpdateCheckWorker.clearIfInstalled(context, currentVersion = "1.0.19")
        assertNull(repo.getCurrent().availableUpdateTag)
        val nm = context.getSystemService(NotificationManager::class.java)
        assertTrue(nm.activeNotifications.none { it.id == UpdateCheckWorker.NOTIF_ID })
    }

    @Test
    fun todayScreenShowsMissingPermissionsBannerWithGrantReviewAndDismiss() {
        var grantedPerm: RequiredPermission? = null
        var reviewed = false
        var dismissed = false
        val missingTwo = ReliabilityStatus(
            notificationsGranted = true,
            exactAlarmsGranted = true,
            fullScreenIntentGranted = false,
            ignoringBatteryOptimizations = false,
            canInstallUnknownApps = false,
        )

        compose.setContent {
            MeeqatTheme {
                TodayScreen(
                    settings = AppSettings(),
                    alarmRules = emptyList(),
                    now = Instant.parse("2026-12-24T12:00:00Z"),
                    compassReading = CompassReading(),
                    isAthanPlaying = false,
                    onStopAthan = {},
                    onOpenLocation = {},
                    onOpenTimetable = {},
                    onOpenAlarms = {},
                    onUpdateHijri = { _, _ -> },
                    onTogglePrayerSound = { _, _ -> },
                    onTogglePrayerAlert = { _, _ -> },
                    onUndoAutoMethod = {},
                    onAcknowledgeAutoMethod = {},
                    reliability = missingTwo,
                    showPermissionBanner = true,
                    updatedPermissionReminder = true,
                    onGrantPermission = { grantedPerm = it },
                    onOpenPermissions = { reviewed = true },
                    onDismissPermissionBanner = { dismissed = true },
                    bottomPadding = 80.dp,
                )
            }
        }

        compose.onNodeWithText("Meeqat updated · Check permissions").assertIsDisplayed()
        compose.onNodeWithText("Allow Lock screen alarms").assertIsDisplayed().performClick()
        assertEquals(RequiredPermission.FULL_SCREEN_INTENT, grantedPerm)
        compose.onNodeWithText("Review").assertIsDisplayed().performClick()
        assertTrue(reviewed)
        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun onlyIfActiveUpdatesExistingNotificationSilentlyWithoutPostingNewOne() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val missingTwo = ReliabilityStatus(true, false, false, true, false)
        val missingOne = ReliabilityStatus(true, true, false, true, false)
        val allGranted = ReliabilityStatus(true, true, true, true, false)
        val stamp = "1.0.20:20:1000"

        // Foreground resume while no notification is active should NOT pop a new heads-up notification.
        assertFalse(
            AlarmPermissions.syncNotification(
                context = context,
                onlyIfActive = true,
                installStamp = stamp,
                statusOverride = missingTwo,
            ),
        )
        assertTrue(nm.activeNotifications.none { it.id == AlarmPermissions.NOTIF_ID })

        // Post an update reminder first.
        assertTrue(
            AlarmPermissions.syncNotification(
                context = context,
                afterUpdate = true,
                force = true,
                installStamp = stamp,
                statusOverride = missingTwo,
            ),
        )
        assertEquals(2, nm.activeNotifications.single { it.id == AlarmPermissions.NOTIF_ID }.notification.actions.size)

        // When one permission is granted while returning to the app, the active notification updates in place.
        assertTrue(
            AlarmPermissions.syncNotification(
                context = context,
                onlyIfActive = true,
                installStamp = stamp,
                statusOverride = missingOne,
            ),
        )
        val updated = nm.activeNotifications.single { it.id == AlarmPermissions.NOTIF_ID }.notification
        assertEquals(1, updated.actions.size)
        assertEquals("Allow Lock screen alarms", updated.actions[0].title.toString())

        // Granting the last permission cancels it cleanly.
        assertFalse(
            AlarmPermissions.syncNotification(
                context = context,
                onlyIfActive = true,
                installStamp = stamp,
                statusOverride = allGranted,
            ),
        )
        assertTrue(nm.activeNotifications.none { it.id == AlarmPermissions.NOTIF_ID })
    }

    @Test
    fun dismissedBannerTracksMissingSetAndResetsOnceAllGranted() {
        val stamp = "1.0.20:20:1000"
        val missingFullAndBattery = ReliabilityStatus(true, true, false, false, false)
        val missingOnlyBattery = ReliabilityStatus(true, true, true, false, false)
        val missingExactAndBattery = ReliabilityStatus(true, false, true, false, false)
        val allGranted = ReliabilityStatus(true, true, true, true, false)
        val missingOnlyFull = ReliabilityStatus(true, true, false, true, false)

        assertTrue(AlarmPermissions.shouldShowBanner(context, missingFullAndBattery, stamp))
        AlarmPermissions.dismissBannerForCurrentVersion(context, missingFullAndBattery, stamp)
        assertFalse(AlarmPermissions.shouldShowBanner(context, missingFullAndBattery, stamp))

        // Granting one of the two dismissed permissions should NOT resurrect the banner for the other.
        assertFalse(AlarmPermissions.shouldShowBanner(context, missingOnlyBattery, stamp))

        // Revoking a different permission that wasn't dismissed DOES show the banner again.
        assertTrue(AlarmPermissions.shouldShowBanner(context, missingExactAndBattery, stamp))

        // Reaching all-granted resets the dismissal record so a later revocation re-prompts.
        AlarmPermissions.syncNotification(context, installStamp = stamp, statusOverride = allGranted)
        assertTrue(AlarmPermissions.shouldShowBanner(context, missingOnlyFull, stamp))
    }

    @Test
    fun settingsScreenFocusPermissionsOpensPermissionsAndConsumesFlag() {
        var consumed = 0
        compose.setContent {
            MeeqatTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    reliability = ReliabilityStatus(true, true, false, true, false),
                    updaterState = UpdaterUiState.Idle,
                    hasSavedToken = false,
                    focusUpdates = false,
                    focusPermissions = true,
                    onPermissionsFocusConsumed = { consumed++ },
                    onRefreshReliability = {},
                    onOpenLocation = {},
                    onSelectTheme = {},
                    onSelectLayout = {},
                    onUpdateSettings = {},
                    onUpdatePrayerNotification = { _, _ -> },
                    onToggleSilentMode = {},
                    onImportCustomAudio = {},
                    onSetLanguage = {},
                    onTestAlarm5s = {},
                    onTestAthan5s = {},
                    onSaveGithubToken = {},
                    onCheckUpdatesNow = {},
                    onDownloadUpdate = {},
                    bottomPadding = 80.dp,
                )
            }
        }

        compose.waitForIdle()
        assertEquals(1, consumed)
        compose.onNodeWithText("Alarm permissions").assertIsDisplayed()
        compose.onNodeWithText("Lock screen alarms").assertIsDisplayed()
    }
}
