package com.meeqat.app.domain.model

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.meeqat.app.R

enum class MeeqatSound(
    val storageKey: String,
    @StringRes val labelRes: Int,
    @RawRes val rawResId: Int?,
) {
    ATHAN_CLASSIC("athan_classic", R.string.sound_athan_classic, R.raw.meeqat_athan_classic),
    ATHAN_AAQIB("athan_aaqib", R.string.sound_athan_aaqib, R.raw.meeqat_athan_aaqib),
    HIJAZ_DAWN("hijaz_dawn", R.string.sound_hijaz_dawn, R.raw.meeqat_hijaz_dawn),
    BRASS_SANCTUARY("brass_sanctuary", R.string.sound_brass_sanctuary, R.raw.meeqat_brass_sanctuary),
    FAJR_HORIZON("fajr_horizon", R.string.sound_fajr_horizon, R.raw.meeqat_fajr_horizon),
    CRESCENT_ECHO("crescent_echo", R.string.sound_crescent_echo, R.raw.meeqat_crescent_echo),
    MEDINA_BREEZE("medina_breeze", R.string.sound_medina_breeze, R.raw.meeqat_medina_breeze),
    SOFT_PULSE("soft_pulse", R.string.sound_soft_pulse, R.raw.meeqat_soft_pulse),
    SYSTEM_DEFAULT("system_default", R.string.sound_system, null),
    CUSTOM_IMPORTED("custom_imported", R.string.sound_custom, null);

    companion object {
        // Empty means inherit. A specific choice stays fixed when the default changes.
        fun overrideFromKey(key: String?): MeeqatSound? = entries.firstOrNull { it.storageKey == key }

        fun fromStorageKey(key: String?): MeeqatSound =
            entries.firstOrNull { it.storageKey == key } ?: ATHAN_CLASSIC
    }
}

enum class AudioPlaybackDuration(
    val storageKey: String,
    @StringRes val labelRes: Int,
    val maxMillis: Long?,
) {
    FULL("full", R.string.duration_full, null),
    THIRTY_SECONDS("30s", R.string.duration_30s, 30_000L),
    SHORT_10S("short", R.string.duration_short, 10_000L);

    companion object {
        fun fromStorageKey(key: String?): AudioPlaybackDuration =
            entries.firstOrNull { it.storageKey == key } ?: FULL
    }
}
