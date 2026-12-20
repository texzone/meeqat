package com.meeqat.app.domain.prayer

import com.meeqat.app.data.export.CalendarExporter
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.prayer.HijriCalendarEngine.HijriYmd
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class TimetableDayTest {
    private val civil = AppSettings(hijri = HijriConfig(HijriCalendarMode.ISLAMIC_CIVIL))

    @Test
    fun decemberShowsTheOpeningMonthAndTheFirstDayOfRajab() {
        val days = timetableDays(YearMonth.of(2026, 12), civil, Locale.ENGLISH)
        assertEquals(31, days.size)
        assertEquals("Jumada al-Akhirah 1448", days.first().hijriHeading)
        assertEquals(HijriYmd(1448, 6, 29), days[9].hijri)
        assertEquals(HijriYmd(1448, 7, 1), days[10].hijri)
        assertEquals("Rajab 1448", days[10].hijriHeading)
        assertEquals(HijriYmd(1448, 7, 10), days[19].hijri)
        assertEquals(2, days.count { it.hijriHeading != null })
    }

    @Test
    fun threeHijriMonthsCanShareOnePage() {
        val days = timetableDays(YearMonth.of(2035, 12), civil, Locale.ENGLISH)
        assertEquals(listOf(1, 2, 31), days.filter { it.hijriHeading != null }.map { it.date.dayOfMonth })
        assertEquals(listOf("Ramadan 1457", "Shawwal 1457", "Dhu al-Qi'dah 1457"), days.mapNotNull { it.hijriHeading })
        assertTrue(days.first().isRamadan)
        assertFalse(days[1].isRamadan)
    }

    @Test
    fun calendarModeAndCorrectionApplyToDatesAndHeadingsWithoutChangingPrayerTimes() {
        val month = YearMonth.of(2026, 6)
        val baseline = timetableDays(month, civil, Locale.ENGLISH)
        assertEquals("Muharram 1448", baseline.last { it.hijriHeading != null }.hijriHeading)
        for (mode in HijriCalendarMode.entries) {
            for (offset in listOf(-2, 0, 2)) {
                val settings = civil.copy(hijri = HijriConfig(mode, offset))
                val days = timetableDays(month, settings, Locale.ENGLISH)
                assertEquals(baseline.map { it.times }, days.map { it.times })
                days.forEachIndexed { index, day ->
                    val shifted = month.atDay(index + 1).plusDays(offset.toLong())
                    assertEquals(HijriCalendarEngine.toHijri(shifted, mode), day.hijri)
                    val changed = index == 0 || days[index - 1].hijri.month != day.hijri.month
                    assertEquals(changed, day.hijriHeading != null)
                }
            }
        }
    }

    @Test
    fun csvKeepsItsDayAndMonthColumnsAcrossLeapDay() {
        val month = YearMonth.of(2028, 2)
        val settings = civil.copy(hijri = HijriConfig(dayOffset = -1))
        val csv = CalendarExporter.generateCsvString(settings, { it.name }, month, 1, Locale.US)
        val rows = csv.trim().lines().drop(3)
        assertEquals(29, rows.size)
        timetableDays(month, settings, Locale.US).forEachIndexed { i, day ->
            assertTrue(rows[i].startsWith("${i + 1},${day.hijri.day}/${day.hijri.month},"))
        }
    }
}
