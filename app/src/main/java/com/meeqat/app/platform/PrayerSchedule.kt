package com.meeqat.app.platform

import android.os.SystemClock
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import java.time.Instant

// A single snapshot for the home screen timers and the live wallpaper.
internal class PrayerSchedule(val settings: AppSettings, val now: Instant) {
    val elapsedAtCalculation = SystemClock.elapsedRealtime()
    val zone = settings.location.zoneId
    private val date = now.atZone(zone).toLocalDate()
    private val yesterday = PrayerCalculationEngine.calculateDay(date.minusDays(1), settings)
    val today = PrayerCalculationEngine.calculateDay(date, settings)
    private val tomorrow = PrayerCalculationEngine.calculateDay(date.plusDays(1), settings)
    val active = PrayerCalculationEngine.resolveActivePrayer(now, yesterday, today, tomorrow)

    // Qiyam changes the artwork, but the next obligatory prayer remains Fajr.
    private val night = if (now < today.fajr) yesterday else today
    val scenePeriod = if (active.currentPrayer == PrayerType.ISHA &&
        night.lastThirdOfTheNight >= active.currentPrayerStart && now >= night.lastThirdOfTheNight
    ) PrayerType.QIYAM else active.currentPrayer
    val sceneRefreshAt = night.lastThirdOfTheNight.takeIf {
        active.currentPrayer == PrayerType.ISHA && it > now && it < active.nextPrayerStart
    }

    // Pair each clock with the very same occurrence as its timer, including after Isha.
    private val dayAfter by lazy { PrayerCalculationEngine.calculateDay(date.plusDays(2), settings) }
    val starts = PrayerType.obligatoryPrayers.associateWith { prayer ->
        listOf(yesterday, today, tomorrow).firstOrNull { it.timeFor(prayer) > now }?.timeFor(prayer)
            ?: dayAfter.timeFor(prayer)
    }
    val upcoming = starts.minBy { it.value }.key
    // The upcoming Fajr keeps its slot through midnight and the last third of the night.
    // Use the prayer schedule's day. A late Isha can start after local midnight.
    val prayerSlot: Long by lazy {
        val upcomingDay = listOf(yesterday, today, tomorrow).firstOrNull {
            it.timeFor(upcoming) == starts.getValue(upcoming)
        } ?: dayAfter
        upcomingDay.localDate.toEpochDay() * PrayerType.obligatoryPrayers.size +
            PrayerType.obligatoryPrayers.indexOf(upcoming)
    }
    val refreshAt = (starts.values + active.nextPrayerStart + tomorrow.localDate.atStartOfDay(zone).toInstant())
        .filter { it > now }.min()
}
