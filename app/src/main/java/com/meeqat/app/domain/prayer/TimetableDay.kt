package com.meeqat.app.domain.prayer

import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.DailyPrayerTimes
import java.time.YearMonth
import java.util.Locale

internal const val TIMETABLE_MONTHS = 13

internal data class TimetableDay(
    val times: DailyPrayerTimes,
    val hijri: HijriCalendarEngine.HijriYmd,
    val hijriHeading: String?,
) {
    val date get() = times.localDate
    val isRamadan get() = hijri.month == 9
}

// A Gregorian month can contain parts of up to three Hijri months.
internal fun timetableDays(month: YearMonth, settings: AppSettings, locale: Locale): List<TimetableDay> =
    (1..month.lengthOfMonth()).map { day ->
        val date = month.atDay(day)
        val hijri = HijriCalendarEngine.toHijri(date, settings.hijri.mode, settings.hijri.clampedOffset)
        TimetableDay(
            times = PrayerCalculationEngine.calculateDay(date, settings),
            hijri = hijri,
            hijriHeading = if (day == 1 || hijri.day == 1) {
                HijriCalendarEngine.formatHijriMonthHeader(hijri, locale)
            } else null,
        )
    }
