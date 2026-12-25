package com.meeqat.app.domain.model

import androidx.annotation.StringRes
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.domain.alarm.BeforePrayerEndsConfig
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class SkyPalette(
    val zenithArgb: Int,
    val midArgb: Int,
    val horizonArgb: Int,
    val accentArgb: Int,
)

enum class TodayTheme(val storageKey: String, @StringRes val labelRes: Int) {
    LAKESIDE("lakeside", R.string.theme_lakeside),
    ARCHITECTURE("architecture", R.string.theme_architecture);

    companion object {
        fun fromStorageKey(key: String?): TodayTheme = entries.firstOrNull { it.storageKey == key } ?: LAKESIDE
    }
}

enum class HijriCalendarMode(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    UMM_AL_QURA("umm_al_qura", R.string.hijri_umm_al_qura),
    ISLAMIC_CIVIL("islamic_civil", R.string.hijri_civil),
    ISLAMIC_TABULAR("islamic_tabular", R.string.hijri_tabular);

    companion object {
        fun fromStorageKey(key: String?): HijriCalendarMode =
            entries.firstOrNull { it.storageKey == key } ?: UMM_AL_QURA
    }
}

data class HijriConfig(
    val mode: HijriCalendarMode = HijriCalendarMode.UMM_AL_QURA,
    val dayOffset: Int = 0,
) {
    val clampedOffset: Int get() = dayOffset.coerceIn(-2, 2)
}

enum class UpdateCheckInterval(
    val storageKey: String,
    val hours: Long?,
    @StringRes val labelRes: Int,
) {
    OFF("off", null, R.string.off_state),
    EVERY_12H("12h", 12L, R.string.every_12h),
    DAILY("daily", 24L, R.string.daily);

    companion object {
        fun fromStorageKey(key: String?): UpdateCheckInterval =
            entries.firstOrNull { it.storageKey == key } ?: DAILY
    }
}

data class LocationConfig(
    val name: String = "Makkah, SA",
    val latitude: Double = 21.4225,
    val longitude: Double = 39.8262,
    val timeZoneId: String = "Asia/Riyadh",
    val useCurrentLocation: Boolean = false,
    val countryCode: String? = "SA",
) {
    val isConfigured: Boolean get() = name.isNotBlank()
    val zoneId: ZoneId
        get() = runCatching { ZoneId.of(timeZoneId) }.getOrElse { ZoneId.systemDefault() }
}

data class PerPrayerNotificationConfig(
    val athanAlertEnabled: Boolean = true,
    val athanSoundEnabled: Boolean = true,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 15,
    val timeAdjustmentMinutes: Int = 0,
    val repeatMinutes: Int = 0,
    val soundOverride: MeeqatSound? = null,
    val playbackOverride: AudioPlaybackDuration? = null,
) {
    fun effectivePlayback(settings: AppSettings): AudioPlaybackDuration {
        val sound = soundOverride ?: settings.notificationSound
        return settings.playbackFor(sound, playbackOverride)
    }

    companion object {
        fun defaultFor(prayer: PrayerType): PerPrayerNotificationConfig =
            PerPrayerNotificationConfig(
                athanAlertEnabled = prayer != PrayerType.QIYAM,
                athanSoundEnabled = prayer.isObligatory,
                reminderEnabled = prayer.isObligatory && prayer != PrayerType.FAJR,
            )
    }
}

data class MethodUpdateBanner(
    val oldMethod: CalculationMethodOption,
    val newMethod: CalculationMethodOption,
    val countryCode: String,
)

data class AppSettings(
    val location: LocationConfig = LocationConfig(),
    val needsLocationSetup: Boolean = false,
    val calculationMethod: CalculationMethodOption = CalculationMethodOption.UMM_AL_QURA,
    val madhab: MadhabOption = MadhabOption.SHAFI,
    val highLatitudeRule: HighLatitudeOption = HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
    val customNames: Map<PrayerType, String> = emptyMap(),
    val notificationSound: MeeqatSound = MeeqatSound.ATHAN_CLASSIC,
    val alarmSound: MeeqatSound = MeeqatSound.FAJR_HORIZON,
    val customAudioDisplayName: String? = null,
    val customAudioFilePath: String? = null,
    val playbackDuration: AudioPlaybackDuration = AudioPlaybackDuration.FULL,
    val alarmPlaybackDuration: AlarmPlaybackDuration = AlarmPlaybackDuration.DEFAULT,
    val highReliabilityAthan: Boolean = false,
    val prayerNotifications: Map<PrayerType, PerPrayerNotificationConfig> =
        PrayerType.entries.associateWith { PerPrayerNotificationConfig.defaultFor(it) },
    val dynamicSkyTheme: Boolean = true,
    val todayTheme: TodayTheme = TodayTheme.LAKESIDE,
    val showSevenTimes: Boolean = todayTheme == TodayTheme.LAKESIDE,
    val hijri: HijriConfig = HijriConfig(),
    val alarmsMasterEnabled: Boolean = true,
    val alarmDeliveryMode: AlarmDeliveryMode = AlarmDeliveryMode.FULL_SCREEN_ALARM,
    val beforePrayerEnds: BeforePrayerEndsConfig = BeforePrayerEndsConfig(),
    val alarmBackground: AlarmBackground = AlarmBackground.PRAYER,
    val alarmSky: String? = null,
    val snoozeOptions: SnoozeOptions = SnoozeOptions(),
    // Match the prayer date, even for an Isha alarm that rings after midnight.
    val skippedAlarmDates: Map<Long, LocalDate> = emptyMap(),
    val travelerMode: Boolean = false,
    val homeBase: LocationConfig? = null,
    val travelPromptSeen: Boolean = false,
    val ishaWindowEndMode: IshaWindowEndMode = IshaWindowEndMode.NEXT_FAJR,
    val handledAutoMethodCountry: String? = "SA",
    val pendingMethodBanner: MethodUpdateBanner? = null,
    // GitHub Releases self-updater config (network access strictly isolated to data/updater/)
    val updateCheckInterval: UpdateCheckInterval = UpdateCheckInterval.DAILY,
    val updateWifiOnly: Boolean = true,
    val availableUpdateTag: String? = null,
) {
    val isSilentMode: Boolean
        get() = PrayerType.obligatoryPrayers.none { prayer ->
            prayerNotifications[prayer]?.athanSoundEnabled ?: true
        }

    fun notificationSoundFor(prayer: PrayerType): MeeqatSound =
        prayerNotifications[prayer]?.soundOverride ?: notificationSound

    fun playbackFor(sound: MeeqatSound, override: AudioPlaybackDuration?): AudioPlaybackDuration {
        val matching = override?.takeUnless { it is AudioPlaybackDuration.Custom && it.sound != sound }
        return (matching ?: playbackDuration).forSound(sound)
    }

    fun notificationPlaybackFor(prayer: PrayerType): AudioPlaybackDuration {
        val sound = notificationSoundFor(prayer)
        return prayerNotifications[prayer]?.effectivePlayback(this) ?: playbackDuration.forSound(sound)
    }

    fun alarmSoundFor(rule: PrayerAlarmRule): MeeqatSound = rule.sound ?: alarmSound

    fun alarmPlaybackFor(sound: MeeqatSound, override: AlarmPlaybackDuration?): AlarmPlaybackDuration {
        val matching = override
            ?.takeUnless { it is AlarmPlaybackDuration.Custom && it.sound != sound }
            ?.takeUnless {
                sound == MeeqatSound.SYSTEM_DEFAULT &&
                    (it is AlarmPlaybackDuration.Custom || it is AlarmPlaybackDuration.Full)
            }
        return (matching ?: alarmPlaybackDuration).forSound(sound)
    }

    fun alarmPlaybackFor(rule: PrayerAlarmRule): AlarmPlaybackDuration =
        alarmPlaybackFor(alarmSoundFor(rule), rule.playbackDuration)

    fun adjustmentFor(prayer: PrayerType): Int =
        (prayerNotifications[prayer]?.timeAdjustmentMinutes ?: 0).coerceIn(-190, 190)

    fun customNameOrNull(prayer: PrayerType): String? =
        customNames[prayer]?.trim()?.takeIf { it.isNotEmpty() }

    fun hasNewerUpdate(currentVersion: String): Boolean =
        availableUpdateTag?.let { com.meeqat.app.data.updater.SemVer.isNewer(it, currentVersion) } == true
}

data class DailyPrayerTimes(
    val localDate: LocalDate,
    val zoneId: ZoneId,
    val fajr: Instant,
    val sunrise: Instant,
    val dhuhr: Instant,
    val asr: Instant,
    val maghrib: Instant,
    val isha: Instant,
    val middleOfTheNight: Instant,
    val lastThirdOfTheNight: Instant,
) {
    fun timeFor(prayer: PrayerType): Instant = when (prayer) {
        PrayerType.FAJR -> fajr
        PrayerType.SUNRISE -> sunrise
        PrayerType.DHUHR -> dhuhr
        PrayerType.ASR -> asr
        PrayerType.MAGHRIB -> maghrib
        PrayerType.ISHA -> isha
        PrayerType.QIYAM -> lastThirdOfTheNight
    }

    fun allOrdered(): List<Pair<PrayerType, Instant>> =
        PrayerType.dailyPrayers.map { it to timeFor(it) }
}

data class ActivePrayerSnapshot(
    val currentPrayer: PrayerType,
    val currentPrayerStart: Instant,
    val nextPrayer: PrayerType,
    val nextPrayerStart: Instant,
    val progress: Float,
)
