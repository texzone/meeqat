package com.meeqat.app.domain.model

import androidx.annotation.StringRes
import com.meeqat.app.R
import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class CalculationMethodOption(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    MUSLIM_WORLD_LEAGUE("muslim_world_league", R.string.method_mwl),
    EGYPTIAN("egyptian", R.string.method_egyptian),
    KARACHI("karachi", R.string.method_karachi),
    UMM_AL_QURA("umm_al_qura", R.string.method_umm_al_qura),
    DUBAI("dubai", R.string.method_dubai),
    MOONSIGHTING_COMMITTEE("moonsighting_committee", R.string.method_moonsighting),
    NORTH_AMERICA("north_america", R.string.method_north_america),
    KUWAIT("kuwait", R.string.method_kuwait),
    QATAR("qatar", R.string.method_qatar),
    SINGAPORE("singapore", R.string.method_singapore),
    TEHRAN("tehran", R.string.method_tehran),
    TURKEY("turkey", R.string.method_turkey),
    JORDAN("jordan", R.string.method_jordan),
    EDMONTON("edmonton", R.string.method_edmonton);

    fun toBaseAdhanMethod(): CalculationMethod = when (this) {
        MUSLIM_WORLD_LEAGUE -> CalculationMethod.MUSLIM_WORLD_LEAGUE
        EGYPTIAN -> CalculationMethod.EGYPTIAN
        KARACHI -> CalculationMethod.KARACHI
        UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA
        DUBAI -> CalculationMethod.DUBAI
        MOONSIGHTING_COMMITTEE -> CalculationMethod.MOON_SIGHTING_COMMITTEE
        NORTH_AMERICA -> CalculationMethod.NORTH_AMERICA
        KUWAIT -> CalculationMethod.KUWAIT
        QATAR -> CalculationMethod.QATAR
        SINGAPORE -> CalculationMethod.SINGAPORE
        TEHRAN -> CalculationMethod.OTHER
        TURKEY -> CalculationMethod.TURKEY
        JORDAN -> CalculationMethod.MUSLIM_WORLD_LEAGUE
        EDMONTON -> CalculationMethod.MUSLIM_WORLD_LEAGUE
    }

    companion object {
        private const val EDMONTON_LAT = 53.5461
        private const val EDMONTON_LON = -113.4938
        private const val EDMONTON_RADIUS_METERS = 80_000.0
        const val MAKKAH_LAT = 21.4225
        const val MAKKAH_LON = 39.8262

        fun fromStorageKey(key: String?): CalculationMethodOption =
            entries.firstOrNull { it.storageKey == key } ?: NORTH_AMERICA

        fun recommendedFor(
            isoCountryCode: String?,
            latitude: Double? = null,
            longitude: Double? = null,
        ): CalculationMethodOption {
            val code = isoCountryCode?.uppercase()?.trim().orEmpty()
            if (code == "JO") return JORDAN
            if (code == "CA" && latitude != null && longitude != null) {
                if (haversineMeters(latitude, longitude, EDMONTON_LAT, EDMONTON_LON) <= EDMONTON_RADIUS_METERS) {
                    return EDMONTON
                }
            }
            return when (code) {
                "SA" -> UMM_AL_QURA
                "AE" -> DUBAI
                "KW" -> KUWAIT
                "QA" -> QATAR
                "PK", "IN", "BD", "AF" -> KARACHI
                "IR" -> TEHRAN
                "TR" -> TURKEY
                "US", "CA", "MX" -> NORTH_AMERICA
                "SG", "MY", "BN" -> SINGAPORE
                "EG", "SD", "LY", "DZ", "TN", "IQ", "SY", "LB", "YE" -> EGYPTIAN
                else -> MUSLIM_WORLD_LEAGUE
            }
        }

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadius = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * earthRadius * atan2(sqrt(a), sqrt((1 - a).coerceAtLeast(0.0)))
        }

        fun distanceToMakkahKm(lat: Double, lon: Double): Double =
            haversineMeters(lat, lon, MAKKAH_LAT, MAKKAH_LON) / 1000.0
    }
}

enum class MadhabOption(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    SHAFI("shafi", R.string.madhab_shafi),
    HANAFI("hanafi", R.string.madhab_hanafi);

    fun toAdhanMadhab(): Madhab = when (this) {
        SHAFI -> Madhab.SHAFI
        HANAFI -> Madhab.HANAFI
    }

    companion object {
        fun fromStorageKey(key: String?): MadhabOption =
            entries.firstOrNull { it.storageKey == key } ?: SHAFI
    }
}

enum class HighLatitudeOption(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    MIDDLE_OF_THE_NIGHT("middle_of_the_night", R.string.high_lat_middle),
    SEVENTH_OF_THE_NIGHT("seventh_of_the_night", R.string.high_lat_seventh),
    TWILIGHT_ANGLE("twilight_angle", R.string.high_lat_angle);

    fun toAdhanRule(): HighLatitudeRule = when (this) {
        MIDDLE_OF_THE_NIGHT -> HighLatitudeRule.MIDDLE_OF_THE_NIGHT
        SEVENTH_OF_THE_NIGHT -> HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        TWILIGHT_ANGLE -> HighLatitudeRule.TWILIGHT_ANGLE
    }

    companion object {
        fun fromStorageKey(key: String?): HighLatitudeOption =
            entries.firstOrNull { it.storageKey == key } ?: MIDDLE_OF_THE_NIGHT

        fun recommendedFor(latitude: Double): HighLatitudeOption =
            if (abs(latitude) > 48.0) SEVENTH_OF_THE_NIGHT else MIDDLE_OF_THE_NIGHT
    }
}
