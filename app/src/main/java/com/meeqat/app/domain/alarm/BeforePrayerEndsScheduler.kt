package com.meeqat.app.domain.alarm

import androidx.annotation.StringRes
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import java.time.Instant
import java.time.LocalDate

/**
 * How scheduled prayer alarms are presented when they trigger.
 */
enum class AlarmDeliveryMode(
    val storageKey: String,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
) {
    FULL_SCREEN_ALARM("alarm", R.string.alarm_delivery_fullscreen, R.string.alarm_delivery_fullscreen_desc),
    POPUP_NOTIFICATION("notification", R.string.alarm_delivery_notification, R.string.alarm_delivery_notification_desc);

    companion object {
        fun fromStorageKey(key: String?): AlarmDeliveryMode =
            entries.firstOrNull { it.storageKey == key } ?: FULL_SCREEN_ALARM
    }
}

/**
 * Prayer boundaries eligible for "Before Prayer Ends" pop-up reminders (matching Athan-Utility#17).
 */
enum class BeforePrayerEndsTarget(
    val bitIndex: Int,
    val storageKey: String,
) {
    FAJR(0, "fajr"),
    SUNRISE(1, "sunrise"),      // Fajr ends
    DHUHR(2, "dhuhr"),
    ASR(3, "asr"),              // Dhuhr ends
    MAGHRIB(4, "maghrib"),      // Asr ends
    ISHA(5, "isha"),            // Maghrib ends
    MIDNIGHT(6, "midnight");    // Isha ends (Islamic midnight)

    val bitMask: Int get() = 1 shl bitIndex

    val incomingPrayer: PrayerType?
        get() = when (this) {
            FAJR -> PrayerType.FAJR
            SUNRISE -> PrayerType.SUNRISE
            DHUHR -> PrayerType.DHUHR
            ASR -> PrayerType.ASR
            MAGHRIB -> PrayerType.MAGHRIB
            ISHA -> PrayerType.ISHA
            MIDNIGHT -> null
        }

    val endingPrayer: PrayerType?
        get() = when (this) {
            SUNRISE -> PrayerType.FAJR
            ASR -> PrayerType.DHUHR
            MAGHRIB -> PrayerType.ASR
            ISHA -> PrayerType.MAGHRIB
            MIDNIGHT -> PrayerType.ISHA
            FAJR, DHUHR -> null
        }

    companion object {
        const val ALL_MASK = 0b1111111
    }
}

/**
 * Configurable repeating pop-up reminders before a prayer window ends (inspired by Athan-Utility PR #17).
 */
data class BeforePrayerEndsConfig(
    val enabled: Boolean = false,
    val leadMinutes: Int = 15,
    val repeatEnabled: Boolean = false,
    val repeatIntervalMinutes: Int = 5,
    val enabledTargetsMask: Int = BeforePrayerEndsTarget.ALL_MASK,
    val playSound: Boolean = true,
) {
    val clampedLeadMinutes: Int get() = leadMinutes.coerceIn(LEAD_RANGE)
    val clampedRepeatInterval: Int get() = repeatIntervalMinutes.coerceIn(REPEAT_RANGE)
    val sanitizedTargetsMask: Int get() = enabledTargetsMask and BeforePrayerEndsTarget.ALL_MASK
    val effectiveRepeatInterval: Int get() = if (repeatEnabled) clampedRepeatInterval else 0

    fun isTargetEnabled(target: BeforePrayerEndsTarget): Boolean =
        (sanitizedTargetsMask and target.bitMask) != 0

    fun withTarget(target: BeforePrayerEndsTarget, on: Boolean): BeforePrayerEndsConfig {
        val nextMask = if (on) sanitizedTargetsMask or target.bitMask else sanitizedTargetsMask and target.bitMask.inv()
        return copy(
            enabled = if (nextMask == 0) false else enabled,
            enabledTargetsMask = nextMask,
        )
    }

    val previewOffsets: List<Int>
        get() = BeforePrayerEndsScheduler.reminderOffsets(
            leadMinutes = clampedLeadMinutes,
            repeatIntervalMinutes = effectiveRepeatInterval,
            maxGapMinutes = null,
        )

    companion object {
        val LEAD_RANGE = 1..120
        val REPEAT_RANGE = 1..60
        val LEAD_PRESETS = listOf(15, 20, 25, 30)
        val REPEAT_PRESETS = listOf(5, 10, 15)
    }
}

data class BeforePrayerEndsEvent(
    val target: BeforePrayerEndsTarget,
    val prayerLocalDate: LocalDate,
    val fireAt: Instant,
    val targetTime: Instant,
    val minutesRemaining: Int,
) {
    val identifier: String
        get() = "meeqat_bpe_${target.storageKey}_${prayerLocalDate}_$minutesRemaining"
}

/**
 * Deterministic scheduler for "Before Prayer Ends" single or repeating pop-up reminders.
 */
object BeforePrayerEndsScheduler {

    /**
     * Computes reminder offsets (minutes before target boundary) starting at [leadMinutes]
     * and stepping down by [repeatIntervalMinutes] until reaching 0. `repeatIntervalMinutes <= 0` fires once.
     */
    fun reminderOffsets(
        leadMinutes: Int,
        repeatIntervalMinutes: Int,
        maxGapMinutes: Int?,
    ): List<Int> {
        if (leadMinutes <= 0) return emptyList()
        var effectiveLead = leadMinutes.coerceIn(BeforePrayerEndsConfig.LEAD_RANGE)
        if (maxGapMinutes != null && maxGapMinutes > 0 && effectiveLead >= maxGapMinutes) {
            effectiveLead = (maxGapMinutes - 1).coerceAtLeast(1)
        }
        if (repeatIntervalMinutes <= 0) return listOf(effectiveLead)
        val step = repeatIntervalMinutes.coerceIn(BeforePrayerEndsConfig.REPEAT_RANGE)
        val offsets = mutableListOf<Int>()
        var current = effectiveLead
        while (current > 0) {
            offsets.add(current)
            current -= step
        }
        return offsets
    }

    /**
     * Generates upcoming chronological notification events starting from yesterday (so yesterday's
     * Islamic midnight falling after 12:00 AM today is never missed) through [horizonDays] ahead.
     */
    fun upcomingEvents(
        config: BeforePrayerEndsConfig,
        settings: AppSettings,
        now: Instant = Instant.now(),
        horizonDays: Int = 2,
        maxEvents: Int = 48,
    ): List<BeforePrayerEndsEvent> {
        if (!config.enabled || config.sanitizedTargetsMask == 0 || !settings.location.isConfigured) {
            return emptyList()
        }

        val zone = settings.location.zoneId
        val today = now.atZone(zone).toLocalDate()
        val repeatInterval = config.effectiveRepeatInterval
        val events = mutableListOf<BeforePrayerEndsEvent>()

        for (dayOffset in -1..horizonDays.coerceAtLeast(0)) {
            val date = today.plusDays(dayOffset.toLong())
            val dayTimes = PrayerCalculationEngine.calculateDay(date, settings)

            for (target in BeforePrayerEndsTarget.entries) {
                if (!config.isTargetEnabled(target)) continue
                val targetTime: Instant
                val maxGapMinutes: Int?
                when (target) {
                    BeforePrayerEndsTarget.FAJR -> {
                        targetTime = dayTimes.fajr
                        maxGapMinutes = null
                    }
                    BeforePrayerEndsTarget.SUNRISE -> {
                        targetTime = dayTimes.sunrise
                        maxGapMinutes = ((dayTimes.sunrise.toEpochMilli() - dayTimes.fajr.toEpochMilli()) / 60_000L).toInt()
                    }
                    BeforePrayerEndsTarget.DHUHR -> {
                        targetTime = dayTimes.dhuhr
                        maxGapMinutes = ((dayTimes.dhuhr.toEpochMilli() - dayTimes.sunrise.toEpochMilli()) / 60_000L).toInt()
                    }
                    BeforePrayerEndsTarget.ASR -> {
                        targetTime = dayTimes.asr
                        maxGapMinutes = ((dayTimes.asr.toEpochMilli() - dayTimes.dhuhr.toEpochMilli()) / 60_000L).toInt()
                    }
                    BeforePrayerEndsTarget.MAGHRIB -> {
                        targetTime = dayTimes.maghrib
                        maxGapMinutes = ((dayTimes.maghrib.toEpochMilli() - dayTimes.asr.toEpochMilli()) / 60_000L).toInt()
                    }
                    BeforePrayerEndsTarget.ISHA -> {
                        targetTime = dayTimes.isha
                        maxGapMinutes = ((dayTimes.isha.toEpochMilli() - dayTimes.maghrib.toEpochMilli()) / 60_000L).toInt()
                    }
                    BeforePrayerEndsTarget.MIDNIGHT -> {
                        targetTime = dayTimes.middleOfTheNight
                        maxGapMinutes = if (targetTime.isAfter(dayTimes.isha)) {
                            ((targetTime.toEpochMilli() - dayTimes.isha.toEpochMilli()) / 60_000L).toInt()
                        } else null
                    }
                }

                if (!targetTime.isAfter(now)) continue
                val positiveGap = maxGapMinutes?.takeIf { it > 0 }
                val offsets = reminderOffsets(
                    leadMinutes = config.clampedLeadMinutes,
                    repeatIntervalMinutes = repeatInterval,
                    maxGapMinutes = positiveGap,
                )
                for (minutes in offsets) {
                    val fireAt = targetTime.minusSeconds(minutes * 60L)
                    if (!fireAt.isAfter(now)) continue
                    events.add(
                        BeforePrayerEndsEvent(
                            target = target,
                            prayerLocalDate = date,
                            fireAt = fireAt,
                            targetTime = targetTime,
                            minutesRemaining = minutes,
                        ),
                    )
                }
            }
        }

        events.sortWith(compareBy<BeforePrayerEndsEvent> { it.fireAt }.thenBy { it.target.bitIndex })
        return if (events.size > maxEvents) events.take(maxEvents) else events
    }
}
