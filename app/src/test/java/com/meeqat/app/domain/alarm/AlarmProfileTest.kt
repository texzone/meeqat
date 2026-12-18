package com.meeqat.app.domain.alarm

import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToLong

class AlarmProfileTest {
    private val date = LocalDate.of(2026, 12, 21)
    private val day = PrayerCalculationEngine.calculateDay(date, AppSettings())
    private val tomorrow = PrayerCalculationEngine.calculateDay(date.plusDays(1), AppSettings())

    @Test
    fun profilesUseTheStartAndEndOfEachPrayerWindow() {
        for (prayer in PrayerType.obligatoryPrayers) {
            for (endMode in IshaWindowEndMode.entries) {
                val window = PrayerAlarmCalculator.resolveWindow(prayer, day, tomorrow, endMode)
                val duration = Duration.between(window.start, window.end).toMillis()
                for (profile in AlarmProfile.entries) {
                    val rule = profile.applyTo(PrayerAlarmRule(prayer = prayer))
                    val event = PrayerAlarmCalculator.evaluateForDay(rule, day, tomorrow, endMode)
                    val minutes = when (profile) {
                        AlarmProfile.PUNCTUAL -> 15L
                        AlarmProfile.BALANCED -> (duration * 0.50 / 60_000).roundToLong()
                        AlarmProfile.DELAYED -> (duration * 0.80 / 60_000).roundToLong()
                    }
                    assertEquals(window.start.plusSeconds(minutes * 60), event.triggerAt)
                    if (prayer == PrayerType.FAJR) {
                        assertTrue(event.triggerAt > day.fajr)
                        assertTrue(event.triggerAt < day.sunrise)
                    }
                }
            }
        }
    }

    @Test
    fun freshInstallDoesNotSendAnEarlyFajrReminder() {
        val config = AppSettings().prayerNotifications.getValue(PrayerType.FAJR)
        assertTrue(config.athanAlertEnabled)
        assertTrue(!config.reminderEnabled)
    }

    @Test
    fun shortFajrWindowsKeepAllThreePresetsBeforeSunrise() {
        for (minutes in listOf(2L, 10L, 15L)) {
            val short = day.copy(sunrise = day.fajr.plusSeconds(minutes * 60))
            AlarmProfile.entries.forEach { profile ->
                val rule = profile.applyTo(PrayerAlarmRule(prayer = PrayerType.FAJR))
                val event = PrayerAlarmCalculator.evaluateForDay(rule, short, tomorrow, IshaWindowEndMode.NEXT_FAJR)
                assertTrue(event.triggerAt > short.fajr && event.triggerAt < short.sunrise)
            }
        }
    }
}
