package com.meeqat.app.domain.model

import androidx.annotation.StringRes
import com.meeqat.app.R
import com.batoulapps.adhan2.Prayer

enum class PrayerType(
    val index: Int,
    val storageKey: String,
    @StringRes val labelRes: Int,
    val arabicName: String,
    val isObligatory: Boolean = true,
) {
    FAJR(0, "fajr", R.string.prayer_fajr, "الفجر", true),
    SUNRISE(1, "sunrise", R.string.prayer_sunrise, "الشروق", false),
    DHUHR(2, "dhuhr", R.string.prayer_dhuhr, "الظهر", true),
    ASR(3, "asr", R.string.prayer_asr, "العصر", true),
    MAGHRIB(4, "maghrib", R.string.prayer_maghrib, "المغرب", true),
    ISHA(5, "isha", R.string.prayer_isha, "العشاء", true),
    QIYAM(6, "qiyam", R.string.prayer_qiyam, "قيام الليل", false);

    fun next(): PrayerType = if (this == QIYAM) FAJR else dailyPrayers[(index + 1) % dailyPrayers.size]

    fun previous(): PrayerType = dailyPrayers[(index - 1 + dailyPrayers.size) % dailyPrayers.size]

    fun toAdhanPrayer(): Prayer = when (this) {
        FAJR -> Prayer.FAJR
        SUNRISE -> Prayer.SUNRISE
        DHUHR -> Prayer.DHUHR
        ASR -> Prayer.ASR
        MAGHRIB -> Prayer.MAGHRIB
        ISHA -> Prayer.ISHA
        QIYAM -> Prayer.NONE
    }

    companion object {
        // Qiyam is an optional alarm. It does not add a timetable entry or an Athan.
        val dailyPrayers: List<PrayerType> = listOf(FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA)
        val obligatoryPrayers: List<PrayerType> = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
        val alarmOrder: List<PrayerType> = listOf(SUNRISE) + obligatoryPrayers + QIYAM

        fun fromStorageKey(key: String?): PrayerType =
            entries.firstOrNull { it.storageKey == key } ?: FAJR
    }
}
