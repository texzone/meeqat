package com.meeqat.app.widget

import android.content.Context
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.PrayerSchedule
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PrayerWidgetsTest {
    private val date = LocalDate.of(2026, 3, 7)
    private val settings = AppSettings(
        location = LocationConfig("New York", 40.71, -74.01, "America/New_York"),
        customNames = mapOf(PrayerType.DHUHR to "Zuhr"),
        prayerNotifications = mapOf(PrayerType.ASR to PerPrayerNotificationConfig(timeAdjustmentMinutes = 13)),
    )
    private val today = PrayerCalculationEngine.calculateDay(date, settings)
    private val tomorrow = PrayerCalculationEngine.calculateDay(date.plusDays(1), settings)

    @Test
    fun eachTimerRollsAtItsOwnStartAndRefreshesAtLocalMidnight() {
        val before = PrayerSchedule(settings, today.fajr.minusSeconds(1))
        assertEquals(today.fajr, before.refreshAt)
        assertEquals(PrayerType.FAJR, before.upcoming)
        val morning = PrayerSchedule(settings, today.fajr)
        assertEquals(tomorrow.fajr, morning.starts[PrayerType.FAJR])
        assertEquals(today.sunrise, morning.refreshAt)
        assertEquals(PrayerType.DHUHR, morning.upcoming)
        assertEquals(today.asr, morning.starts[PrayerType.ASR])
        val evening = PrayerSchedule(settings, today.isha)
        assertEquals(date.plusDays(1).atStartOfDay(settings.location.zoneId).toInstant(), evening.refreshAt)
        assertEquals(PrayerType.obligatoryPrayers.associateWith(tomorrow::timeFor), evening.starts)
        assertTrue(Duration.between(today.fajr, tomorrow.fajr) != Duration.ofHours(24))
        val midnight = PrayerSchedule(settings, evening.refreshAt)
        assertEquals(evening.starts, midnight.starts)
        assertEquals(tomorrow.fajr, midnight.refreshAt)
    }

    @Test
    fun compactAndDailyWidgetsUseTheActivePeriodAndNextTransition() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schedule = PrayerSchedule(settings, today.isha)
        for (layout in listOf(R.layout.widget_small, R.layout.widget_medium)) {
            val root = PrayerWidgets.render(context, layout, schedule).apply(context, FrameLayout(context))
            assertTrue(root.findViewById<TextView>(R.id.widget_label).text.contains("Fajr"))
            val timer = root.findViewById<Chronometer>(R.id.widget_remaining)
            assertEquals(Duration.between(today.isha, tomorrow.fajr).toMillis(), timer.base - schedule.elapsedAtCalculation)
            if (layout == R.layout.widget_small) {
                assertTrue(root.findViewById<TextView>(R.id.widget_current).text.contains("Isha"))
            } else {
                val morning = root.findViewById<LinearLayout>(R.id.widget_prayers)
                val evening = root.findViewById<LinearLayout>(R.id.widget_evening)
                assertEquals(3, morning.childCount)
                assertEquals("Sunrise", morning.getChildAt(1).findViewById<TextView>(R.id.widget_label).text.toString())
                assertEquals(3, evening.childCount)
            }
        }
    }

    @Test
    fun stripUsesFiveNativeCountdownsPairedWithTheirLocalStartTimes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schedule = PrayerSchedule(settings, today.sunrise)
        val root = PrayerWidgets.render(context, R.layout.widget_strip, schedule).apply(context, FrameLayout(context))
        val row = root.findViewById<LinearLayout>(R.id.widget_prayers)
        assertEquals(5, row.childCount)
        val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(schedule.zone)
        PrayerType.obligatoryPrayers.forEachIndexed { index, prayer ->
            val cell = row.getChildAt(index)
            val start = schedule.starts.getValue(prayer)
            val name = settings.customNameOrNull(prayer) ?: context.getString(prayer.labelRes)
            assertEquals(name, cell.findViewById<TextView>(R.id.widget_label).text.toString())
            assertEquals(clock.format(start), cell.findViewById<TextView>(R.id.widget_time).text.toString())
            assertEquals(if (index == 0) "+1" else "", cell.findViewById<TextView>(R.id.widget_icon_space).text.toString())
            val timer = cell.findViewById<Chronometer>(R.id.widget_remaining)
            assertTrue(timer.isCountDown)
            assertEquals(Duration.between(schedule.now, start).toMillis(), timer.base - schedule.elapsedAtCalculation)
        }
    }
}
