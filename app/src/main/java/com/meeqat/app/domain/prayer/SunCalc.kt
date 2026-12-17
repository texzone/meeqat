package com.meeqat.app.domain.prayer

import java.time.Instant
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object SunCalc {
    private const val DAY_MS = 86_400_000.0
    private const val J1970 = 2_440_588.0
    private const val J2000 = 2_451_545.0
    private const val RAD = PI / 180.0
    private const val OBLIQUITY = RAD * 23.4397

    data class MoonIllumination(
        val fraction: Double,
        val phase: Double,
        val angle: Double,
    ) {
        val isWaxing: Boolean get() = phase < 0.5
    }

    private fun toDays(instant: Instant): Double =
        (instant.toEpochMilli().toDouble() / DAY_MS) - 0.5 + J1970 - J2000

    private fun rightAscension(l: Double, b: Double): Double =
        atan2(sin(l) * cos(OBLIQUITY) - tan(b) * sin(OBLIQUITY), cos(l))

    private fun declination(l: Double, b: Double): Double =
        asin(sin(b) * cos(OBLIQUITY) + cos(b) * sin(OBLIQUITY) * sin(l))

    private fun solarMeanAnomaly(d: Double): Double =
        RAD * (357.5291 + 0.98560028 * d)

    private fun eclipticLongitude(m: Double): Double {
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val p = RAD * 102.9372
        return m + c + p + PI
    }

    private fun sunCoords(d: Double): Pair<Double, Double> {
        val m = solarMeanAnomaly(d)
        val l = eclipticLongitude(m)
        return declination(l, 0.0) to rightAscension(l, 0.0)
    }

    private fun moonCoords(d: Double): Triple<Double, Double, Double> {
        val l = RAD * (218.316 + 13.176396 * d)
        val m = RAD * (134.963 + 13.064993 * d)
        val f = RAD * (93.272 + 13.229350 * d)
        val lon = l + RAD * 6.289 * sin(m)
        val lat = RAD * 5.128 * sin(f)
        val dist = 385_001.0 - 20_905.0 * cos(m)
        return Triple(rightAscension(lon, lat), declination(lon, lat), dist)
    }

    fun getMoonIllumination(instant: Instant = Instant.now()): MoonIllumination {
        val d = toDays(instant)
        val (sDec, sRa) = sunCoords(d)
        val (mRa, mDec, mDist) = moonCoords(d)
        val sDist = 149_598_000.0
        val phi = acos((sin(sDec) * sin(mDec) + cos(sDec) * cos(mDec) * cos(sRa - mRa)).coerceIn(-1.0, 1.0))
        val inc = atan2(sDist * sin(phi), mDist - sDist * cos(phi))
        val angle = atan2(
            cos(sDec) * sin(sRa - mRa),
            sin(sDec) * cos(mDec) - cos(sDec) * sin(mDec) * cos(sRa - mRa),
        )
        val fraction = (1.0 + cos(inc)) / 2.0
        val phase = 0.5 + 0.5 * inc * (if (angle < 0.0) -1.0 else 1.0) / PI
        return MoonIllumination(
            fraction = fraction.coerceIn(0.0, 1.0),
            phase = ((phase % 1.0) + 1.0) % 1.0,
            angle = angle,
        )
    }
}
