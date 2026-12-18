package com.meeqat.app.domain.alarm

import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.DailyPrayerTimes
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.ResolvedAlarmOccurrence
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

object PrayerAlarmCalculator {

    data class PrayerWindow(
        val start: Instant,
        val end: Instant,
        val usedFallbackIshaEnd: Boolean = false,
    )

    fun resolveWindow(
        prayer: PrayerType,
        dayTimes: DailyPrayerTimes,
        nextDayTimes: DailyPrayerTimes,
        ishaEndMode: IshaWindowEndMode,
    ): PrayerWindow = when (prayer) {
        PrayerType.FAJR -> PrayerWindow(dayTimes.fajr, dayTimes.sunrise)
        PrayerType.SUNRISE -> PrayerWindow(dayTimes.sunrise, dayTimes.dhuhr)
        PrayerType.DHUHR -> PrayerWindow(dayTimes.dhuhr, dayTimes.asr)
        PrayerType.ASR -> PrayerWindow(dayTimes.asr, dayTimes.maghrib)
        PrayerType.MAGHRIB -> PrayerWindow(dayTimes.maghrib, dayTimes.isha)
        PrayerType.QIYAM -> PrayerWindow(dayTimes.lastThirdOfTheNight, nextDayTimes.fajr)
        PrayerType.ISHA -> {
            if (ishaEndMode == IshaWindowEndMode.ISLAMIC_MIDNIGHT) {
                val midnight = dayTimes.middleOfTheNight
                if (midnight.isAfter(dayTimes.isha)) {
                    PrayerWindow(dayTimes.isha, midnight, usedFallbackIshaEnd = false)
                } else {
                    PrayerWindow(dayTimes.isha, nextDayTimes.fajr, usedFallbackIshaEnd = true)
                }
            } else {
                PrayerWindow(dayTimes.isha, nextDayTimes.fajr, usedFallbackIshaEnd = false)
            }
        }
    }

    fun evaluateForDay(
        rule: PrayerAlarmRule,
        dayTimes: DailyPrayerTimes,
        nextDayTimes: DailyPrayerTimes,
        ishaEndMode: IshaWindowEndMode,
        zoneId: ZoneId = dayTimes.zoneId,
    ): ResolvedAlarmOccurrence {
        val window = resolveWindow(rule.prayer, dayTimes, nextDayTimes, ishaEndMode)
        val startMs = window.start.toEpochMilli()
        val endMs = window.end.toEpochMilli().coerceAtLeast(startMs)
        val durationMs = (endMs - startMs).coerceAtLeast(0L)

        var clamped = false
        val triggerMs: Long = when (rule.timingMode) {
            AlarmTimingMode.MINUTES_BEFORE_END -> {
                val minutes = rule.value.coerceIn(1, 360)
                val raw = endMs - minutes * 60_000L
                if (raw < startMs) {
                    clamped = true
                    startMs
                } else {
                    raw
                }
            }

            AlarmTimingMode.PERCENT_ELAPSED -> {
                val pct = rule.value.coerceIn(1, 99)
                val offsetMs = (durationMs.toDouble() * pct) / 100.0
                val roundedOffsetMs = (offsetMs / 60_000.0).roundToLong() * 60_000L
                (startMs + roundedOffsetMs).coerceIn(startMs, endMs)
            }

            AlarmTimingMode.OFFSET_FROM_START -> {
                val signedMinutes = rule.value.coerceIn(-180, 180)
                startMs + signedMinutes * 60_000L
            }
        }

        // Very short adjusted Fajr windows can end before +15 min, or round to sunrise.
        // Bound presets to the last full minute in the window. Keep manual offsets available.
        val lastMinute = (endMs - 60_000L).coerceAtLeast(startMs)
        val bounded = when {
            rule.prayer == PrayerType.FAJR && AlarmProfile.entries.any { it.matches(rule) } ->
                triggerMs.coerceIn(startMs, lastMinute)
            rule.prayer == PrayerType.QIYAM -> triggerMs.coerceAtMost(lastMinute)
            else -> triggerMs
        }
        val triggerAt = Instant.ofEpochMilli(bounded)
        val ringLocalDate = triggerAt.atZone(zoneId).toLocalDate()

        return ResolvedAlarmOccurrence(
            rule = rule,
            triggerAt = triggerAt,
            windowStart = window.start,
            windowEnd = window.end,
            prayerLocalDate = dayTimes.localDate,
            ringLocalDate = ringLocalDate,
            wasClampedToStart = clamped,
            usedFallbackIshaEnd = window.usedFallbackIshaEnd,
        )
    }

    fun findNextOccurrence(
        rule: PrayerAlarmRule,
        settings: AppSettings,
        now: Instant = Instant.now(),
        maxDaysAhead: Int = 14,
        dayTimesCache: MutableMap<LocalDate, DailyPrayerTimes> = mutableMapOf(),
    ): ResolvedAlarmOccurrence? {
        if (!rule.enabled || rule.weekdayMask == WeekdayMask.EMPTY) return null
        val zoneId = settings.location.zoneId
        val today = now.atZone(zoneId).toLocalDate()

        fun dayFor(date: LocalDate): DailyPrayerTimes =
            dayTimesCache.getOrPut(date) { PrayerCalculationEngine.calculateDay(date, settings) }

        for (offset in -1..maxDaysAhead) {
            val prayerDate = today.plusDays(offset.toLong())
            val dayTimes = dayFor(prayerDate)
            val nextDayTimes = dayFor(prayerDate.plusDays(1))
            val occ = evaluateForDay(rule, dayTimes, nextDayTimes, settings.ishaWindowEndMode, zoneId)
            if (occ.triggerAt.isAfter(now) && WeekdayMask.isEnabled(rule.weekdayMask, occ.ringLocalDate.dayOfWeek)) {
                return occ
            }
        }
        return null
    }

    fun findNextOccurrences(
        rules: List<PrayerAlarmRule>,
        settings: AppSettings,
        now: Instant = Instant.now(),
    ): List<ResolvedAlarmOccurrence> {
        if (!settings.alarmsMasterEnabled) return emptyList()
        val cache = mutableMapOf<LocalDate, DailyPrayerTimes>()
        return rules
            .filter { it.enabled && it.weekdayMask != WeekdayMask.EMPTY }
            .mapNotNull { findNextOccurrence(it, settings, now, dayTimesCache = cache) }
            .sortedBy { it.triggerAt }
    }

    fun describeRuleShort(rule: PrayerAlarmRule): String = when (rule.timingMode) {
        AlarmTimingMode.MINUTES_BEFORE_END -> {
            val end = when (rule.prayer) {
                PrayerType.QIYAM -> "Fajr"
                PrayerType.FAJR -> "sunrise"
                else -> "end"
            }
            "${rule.value.coerceIn(1, 360)} min before $end"
        }
        AlarmTimingMode.PERCENT_ELAPSED -> "${rule.value.coerceIn(1, 99)}% elapsed"
        AlarmTimingMode.OFFSET_FROM_START -> when {
            rule.value == 0 && rule.prayer == PrayerType.QIYAM -> "Start of the last third"
            rule.value == 0 -> "At prayer start"
            rule.value < 0 -> "${-rule.value} min before start"
            else -> "${rule.value} min after start"
        }
    }
}
