package com.meeqat.app

import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.ui.screens.TodayScene
import com.meeqat.app.ui.screens.todayOrder
import com.meeqat.app.ui.screens.displayWindow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TodayThemeTest {
    @Test
    fun everyPeriodHasDistinctArtInEachTheme() {
        val assets = TodayTheme.entries.flatMap { theme ->
            todayOrder.map { prayer -> TodayScene(theme, prayer).artwork }
        }
        assertEquals(14, assets.toSet().size)
        assertEquals(TodayTheme.LAKESIDE, TodayTheme.fromStorageKey(null))
        assertEquals(TodayTheme.LAKESIDE, TodayTheme.fromStorageKey("unknown"))
    }

    @Test
    fun qiyamChangesTheSceneWithoutMovingAnAlarmOrTheFajrCountdown() {
        val settings = AppSettings()
        val date = LocalDate.of(2026, 12, 18)
        val yesterday = PrayerCalculationEngine.calculateDay(date.minusDays(1), settings)
        val today = PrayerCalculationEngine.calculateDay(date, settings)
        val tomorrow = PrayerCalculationEngine.calculateDay(date.plusDays(1), settings)
        val third = yesterday.lastThirdOfTheNight
        for (now in listOf(third.minusSeconds(1), third, today.fajr.minusSeconds(1))) {
            val active = PrayerCalculationEngine.resolveActivePrayer(now, yesterday, today, tomorrow)
            assertEquals(PrayerType.ISHA, active.currentPrayer)
            assertEquals(today.fajr, active.nextPrayerStart)
            val display = displayWindow(active, yesterday, now)
            assertEquals(if (now < third) PrayerType.ISHA else PrayerType.QIYAM, display.currentPrayer)
            assertEquals(today.fajr, display.nextPrayerStart)
            if (now == third) assertEquals(0f, display.progress)
        }
        for (prayer in PrayerType.dailyPrayers) {
            val now = today.timeFor(prayer)
            val active = PrayerCalculationEngine.resolveActivePrayer(now, yesterday, today, tomorrow)
            assertEquals(prayer, displayWindow(active, today, now).currentPrayer)
        }
    }
}
