package com.meeqat.app.domain.model

import androidx.annotation.StringRes
import com.meeqat.app.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

enum class AlarmBackground(@StringRes val label: Int) {
    PRAYER(R.string.alarm_prayer_theme),
    CLASSIC(R.string.alarm_classic),
    PHOTO(R.string.wall_photo),
    SKY(R.string.alarm_choose_sky);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.name == key } ?: PRAYER
    }
}

enum class AlarmTimingMode(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    MINUTES_BEFORE_END("minutes_before_end", R.string.alarm_mode_before_end),
    PERCENT_ELAPSED("percent_elapsed", R.string.alarm_mode_percent_elapsed),
    OFFSET_FROM_START("offset_from_start", R.string.alarm_mode_from_start);

    companion object {
        fun fromStorageKey(key: String?): AlarmTimingMode =
            entries.firstOrNull { it.storageKey == key } ?: MINUTES_BEFORE_END
    }
}

/** A profile is a preset for the first alarm of each obligatory prayer. */
enum class AlarmProfile(
    @StringRes val titleRes: Int,
    val mode: AlarmTimingMode,
    val value: Int,
) {
    PUNCTUAL(R.string.punctual, AlarmTimingMode.OFFSET_FROM_START, 15),
    BALANCED(R.string.balanced, AlarmTimingMode.PERCENT_ELAPSED, 50),
    DELAYED(R.string.delayed, AlarmTimingMode.PERCENT_ELAPSED, 80);

    fun applyTo(rule: PrayerAlarmRule) =
        if (rule.prayer.isObligatory) rule.copy(enabled = true, timingMode = mode, value = value) else rule

    fun matches(rule: PrayerAlarmRule) = rule.timingMode == mode && rule.value == value

    companion object {
        fun selected(rules: List<PrayerAlarmRule>): AlarmProfile? {
            val primary = PrayerType.obligatoryPrayers.map { prayer ->
                rules.firstOrNull { it.prayer == prayer } ?: return null
            }
            return entries.firstOrNull { profile -> primary.all(profile::matches) }
        }
    }
}

enum class IshaWindowEndMode(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    NEXT_FAJR("next_fajr", R.string.isha_end_next_fajr),
    ISLAMIC_MIDNIGHT("islamic_midnight", R.string.isha_end_midnight);

    companion object {
        fun fromStorageKey(key: String?): IshaWindowEndMode =
            entries.firstOrNull { it.storageKey == key } ?: NEXT_FAJR
    }
}

object WeekdayMask {
    const val ALL = 0b1111111
    const val EMPTY = 0

    fun bitFor(dayOfWeek: DayOfWeek): Int {
        val sundayZero = dayOfWeek.value % 7
        return 1 shl sundayZero
    }

    fun isEnabled(mask: Int, dayOfWeek: DayOfWeek): Boolean = (mask and bitFor(dayOfWeek)) != 0

    fun isEnabledIndex(mask: Int, sundayZeroIndex: Int): Boolean =
        sundayZeroIndex in 0..6 && (mask and (1 shl sundayZeroIndex)) != 0

    fun toggleIndex(mask: Int, sundayZeroIndex: Int): Int =
        if (sundayZeroIndex in 0..6) mask xor (1 shl sundayZeroIndex) else mask
}

// Zero preserves one delivery per scheduled occurrence, including for existing installs.
const val DEFAULT_REPEAT_MINUTES = 5
const val MAX_REPEAT_MINUTES = 1440

data class AlarmDefaults(val weekdayMask: Int = WeekdayMask.ALL, val repeatMinutes: Int = 0) {
    init {
        require(weekdayMask in 1..WeekdayMask.ALL)
        require(repeatMinutes in 0..MAX_REPEAT_MINUTES)
    }

    fun newRule(prayer: PrayerType) =
        PrayerAlarmRule(prayer = prayer, weekdayMask = weekdayMask, repeatMinutes = repeatMinutes)
}

data class PrayerAlarmRule(
    val id: Long = 0L,
    val prayer: PrayerType,
    val enabled: Boolean = false,
    val timingMode: AlarmTimingMode = AlarmTimingMode.OFFSET_FROM_START,
    val value: Int = if (prayer.isObligatory) 15 else 0,
    val weekdayMask: Int = WeekdayMask.ALL,
    val sound: MeeqatSound? = null,
    val playbackDuration: AlarmPlaybackDuration? = null,
    val vibrate: Boolean = true,
    val crescendo: Boolean = true,
    val snoozeMinutes: Int = 5,
    val label: String = "",
    val repeatMinutes: Int = 0,
)

data class ResolvedAlarmOccurrence(
    val rule: PrayerAlarmRule,
    val triggerAt: Instant,
    val windowStart: Instant,
    val windowEnd: Instant,
    val prayerLocalDate: LocalDate,
    val ringLocalDate: LocalDate,
    val wasClampedToStart: Boolean,
    val usedFallbackIshaEnd: Boolean,
) {
    val windowFraction: Float
        get() {
            val total = (windowEnd.toEpochMilli() - windowStart.toEpochMilli()).coerceAtLeast(1L)
            val offset = triggerAt.toEpochMilli() - windowStart.toEpochMilli()
            return (offset.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
        }
}
