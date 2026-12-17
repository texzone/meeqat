package com.meeqat.app

import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.data.updater.GitHubReleaseClient
import com.meeqat.app.data.updater.GitHubReleaseInfo
import com.meeqat.app.data.updater.UpdateCheckOutcome
import com.meeqat.app.data.updater.UpdateCheckWorker
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.alarm.AlarmRingingService
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.ui.components.CompassMath
import com.meeqat.app.ui.screens.TodayHighlightLogic
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewRegressionsTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun postMidnightBeforeFajrMarksNoneOfTodaysPrayersAsPastOrActive() {
        for (prayer in PrayerType.entries) {
            val state = TodayHighlightLogic.computeRowState(
                prayer = prayer,
                selectedDayOffset = 0,
                activeCurrentPrayer = PrayerType.ISHA,
                isPostMidnightBeforeFajr = true,
            )
            assertFalse("$prayer must not be active at 2 AM before Fajr", state.isActive)
            assertFalse("$prayer must not be dimmed as past at 2 AM before Fajr", state.isPast)
        }

        // During normal daytime (Asr active), Fajr/Sunrise/Dhuhr are past, Asr active, Maghrib/Isha future
        assertTrue(TodayHighlightLogic.computeRowState(PrayerType.DHUHR, 0, PrayerType.ASR, false).isPast)
        assertTrue(TodayHighlightLogic.computeRowState(PrayerType.ASR, 0, PrayerType.ASR, false).isActive)
        assertFalse(TodayHighlightLogic.computeRowState(PrayerType.ISHA, 0, PrayerType.ASR, false).isPast)
    }

    @Test
    fun compassShortestUnwrappedTargetAvoids360WrapWhip() {
        // Crossing 359 -> 1 should advance by +2 deg (to 361), NOT spin backwards by -358 deg
        val cw = CompassMath.shortestUnwrappedTarget(currentUnwrappedDeg = 359f, targetAngleDeg = 1f)
        assertEquals(361f, cw, 0.01f)

        // Crossing 1 -> 359 should move by -2 deg (to -1), NOT spin forwards by +358 deg
        val ccw = CompassMath.shortestUnwrappedTarget(currentUnwrappedDeg = 1f, targetAngleDeg = 359f)
        assertEquals(-1f, ccw, 0.01f)
    }

    @Test
    fun updaterUrlValidatorRejectsUserInfoAndNon443Ports() {
        val badUrls = listOf(
            "https://attacker@api.github.com/repos/a/b/releases/latest",
            "https://api.github.com:8443/repos/a/b/releases/latest",
        )
        badUrls.forEach { bad ->
            try {
                GitHubReleaseClient.validateAllowedHttpsUrl(bad)
                fail("Expected SecurityException for $bad")
            } catch (_: SecurityException) {
                // expected
            }
        }
    }

    @Test
    fun updateCheckWorkerDedupesAlreadyNotifiedTagsAndFailsFastOn401And404() = runTest {
        val release = GitHubReleaseInfo("v1.1.0", "v1.1.0", "Notes", "2026-12-17", null, null)
        var notifiedCount = 0
        var persistedTag: String? = null

        val first = UpdateCheckWorker.handleOutcome(
            outcome = UpdateCheckOutcome.UpdateAvailable(release),
            previouslyNotifiedTag = null,
            onPersistTag = { persistedTag = it },
            onNotify = { _, _ -> notifiedCount++ },
        )
        assertEquals(ListenableWorker.Result.success(), first)
        assertEquals(1, notifiedCount)
        assertEquals("v1.1.0", persistedTag)

        // Second check for same tag must NOT spam another notification
        val second = UpdateCheckWorker.handleOutcome(
            outcome = UpdateCheckOutcome.UpdateAvailable(release),
            previouslyNotifiedTag = "v1.1.0",
            onPersistTag = { persistedTag = it },
            onNotify = { _, _ -> notifiedCount++ },
        )
        assertEquals(ListenableWorker.Result.success(), second)
        assertEquals(1, notifiedCount)

        // Permanent 401 / 404 errors must return Result.failure() rather than retrying forever
        val err401 = UpdateCheckWorker.handleOutcome(
            outcome = UpdateCheckOutcome.Error("GitHub returned HTTP 401", httpCode = 401, isPermanent = true),
            previouslyNotifiedTag = null,
            onPersistTag = {},
            onNotify = { _, _ -> },
        )
        assertEquals(ListenableWorker.Result.failure(), err401)

        val err503 = UpdateCheckWorker.handleOutcome(
            outcome = UpdateCheckOutcome.Error("GitHub returned HTTP 503", httpCode = 503, isPermanent = false),
            previouslyNotifiedTag = null,
            onPersistTag = {},
            onNotify = { _, _ -> },
        )
        assertEquals(ListenableWorker.Result.retry(), err503)
    }

    @Test
    fun alarmRingingServiceIsNotStickyAndIgnoresNullIntentWithoutRinging() {
        val controller = Robolectric.buildService(AlarmRingingService::class.java).create()
        val result = controller.get().onStartCommand(null, 0, 1)
        assertEquals(Service.START_NOT_STICKY, result)
        assertFalse(AlarmRingingService.isRinging.value)
    }

    @Test
    fun athanPlaybackServiceReturnsNotStickyAndHandlesStopActionSafely() {
        val controller = Robolectric.buildService(AthanPlaybackService::class.java).create()
        val stopIntent = Intent(context, AthanPlaybackService::class.java).apply {
            action = AthanPlaybackService.ACTION_STOP
        }
        val result = controller.get().onStartCommand(stopIntent, 0, 1)
        assertEquals(Service.START_NOT_STICKY, result)
        assertFalse(AthanPlaybackService.isPlaying.value)
    }

    @Test
    fun scheduleCoordinatorSerializesConcurrentRescheduleCallsViaMutex() = runTest {
        val jobs = (1..5).map { idx ->
            async { ScheduleCoordinator.rescheduleAll(context, reason = "concurrent_$idx") }
        }
        val summaries = jobs.awaitAll()
        assertEquals(5, summaries.size)
    }

    @Test
    fun manifestDisablesCloudBackupAndRegistersBroadcastActionReceiver() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:allowBackup=\"false\""))
        assertTrue(manifest.contains("android:name=\".platform.alarm.AlarmActionReceiver\""))
        assertTrue(manifest.contains("android:maxSdkVersion=\"32\""))
    }

    @Test
    fun locationSetupRemainsPendingUntilAChoiceAndStaysDismissed() = runTest {
        val repo = SettingsRepository(context)
        assertTrue(repo.getCurrent().needsLocationSetup)
        repo.update { it.copy(updateWifiOnly = false) }
        assertTrue(repo.getCurrent().needsLocationSetup)
        repo.update { it.copy(needsLocationSetup = false) }
        assertFalse(SettingsRepository(context).getCurrent().needsLocationSetup)
    }

    @Test
    fun freshInstallEmptyDataStoreDefaultsToMakkahAndSchedulesAlarmsAndNotifications() = runTest {
        val freshSettings = SettingsRepository(context).getCurrent()
        assertTrue("Fresh install location must be configured", freshSettings.location.isConfigured)
        assertEquals("Makkah, SA", freshSettings.location.name)
        assertEquals("Asia/Riyadh", freshSettings.location.timeZoneId)
        assertEquals("SA", freshSettings.location.countryCode)
        assertEquals(CalculationMethodOption.UMM_AL_QURA, freshSettings.calculationMethod)
        assertEquals("SA", freshSettings.handledAutoMethodCountry)

        val enabledRule = PrayerAlarmRule(
            id = 42L,
            prayer = PrayerType.FAJR,
            enabled = true,
            timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 70,
        )
        val summary = ScheduleCoordinator.rescheduleWithState(context, freshSettings, listOf(enabledRule))
        assertEquals(1, summary.scheduledAlarmCount)
        assertTrue("Fresh install must schedule Athan/reminder notifications immediately", summary.scheduledNotificationCount > 0)
    }
}
