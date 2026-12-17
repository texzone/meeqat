package com.meeqat.app.domain.prayer

import com.meeqat.app.domain.model.ActivePrayerSnapshot
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.DailyPrayerTimes
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.PrayerType
import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.Qibla
import com.batoulapps.adhan2.SunnahTimes
import com.batoulapps.adhan2.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

object PrayerCalculationEngine {

    private const val FALLBACK_LAT = 37.3230
    private const val FALLBACK_LON = -122.0322
    private const val EDMONTON_SUMMER_ISHA_MINUTES = 75

    fun calculateDay(
        date: LocalDate,
        settings: AppSettings,
        locationOverride: LocationConfig? = null,
    ): DailyPrayerTimes {
        val loc = locationOverride ?: settings.location
        val adjustments = PrayerAdjustments(
            fajr = settings.adjustmentFor(PrayerType.FAJR),
            sunrise = settings.adjustmentFor(PrayerType.SUNRISE),
            dhuhr = settings.adjustmentFor(PrayerType.DHUHR),
            asr = settings.adjustmentFor(PrayerType.ASR),
            maghrib = settings.adjustmentFor(PrayerType.MAGHRIB),
            isha = settings.adjustmentFor(PrayerType.ISHA),
        )
        return calculateDay(
            date = date,
            latitude = loc.latitude,
            longitude = loc.longitude,
            zoneId = loc.zoneId,
            method = settings.calculationMethod,
            madhab = settings.madhab,
            highLatitudeRule = settings.highLatitudeRule,
            adjustments = adjustments,
        )
    }

    fun calculateDay(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        method: CalculationMethodOption,
        madhab: MadhabOption,
        highLatitudeRule: HighLatitudeOption,
        adjustments: PrayerAdjustments = PrayerAdjustments(),
    ): DailyPrayerTimes {
        val safeCoords = Coordinates(latitude.coerceIn(-90.0, 90.0), longitude.coerceIn(-180.0, 180.0))
        computeForCoordinates(date, safeCoords, zoneId, method, madhab, highLatitudeRule, adjustments)?.let {
            return it
        }
        return computeForCoordinates(
            date = date,
            coordinates = Coordinates(FALLBACK_LAT, FALLBACK_LON),
            zoneId = ZoneId.of("America/Los_Angeles"),
            method = method,
            madhab = madhab,
            highLatitudeRule = highLatitudeRule,
            adjustments = adjustments,
        ) ?: error("Unable to compute prayer times for $date")
    }

    private fun computeForCoordinates(
        date: LocalDate,
        coordinates: Coordinates,
        zoneId: ZoneId,
        method: CalculationMethodOption,
        madhab: MadhabOption,
        highLatitudeRule: HighLatitudeOption,
        adjustments: PrayerAdjustments,
    ): DailyPrayerTimes? = runCatching {
        val params = buildParameters(date, coordinates, method, madhab, highLatitudeRule, adjustments)
        val dc = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val pt = PrayerTimes(coordinates, dc, params)
        val sunnah = SunnahTimes(pt)

        val fajr = Instant.ofEpochMilli(pt.fajr.toEpochMilliseconds())
        val sunrise = Instant.ofEpochMilli(pt.sunrise.toEpochMilliseconds())
        val dhuhr = Instant.ofEpochMilli(pt.dhuhr.toEpochMilliseconds())
        val asr = Instant.ofEpochMilli(pt.asr.toEpochMilliseconds())
        val maghrib = Instant.ofEpochMilli(pt.maghrib.toEpochMilliseconds())
        val isha = Instant.ofEpochMilli(pt.isha.toEpochMilliseconds())
        val middle = Instant.ofEpochMilli(sunnah.middleOfTheNight.toEpochMilliseconds())
        val lastThird = Instant.ofEpochMilli(sunnah.lastThirdOfTheNight.toEpochMilliseconds())

        if (fajr.epochSecond <= 0L || sunrise.epochSecond <= 0L || dhuhr.epochSecond <= 0L) return null

        DailyPrayerTimes(
            localDate = date,
            zoneId = zoneId,
            fajr = fajr,
            sunrise = sunrise,
            dhuhr = dhuhr,
            asr = asr,
            maghrib = maghrib,
            isha = isha,
            middleOfTheNight = middle,
            lastThirdOfTheNight = lastThird,
        )
    }.getOrNull()

    internal fun buildParameters(
        date: LocalDate,
        coordinates: Coordinates,
        method: CalculationMethodOption,
        madhab: MadhabOption,
        highLatitudeRule: HighLatitudeOption,
        userAdjustments: PrayerAdjustments,
    ): CalculationParameters {
        var params = when (method) {
            CalculationMethodOption.TEHRAN -> CalculationParameters(
                fajrAngle = 17.7,
                ishaAngle = 14.0,
                method = CalculationMethod.OTHER,
                madhab = madhab.toAdhanMadhab(),
                highLatitudeRule = highLatitudeRule.toAdhanRule(),
                prayerAdjustments = userAdjustments,
            )

            CalculationMethodOption.JORDAN -> {
                CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters.copy(
                    fajrAngle = 18.0,
                    ishaAngle = 18.0,
                    madhab = madhab.toAdhanMadhab(),
                    highLatitudeRule = highLatitudeRule.toAdhanRule(),
                    prayerAdjustments = userAdjustments.copy(maghrib = userAdjustments.maghrib + 5),
                )
            }

            CalculationMethodOption.EDMONTON -> {
                val base = CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters.copy(
                    madhab = madhab.toAdhanMadhab(),
                    highLatitudeRule = highLatitudeRule.toAdhanRule(),
                    prayerAdjustments = userAdjustments,
                )
                applyEdmontonSeasonalRules(base, coordinates, date)
            }

            else -> method.toBaseAdhanMethod().parameters.copy(
                madhab = madhab.toAdhanMadhab(),
                highLatitudeRule = highLatitudeRule.toAdhanRule(),
                prayerAdjustments = userAdjustments,
            )
        }

        if (method == CalculationMethodOption.UMM_AL_QURA) {
            val eveDate = date.plusDays(1)
            val hijriMonth = runCatching {
                HijrahDate.from(eveDate).get(ChronoField.MONTH_OF_YEAR)
            }.getOrDefault(0)
            if (hijriMonth == 9) {
                params = params.copy(
                    prayerAdjustments = params.prayerAdjustments.copy(
                        isha = params.prayerAdjustments.isha + 30,
                    ),
                )
            }
        }

        return params
    }

    private fun applyEdmontonSeasonalRules(
        params: CalculationParameters,
        coordinates: Coordinates,
        date: LocalDate,
    ): CalculationParameters {
        val monthDay = date.monthValue * 100 + date.dayOfMonth
        val year = date.year
        val plain = params.copy(prayerAdjustments = PrayerAdjustments(), ishaInterval = 0)

        fun dc(d: LocalDate) = DateComponents(d.year, d.monthValue, d.dayOfMonth)

        fun ishaGapMinutes(day: LocalDate): Double? = runCatching {
            val pt = PrayerTimes(coordinates, dc(day), plain)
            (pt.isha.toEpochMilliseconds() - pt.maghrib.toEpochMilliseconds()) / 60_000.0
        }.getOrNull()

        fun fajrFraction(coords: Coordinates, day: LocalDate): Double? = runCatching {
            val todayPt = PrayerTimes(coords, dc(day), plain)
            val prevPt = PrayerTimes(coords, dc(day.minusDays(1)), plain)
            val nightMs = todayPt.sunrise.toEpochMilliseconds() - prevPt.maghrib.toEpochMilliseconds()
            if (nightMs <= 0L) return@runCatching null
            (todayPt.sunrise.toEpochMilliseconds() - todayPt.fajr.toEpochMilliseconds()).toDouble() / nightMs
        }.getOrNull()

        var updated = when (monthDay) {
            in 421..820 -> params.copy(ishaInterval = EDMONTON_SUMMER_ISHA_MINUTES)
            in 321..420 -> {
                val startDate = LocalDate.of(year, 3, 20)
                val endDate = LocalDate.of(year, 4, 21)
                val startGap = ishaGapMinutes(startDate)
                val span = ChronoUnit.DAYS.between(startDate, endDate).toDouble()
                val elapsed = ChronoUnit.DAYS.between(startDate, date).toDouble()
                if (startGap != null && span > 0) {
                    params.copy(ishaInterval = (startGap + (EDMONTON_SUMMER_ISHA_MINUTES - startGap) * (elapsed / span)).roundToInt())
                } else {
                    params
                }
            }
            in 821..920 -> {
                val startDate = LocalDate.of(year, 8, 21)
                val endDate = LocalDate.of(year, 9, 21)
                val endGap = ishaGapMinutes(endDate)
                val span = ChronoUnit.DAYS.between(startDate, endDate).toDouble()
                val elapsed = ChronoUnit.DAYS.between(startDate, date).toDouble()
                if (endGap != null && span > 0) {
                    params.copy(ishaInterval = (EDMONTON_SUMMER_ISHA_MINUTES + (endGap - EDMONTON_SUMMER_ISHA_MINUTES) * (elapsed / span)).roundToInt())
                } else {
                    params
                }
            }
            else -> params
        }

        val fraction: Double? = when (monthDay) {
            in 521..720 -> fajrFraction(Coordinates(45.0, coordinates.longitude), date)
            in 421..520 -> fajrFraction(coordinates, LocalDate.of(year, 4, 20))
            in 721..820 -> fajrFraction(coordinates, LocalDate.of(year, 8, 21))
            else -> null
        }

        if (fraction != null) {
            runCatching {
                val todayPt = PrayerTimes(coordinates, dc(date), plain)
                val prevPt = PrayerTimes(coordinates, dc(date.minusDays(1)), plain)
                val nightMs = todayPt.sunrise.toEpochMilliseconds() - prevPt.maghrib.toEpochMilliseconds()
                if (nightMs > 0L) {
                    val targetFajrMs = todayPt.sunrise.toEpochMilliseconds() - (fraction * nightMs)
                    val shiftMin = ((targetFajrMs - todayPt.fajr.toEpochMilliseconds()) / 60_000.0).roundToInt()
                    updated = updated.copy(
                        prayerAdjustments = updated.prayerAdjustments.copy(
                            fajr = updated.prayerAdjustments.fajr + shiftMin,
                        ),
                    )
                }
            }
        }
        return updated
    }

    fun qiblaDirection(latitude: Double, longitude: Double): Double =
        Qibla(Coordinates(latitude, longitude)).direction

    fun resolveActivePrayer(
        now: Instant,
        yesterday: DailyPrayerTimes,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
    ): ActivePrayerSnapshot {
        val currentPrayer: PrayerType
        val currentStart: Instant
        val nextPrayer: PrayerType
        val nextStart: Instant

        when {
            now.isBefore(today.fajr) -> {
                if (now.isBefore(yesterday.isha) && !now.isBefore(yesterday.maghrib)) {
                    currentPrayer = PrayerType.MAGHRIB
                    currentStart = yesterday.maghrib
                    nextPrayer = PrayerType.ISHA
                    nextStart = yesterday.isha
                } else {
                    currentPrayer = PrayerType.ISHA
                    currentStart = yesterday.isha
                    nextPrayer = PrayerType.FAJR
                    nextStart = today.fajr
                }
            }
            now.isBefore(today.sunrise) -> {
                currentPrayer = PrayerType.FAJR
                currentStart = today.fajr
                nextPrayer = PrayerType.SUNRISE
                nextStart = today.sunrise
            }
            now.isBefore(today.dhuhr) -> {
                currentPrayer = PrayerType.SUNRISE
                currentStart = today.sunrise
                nextPrayer = PrayerType.DHUHR
                nextStart = today.dhuhr
            }
            now.isBefore(today.asr) -> {
                currentPrayer = PrayerType.DHUHR
                currentStart = today.dhuhr
                nextPrayer = PrayerType.ASR
                nextStart = today.asr
            }
            now.isBefore(today.maghrib) -> {
                currentPrayer = PrayerType.ASR
                currentStart = today.asr
                nextPrayer = PrayerType.MAGHRIB
                nextStart = today.maghrib
            }
            now.isBefore(today.isha) -> {
                currentPrayer = PrayerType.MAGHRIB
                currentStart = today.maghrib
                nextPrayer = PrayerType.ISHA
                nextStart = today.isha
            }
            else -> {
                currentPrayer = PrayerType.ISHA
                currentStart = today.isha
                nextPrayer = PrayerType.FAJR
                nextStart = tomorrow.fajr
            }
        }

        val totalMs = (nextStart.toEpochMilli() - currentStart.toEpochMilli()).coerceAtLeast(1L)
        val elapsedMs = (now.toEpochMilli() - currentStart.toEpochMilli()).coerceIn(0L, totalMs)
        val progress = (elapsedMs.toDouble() / totalMs.toDouble()).toFloat().coerceIn(0f, 1f)

        return ActivePrayerSnapshot(
            currentPrayer = currentPrayer,
            currentPrayerStart = currentStart,
            nextPrayer = nextPrayer,
            nextPrayerStart = nextStart,
            progress = progress,
        )
    }
}
