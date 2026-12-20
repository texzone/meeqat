package com.meeqat.app.domain.alarm

import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class PrayerAlarmCalculatorTest {

    private val nySettings = AppSettings(
        location = LocationConfig(
            name = "New York, NY",
            latitude = 40.7128,
            longitude = -74.0060,
            timeZoneId = "America/New_York",
            countryCode = "US",
        ),
        calculationMethod = CalculationMethodOption.NORTH_AMERICA,
        alarmsMasterEnabled = true,
    )

    @Test
    fun skipUsesThePrayerDateForAWeeklyIshaAlarmThatRingsAfterMidnight() {
        val friday = LocalDate.of(2026, 12, 18)
        val rule = PrayerAlarmRule(
            id = 91, prayer = PrayerType.ISHA, enabled = true,
            timingMode = AlarmTimingMode.MINUTES_BEFORE_END, value = 30,
            weekdayMask = WeekdayMask.bitFor(DayOfWeek.FRIDAY),
        )
        val midnight = friday.atStartOfDay(nySettings.location.zoneId).toInstant()
        val original = PrayerAlarmCalculator.findNextOccurrence(rule, nySettings, midnight)!!
        assertEquals(friday.minusDays(1), original.prayerLocalDate)
        assertEquals(friday, original.ringLocalDate)
        val skip = nySettings.copy(skippedAlarmDates = mapOf(rule.id to original.prayerLocalDate))
        assertEquals(friday.plusWeeks(1), PrayerAlarmCalculator.findNextOccurrence(rule, skip, midnight)!!.ringLocalDate)
        assertEquals(original, PrayerAlarmCalculator.findNextOccurrence(rule, skip, midnight, includeSkipped = true))
    }

    @Test
    fun minutesBeforeEndComputesExactInstantAndClampsShortWindows() {
        val date = LocalDate.of(2026, 12, 21)
        val day = PrayerCalculationEngine.calculateDay(date, nySettings)
        val next = PrayerCalculationEngine.calculateDay(date.plusDays(1), nySettings)

        val normalRule = PrayerAlarmRule(
            id = 1,
            prayer = PrayerType.FAJR,
            enabled = true,
            timingMode = AlarmTimingMode.MINUTES_BEFORE_END,
            value = 20,
        )
        val normalOcc = PrayerAlarmCalculator.evaluateForDay(normalRule, day, next, IshaWindowEndMode.NEXT_FAJR)
        assertFalse(normalOcc.wasClampedToStart)
        assertEquals(20L, Duration.between(normalOcc.triggerAt, day.sunrise).toMinutes())

        // Excessive offset (300 min before Sunrise > ~90 min Fajr window) must clamp safely to Fajr start
        val clampedRule = normalRule.copy(value = 300)
        val clampedOcc = PrayerAlarmCalculator.evaluateForDay(clampedRule, day, next, IshaWindowEndMode.NEXT_FAJR)
        assertTrue(clampedOcc.wasClampedToStart)
        assertEquals(day.fajr, clampedOcc.triggerAt)
    }

    @Test
    fun percentElapsedComputesExact70PercentOfPrayerWindow() {
        val date = LocalDate.of(2026, 6, 15)
        val day = PrayerCalculationEngine.calculateDay(date, nySettings)
        val next = PrayerCalculationEngine.calculateDay(date.plusDays(1), nySettings)

        val rule = PrayerAlarmRule(
            id = 2,
            prayer = PrayerType.DHUHR,
            enabled = true,
            timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 70,
        )
        val occ = PrayerAlarmCalculator.evaluateForDay(rule, day, next, IshaWindowEndMode.NEXT_FAJR)
        val totalMs = Duration.between(day.dhuhr, day.asr).toMillis()
        val elapsedMs = Duration.between(day.dhuhr, occ.triggerAt).toMillis()
        val actualPct = (elapsedMs.toDouble() / totalMs.toDouble()) * 100.0
        assertEquals(70.0, actualPct, 0.5)
    }

    @Test
    fun percentElapsedAcrossDstFallBack25HourNightUsesTrueUtcDuration() {
        // US DST Fall-Back occurs early Sunday, Nov 1, 2026 (25-hour overnight between Sat Oct 31 Isha -> Sun Nov 1 Fajr)
        val satDate = LocalDate.of(2026, 10, 31)
        val sat = PrayerCalculationEngine.calculateDay(satDate, nySettings)
        val sun = PrayerCalculationEngine.calculateDay(satDate.plusDays(1), nySettings)

        val realNightMin = Duration.between(sat.isha, sun.fajr).toMinutes()
        assertTrue("DST fall-back night should exceed 10 real hours ($realNightMin min)", realNightMin > 600)

        val rule = PrayerAlarmRule(
            id = 3,
            prayer = PrayerType.ISHA,
            enabled = true,
            timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 50,
        )
        val occ = PrayerAlarmCalculator.evaluateForDay(rule, sat, sun, IshaWindowEndMode.NEXT_FAJR)
        val halfRealMin = Duration.between(sat.isha, occ.triggerAt).toMinutes()
        assertEquals(realNightMin / 2.0, halfRealMin.toDouble(), 1.0)
    }

    @Test
    fun ishaWindowEndSwitchesBetweenNextFajrAndIslamicMidnight() {
        val date = LocalDate.of(2026, 4, 15)
        val day = PrayerCalculationEngine.calculateDay(date, nySettings)
        val next = PrayerCalculationEngine.calculateDay(date.plusDays(1), nySettings)

        val rule = PrayerAlarmRule(
            id = 4,
            prayer = PrayerType.ISHA,
            enabled = true,
            timingMode = AlarmTimingMode.MINUTES_BEFORE_END,
            value = 15,
        )
        val nextFajrOcc = PrayerAlarmCalculator.evaluateForDay(rule, day, next, IshaWindowEndMode.NEXT_FAJR)
        val midnightOcc = PrayerAlarmCalculator.evaluateForDay(rule, day, next, IshaWindowEndMode.ISLAMIC_MIDNIGHT)

        assertEquals(next.fajr, nextFajrOcc.windowEnd)
        assertEquals(day.middleOfTheNight, midnightOcc.windowEnd)
        assertTrue(midnightOcc.triggerAt.isBefore(nextFajrOcc.triggerAt))
    }

    @Test
    fun overnightScanAt1AmCatchesYesterdaysPendingIshaAlarm() {
        val zone = ZoneId.of("America/New_York")
        // 1:00 AM on Oct 15 -> yesterday's Isha (Oct 14 ~7:30 PM -> Oct 15 ~5:45 AM) 80% elapsed is ~3:40 AM
        val now1Am = LocalDate.of(2026, 10, 15).atTime(1, 0).atZone(zone).toInstant()
        val rule = PrayerAlarmRule(
            id = 5,
            prayer = PrayerType.ISHA,
            enabled = true,
            timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 80,
        )
        val occ = PrayerAlarmCalculator.findNextOccurrence(rule, nySettings, now1Am)
        assertNotNull(occ)
        assertEquals(LocalDate.of(2026, 10, 14), occ!!.prayerLocalDate)
        assertEquals(LocalDate.of(2026, 10, 15), occ.ringLocalDate)
        assertTrue(occ.triggerAt.isAfter(now1Am))
    }

    @Test
    fun qiyamUsesPreviousNightsLastThirdAndRingingWeekdayUntilFajr() {
        val friday = LocalDate.of(2026, 10, 16)
        val night = PrayerCalculationEngine.calculateDay(friday.minusDays(1), nySettings)
        val dawn = PrayerCalculationEngine.calculateDay(friday, nySettings)
        val rule = PrayerAlarmRule(
            prayer = PrayerType.QIYAM, enabled = true, value = 0,
            weekdayMask = WeekdayMask.bitFor(DayOfWeek.FRIDAY),
        )
        val now = friday.atStartOfDay(nySettings.location.zoneId).toInstant()
        for (mode in IshaWindowEndMode.entries) {
            val settings = nySettings.copy(ishaWindowEndMode = mode)
            val next = PrayerAlarmCalculator.findNextOccurrence(rule, settings, now)!!
            assertEquals(friday, next.ringLocalDate)
            assertEquals(night.lastThirdOfTheNight, next.triggerAt)
            assertEquals(dawn.fajr, next.windowEnd)
            val beforeFajr = rule.copy(timingMode = AlarmTimingMode.MINUTES_BEFORE_END, value = 25)
            assertEquals(dawn.fajr.minusSeconds(25 * 60L),
                PrayerAlarmCalculator.findNextOccurrence(beforeFajr, settings, now)!!.triggerAt)
            assertEquals(friday.plusWeeks(1),
                PrayerAlarmCalculator.findNextOccurrence(rule, settings, next.triggerAt)!!.ringLocalDate)
        }
    }

    @Test
    fun multipleSimultaneousAlarmsOnSamePrayerAndWeekdayMaskWorkTogether() {
        val zone = ZoneId.of("America/New_York")
        val now = LocalDate.of(2026, 5, 11).atTime(1, 0).atZone(zone).toInstant() // Monday 1 AM

        val suhoor = PrayerAlarmRule(
            id = 10,
            prayer = PrayerType.FAJR,
            enabled = true,
            timingMode = AlarmTimingMode.OFFSET_FROM_START,
            value = -45,
            weekdayMask = WeekdayMask.ALL,
        )
        val seventyPct = PrayerAlarmRule(
            id = 11,
            prayer = PrayerType.FAJR,
            enabled = true,
            timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 70,
            weekdayMask = WeekdayMask.ALL,
        )
        val fridayOnly = PrayerAlarmRule(
            id = 12,
            prayer = PrayerType.FAJR,
            enabled = true,
            timingMode = AlarmTimingMode.MINUTES_BEFORE_END,
            value = 10,
            weekdayMask = WeekdayMask.bitFor(DayOfWeek.FRIDAY),
        )

        val resolved = PrayerAlarmCalculator.findNextOccurrences(listOf(suhoor, seventyPct, fridayOnly), nySettings, now)
        assertEquals(3, resolved.size)
        assertEquals(10L, resolved[0].rule.id) // Suhoor soonest
        assertEquals(11L, resolved[1].rule.id) // 70% Fajr second
        assertEquals(12L, resolved[2].rule.id) // Friday-only lands on Friday
        assertEquals(DayOfWeek.FRIDAY, resolved[2].ringLocalDate.dayOfWeek)
    }
}
