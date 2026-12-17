package com.meeqat.app.domain.prayer

import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PrayerCalculationEngineTest {

    @Test
    fun all14MethodsProduceOrderedPrayerTimes() {
        val date = LocalDate.of(2026, 6, 15)
        val zone = ZoneId.of("America/New_York")
        for (method in CalculationMethodOption.entries) {
            val times = PrayerCalculationEngine.calculateDay(
                date = date,
                latitude = 40.7128,
                longitude = -74.0060,
                zoneId = zone,
                method = method,
                madhab = MadhabOption.SHAFI,
                highLatitudeRule = HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
            )
            assertTrue("$method fajr < sunrise", times.fajr.isBefore(times.sunrise))
            assertTrue("$method sunrise < dhuhr", times.sunrise.isBefore(times.dhuhr))
            assertTrue("$method dhuhr < asr", times.dhuhr.isBefore(times.asr))
            assertTrue("$method asr < maghrib", times.asr.isBefore(times.maghrib))
            assertTrue("$method maghrib < isha", times.maghrib.isBefore(times.isha))
        }
    }

    @Test
    fun hanafiAsrIsLaterThanShafiAsr() {
        val date = LocalDate.of(2026, 4, 10)
        val zone = ZoneId.of("America/Chicago")
        val shafi = PrayerCalculationEngine.calculateDay(
            date, 41.8781, -87.6298, zone,
            CalculationMethodOption.NORTH_AMERICA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        val hanafi = PrayerCalculationEngine.calculateDay(
            date, 41.8781, -87.6298, zone,
            CalculationMethodOption.NORTH_AMERICA, MadhabOption.HANAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        assertTrue(hanafi.asr.isAfter(shafi.asr))
        assertTrue(Duration.between(shafi.asr, hanafi.asr).toMinutes() in 30..90)
    }

    @Test
    fun jordanMethodAddsFiveMinutesToMaghribOverMwl() {
        val date = LocalDate.of(2026, 5, 1)
        val zone = ZoneId.of("Asia/Amman")
        val mwl = PrayerCalculationEngine.calculateDay(
            date, 31.9539, 35.9106, zone,
            CalculationMethodOption.MUSLIM_WORLD_LEAGUE, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        val jordan = PrayerCalculationEngine.calculateDay(
            date, 31.9539, 35.9106, zone,
            CalculationMethodOption.JORDAN, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        assertEquals(5L, Duration.between(mwl.maghrib, jordan.maghrib).toMinutes())
    }

    @Test
    fun edmontonSummerIshaIsFixed75MinutesAfterMaghrib() {
        val date = LocalDate.of(2026, 6, 21)
        val zone = ZoneId.of("America/Edmonton")
        val times = PrayerCalculationEngine.calculateDay(
            date, 53.5461, -113.4938, zone,
            CalculationMethodOption.EDMONTON, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        assertEquals(75L, Duration.between(times.maghrib, times.isha).toMinutes())
    }

    @Test
    fun ummAlQuraRamadanAdds30MinutesToIsha() {
        val zone = ZoneId.of("Asia/Riyadh")
        // 2026 Ramadan begins ~Feb 18, 2026 (1447 AH)
        val ramadanDate = LocalDate.of(2026, 3, 1)
        val nonRamadanDate = LocalDate.of(2026, 5, 1)
        val ramadanTimes = PrayerCalculationEngine.calculateDay(
            ramadanDate, 21.4225, 39.8262, zone,
            CalculationMethodOption.UMM_AL_QURA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        val normalTimes = PrayerCalculationEngine.calculateDay(
            nonRamadanDate, 21.4225, 39.8262, zone,
            CalculationMethodOption.UMM_AL_QURA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        )
        assertEquals(120L, Duration.between(ramadanTimes.maghrib, ramadanTimes.isha).toMinutes())
        assertEquals(90L, Duration.between(normalTimes.maghrib, normalTimes.isha).toMinutes())
    }

    @Test
    fun recommendedMethodMapsCountriesAndEdmontonRadius() {
        assertEquals(CalculationMethodOption.JORDAN, CalculationMethodOption.recommendedFor("JO"))
        assertEquals(CalculationMethodOption.EDMONTON, CalculationMethodOption.recommendedFor("CA", 53.5461, -113.4938))
        assertEquals(CalculationMethodOption.NORTH_AMERICA, CalculationMethodOption.recommendedFor("CA", 43.6532, -79.3832))
        assertEquals(CalculationMethodOption.UMM_AL_QURA, CalculationMethodOption.recommendedFor("SA"))
        assertEquals(CalculationMethodOption.TURKEY, CalculationMethodOption.recommendedFor("TR"))
        assertEquals(CalculationMethodOption.KARACHI, CalculationMethodOption.recommendedFor("PK"))
        assertEquals(CalculationMethodOption.EGYPTIAN, CalculationMethodOption.recommendedFor("EG"))
        assertEquals(CalculationMethodOption.MUSLIM_WORLD_LEAGUE, CalculationMethodOption.recommendedFor("GB"))
    }

    @Test
    fun activePrayerResolvesPostMidnightBeforeFajrAsYesterdayIsha() {
        val zone = ZoneId.of("America/Los_Angeles")
        val today = LocalDate.of(2026, 10, 15)
        val y = PrayerCalculationEngine.calculateDay(today.minusDays(1), 37.323, -122.032, zone, CalculationMethodOption.NORTH_AMERICA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT)
        val t = PrayerCalculationEngine.calculateDay(today, 37.323, -122.032, zone, CalculationMethodOption.NORTH_AMERICA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT)
        val tm = PrayerCalculationEngine.calculateDay(today.plusDays(1), 37.323, -122.032, zone, CalculationMethodOption.NORTH_AMERICA, MadhabOption.SHAFI, HighLatitudeOption.MIDDLE_OF_THE_NIGHT)

        val twoAm = today.atTime(2, 0).atZone(zone).toInstant()
        val snap = PrayerCalculationEngine.resolveActivePrayer(twoAm, y, t, tm)
        assertEquals(PrayerType.ISHA, snap.currentPrayer)
        assertEquals(y.isha, snap.currentPrayerStart)
        assertEquals(PrayerType.FAJR, snap.nextPrayer)
        assertEquals(t.fajr, snap.nextPrayerStart)
        assertTrue(snap.progress in 0.0f..1.0f)
    }

    @Test
    fun sunCalcAndHijriProduceValidValues() {
        val illum = SunCalc.getMoonIllumination(Instant.parse("2026-12-17T12:00:00Z"))
        assertTrue(illum.fraction in 0.0..1.0)
        assertTrue(illum.phase in 0.0..1.0)

        val date = LocalDate.of(2026, 12, 17)
        HijriCalendarMode.entries.forEach { mode ->
            val ymd = HijriCalendarEngine.toHijri(date, mode, 0)
            assertTrue(ymd.year in 1445..1450)
            assertTrue(ymd.month in 1..12)
            assertTrue(ymd.day in 1..30)
            assertNotNull(HijriCalendarEngine.formatHijri(date, HijriConfig(mode, 0)))
        }
    }
}
