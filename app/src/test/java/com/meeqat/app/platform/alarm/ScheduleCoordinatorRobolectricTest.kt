package com.meeqat.app.platform.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.location.OfflineCityDatabase
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScheduleCoordinatorRobolectricTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun schedulesNativeAlarmClockAndCancelsStaleAlarmsWithoutDuplicates() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = Shadows.shadowOf(am)

        val settings = AppSettings(
            location = LocationConfig("New York, NY", 40.7128, -74.0060, "America/New_York", false, "US"),
            calculationMethod = CalculationMethodOption.NORTH_AMERICA,
            alarmsMasterEnabled = true,
        )
        val now = LocalDate.of(2026, 6, 15).atTime(3, 0).atZone(ZoneId.of("America/New_York")).toInstant()

        val rules = listOf(
            PrayerAlarmRule(id = 1, prayer = PrayerType.FAJR, enabled = true, timingMode = AlarmTimingMode.MINUTES_BEFORE_END, value = 20),
            PrayerAlarmRule(id = 2, prayer = PrayerType.ASR, enabled = true, timingMode = AlarmTimingMode.PERCENT_ELAPSED, value = 70),
        )

        val summary1 = ScheduleCoordinator.rescheduleWithState(context, settings, rules, now)
        assertEquals(2, summary1.scheduledAlarmCount)
        assertTrue(summary1.scheduledNotificationCount >= 6)
        assertNotNull(am.nextAlarmClock)

        // Turning off all alarms must cancel existing AlarmClock entries cleanly (zero orphans)
        val summary2 = ScheduleCoordinator.rescheduleWithState(context, settings.copy(alarmsMasterEnabled = false), rules, now)
        assertEquals(0, summary2.scheduledAlarmCount)
        assertNull(am.nextAlarmClock)
    }

    @Test
    fun directBootSnapshotStoreRoundTripsSettingsAndRules() {
        val settings = AppSettings(
            location = LocationConfig("Edmonton, AB", 53.5461, -113.4938, "America/Edmonton", false, "CA"),
            calculationMethod = CalculationMethodOption.EDMONTON,
        )
        val rules = listOf(
            PrayerAlarmRule(id = 7, prayer = PrayerType.FAJR, enabled = true, timingMode = AlarmTimingMode.PERCENT_ELAPSED, value = 75, label = "Wake"),
        )
        DirectBootSnapshotStore.save(context, settings, rules)
        val loaded = DirectBootSnapshotStore.load(context)
        assertNotNull(loaded)
        assertEquals("Edmonton, AB", loaded!!.settings.location.name)
        assertEquals(CalculationMethodOption.EDMONTON, loaded.settings.calculationMethod)
        assertEquals(1, loaded.alarmRules.size)
        assertEquals(75, loaded.alarmRules[0].value)
    }

    @Test
    fun offlineCityDatabaseSearchesAndReverseGeocodesCompletelyOffline() = runTest {
        val db = OfflineCityDatabase(context)
        val makkahResults = db.searchCities("Mecca", limit = 10)
        assertTrue("Expected offline city results for Mecca", makkahResults.isNotEmpty())
        assertTrue(makkahResults.any { it.countryCode == "SA" })

        val rev = db.reverseGeocode(40.7128, -74.0060)
        assertNotNull(rev)
        assertEquals("US", rev!!.countryCode)
        assertEquals("America/New_York", rev.timeZoneId)
    }
}
