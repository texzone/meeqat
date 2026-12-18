package com.meeqat.app.domain.prayer

import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.floor

object HijriCalendarEngine {

    data class HijriYmd(
        val year: Int,
        val month: Int,
        val day: Int,
    )

    private val englishMonths = arrayOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani",
        "Jumada al-Ula", "Jumada al-Akhirah", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah",
    )

    private val arabicMonths = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
        "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
        "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    private fun monthName(month: Int, locale: Locale): String {
        val index = (month - 1).coerceIn(0, 11)
        if (locale.language == "ar") return arabicMonths[index]
        if (locale.language == "en") return englishMonths[index]
        // Use the locale's month names without changing the user's chosen calendar calculations.
        return runCatching {
            HijrahDate.of(1445, index + 1, 1).format(DateTimeFormatter.ofPattern("MMMM", locale))
        }.getOrDefault(if (locale.language == "ur") arabicMonths[index] else englishMonths[index])
    }

    fun toHijri(
        gregorianDate: LocalDate,
        mode: HijriCalendarMode,
        dayOffset: Int = 0,
    ): HijriYmd {
        val shifted = gregorianDate.plusDays(dayOffset.coerceIn(-2, 2).toLong())
        return when (mode) {
            HijriCalendarMode.UMM_AL_QURA -> runCatching {
                val hd = HijrahDate.from(shifted)
                HijriYmd(
                    year = hd.get(ChronoField.YEAR),
                    month = hd.get(ChronoField.MONTH_OF_YEAR),
                    day = hd.get(ChronoField.DAY_OF_MONTH),
                )
            }.getOrElse { arithmeticHijri(shifted, epochJdn = 1948440L) }
            HijriCalendarMode.ISLAMIC_CIVIL -> arithmeticHijri(shifted, epochJdn = 1948440L)
            HijriCalendarMode.ISLAMIC_TABULAR -> arithmeticHijri(shifted, epochJdn = 1948439L)
        }
    }

    private fun arithmeticHijri(date: LocalDate, epochJdn: Long): HijriYmd {
        val jdn = gregorianToJdn(date.year, date.monthValue, date.dayOfMonth)
        val l = jdn - epochJdn + 10632L
        val n = floor((l - 1.0) / 10631.0).toLong()
        val l2 = l - 10631L * n + 354L
        val j = (floor((10985.0 - l2) / 5316.0).toLong()) * (floor((50.0 * l2) / 17719.0).toLong()) +
            (floor(l2 / 5670.0).toLong()) * (floor((43.0 * l2) / 15238.0).toLong())
        val l3 = l2 - (floor((30.0 - j) / 15.0).toLong()) * (floor((17719.0 * j) / 50.0).toLong()) -
            (floor(j / 16.0).toLong()) * (floor((15238.0 * j) / 43.0).toLong()) + 29L
        val month = floor((24.0 * l3) / 709.0).toInt().coerceIn(1, 12)
        val day = (l3 - floor((709.0 * month) / 24.0).toLong()).toInt().coerceIn(1, 30)
        val year = (30L * n + j - 30L).toInt()
        return HijriYmd(year = year, month = month, day = day)
    }

    private fun gregorianToJdn(year: Int, month: Int, day: Int): Long {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return day.toLong() + (153L * m + 2L) / 5L + 365L * y + y / 4L - y / 100L + y / 400L - 32045L
    }

    fun formatHijri(
        gregorianDate: LocalDate,
        config: HijriConfig,
        locale: Locale = Locale.getDefault(),
    ): String = formatHijri(gregorianDate, config.mode, config.clampedOffset, locale)

    fun formatHijri(
        gregorianDate: LocalDate,
        mode: HijriCalendarMode,
        dayOffset: Int = 0,
        locale: Locale = Locale.getDefault(),
    ): String {
        val ymd = toHijri(gregorianDate, mode, dayOffset)
        val monthName = monthName(ymd.month, locale)
        val era = when (locale.language) {
            "ar" -> "هـ"
            "ur" -> "ھ"
            "ms", "in", "id", "tr" -> "H"
            else -> "AH"
        }
        return "%d %s %d %s".format(locale, ymd.day, monthName, ymd.year, era)
    }

    fun formatHijriMonthHeader(
        gregorianDate: LocalDate,
        config: HijriConfig,
        locale: Locale = Locale.getDefault(),
    ): String {
        val ymd = toHijri(gregorianDate, config.mode, config.clampedOffset)
        val monthName = monthName(ymd.month, locale)
        return "%s %d".format(locale, monthName, ymd.year)
    }

    fun isRamadan(gregorianDate: LocalDate, config: HijriConfig): Boolean =
        toHijri(gregorianDate, config.mode, config.clampedOffset).month == 9

    fun formatGregorian(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
}
