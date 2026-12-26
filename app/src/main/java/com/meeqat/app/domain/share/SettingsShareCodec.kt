package com.meeqat.app.domain.share

import androidx.annotation.StringRes
import com.meeqat.app.R
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.domain.alarm.BeforePrayerEndsConfig
import com.meeqat.app.domain.alarm.BeforePrayerEndsTarget
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.platform.wallpaper.Background
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.floor

/**
 * User-selectable categories exported into or imported from a Meeqat share code (`MQ1-`).
 * Bit positions `0..7` are canonical across Android, macOS, and future platforms.
 */
internal enum class ShareCategory(
    val bitIndex: Int,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
) {
    CALCULATION(0, R.string.share_cat_calculation, R.string.share_cat_calculation_desc),
    SOUNDS(1, R.string.share_cat_sounds, R.string.share_cat_sounds_desc),
    NOTIFICATIONS(2, R.string.share_cat_notifications, R.string.share_cat_notifications_desc),
    ALARMS(3, R.string.share_cat_alarms, R.string.share_cat_alarms_desc),
    THEMES(4, R.string.share_cat_themes, R.string.share_cat_themes_desc),
    WALLPAPER(5, R.string.share_cat_wallpaper, R.string.share_cat_wallpaper_desc),
    PERSONALIZATION(6, R.string.share_cat_personalization, R.string.share_cat_personalization_desc),
    APP_PREFERENCES(7, R.string.share_cat_app_preferences, R.string.share_cat_app_preferences_desc);

    val bitMask: Int get() = 1 shl bitIndex

    companion object {
        val ALL: Set<ShareCategory> = entries.toSet()
    }
}

internal sealed class ShareCodeException(message: String) : Exception(message) {
    data object Empty : ShareCodeException("Share code is empty.")
    data object InvalidPrefix : ShareCodeException("Code must start with MQ1-.")
    data object InvalidBase64 : ShareCodeException("Share code contains invalid characters.")
    data object Corrupted : ShareCodeException("Share code is incomplete or corrupted.")
    data object InvalidChecksum : ShareCodeException("Share code checksum did not match.")
    data class UnsupportedVersion(val version: Int) :
        ShareCodeException("Share code version $version requires a newer version of Meeqat.")
    data object EmptySelection : ShareCodeException("Select at least one category to share.")
}

internal data class CalculationSharePayload(
    val calculationMethod: CalculationMethodOption,
    val madhab: MadhabOption,
    val highLatitudeRule: HighLatitudeOption,
    val hijri: HijriConfig,
    val timeAdjustments: Map<PrayerType, Int>,
)

internal data class SoundsSharePayload(
    val notificationSound: MeeqatSound,
    val playbackDuration: AudioPlaybackDuration,
    val alarmSound: MeeqatSound,
    val alarmPlaybackDuration: AlarmPlaybackDuration,
    val perPrayerSoundOverrides: Map<PrayerType, MeeqatSound>,
    val perPrayerPlaybackOverrides: Map<PrayerType, AudioPlaybackDuration>,
)

internal data class PrayerNotificationShareEntry(
    val athanAlertEnabled: Boolean,
    val athanSoundEnabled: Boolean,
    val reminderEnabled: Boolean,
    val reminderMinutesBefore: Int,
    val repeatMinutes: Int,
) {
    companion object {
        fun defaultFor(prayer: PrayerType): PrayerNotificationShareEntry {
            val def = PerPrayerNotificationConfig.defaultFor(prayer)
            return PrayerNotificationShareEntry(
                athanAlertEnabled = def.athanAlertEnabled,
                athanSoundEnabled = def.athanSoundEnabled,
                reminderEnabled = def.reminderEnabled,
                reminderMinutesBefore = def.reminderMinutesBefore,
                repeatMinutes = def.repeatMinutes,
            )
        }
    }
}

internal data class NotificationsSharePayload(
    val highReliabilityAthan: Boolean,
    val perPrayer: Map<PrayerType, PrayerNotificationShareEntry>,
)

internal data class AlarmsSharePayload(
    val alarmsMasterEnabled: Boolean,
    val ishaWindowEndMode: IshaWindowEndMode,
    val alarmDefaults: AlarmDefaults,
    val snoozeOptions: SnoozeOptions,
    val alarmBackground: AlarmBackground,
    val alarmSky: NightSky?,
    val rules: List<PrayerAlarmRule>,
)

internal data class ThemesSharePayload(
    val todayTheme: TodayTheme,
    val showSevenTimes: Boolean,
    val dynamicSkyTheme: Boolean,
)

internal data class WallpaperSharePayload(
    val style: WallpaperStyle,
)

internal data class PersonalizationSharePayload(
    val appLanguageCode: String?,
    val customNames: Map<PrayerType, String>,
)

internal data class AppPreferencesSharePayload(
    val updateCheckInterval: UpdateCheckInterval,
    val updateWifiOnly: Boolean,
)

internal data class ShareableSettingsBundle(
    val calculation: CalculationSharePayload? = null,
    val sounds: SoundsSharePayload? = null,
    val notifications: NotificationsSharePayload? = null,
    val alarms: AlarmsSharePayload? = null,
    val themes: ThemesSharePayload? = null,
    val wallpaper: WallpaperSharePayload? = null,
    val personalization: PersonalizationSharePayload? = null,
    val appPreferences: AppPreferencesSharePayload? = null,
    val alarmDeliveryMode: AlarmDeliveryMode? = null,
    val beforePrayerEnds: BeforePrayerEndsConfig? = null,
    val ignoredPlatformExtrasCount: Int = 0,
) {
    val includedCategories: Set<ShareCategory>
        get() = buildSet {
            if (calculation != null) add(ShareCategory.CALCULATION)
            if (sounds != null) add(ShareCategory.SOUNDS)
            if (notifications != null) add(ShareCategory.NOTIFICATIONS)
            if (alarms != null) add(ShareCategory.ALARMS)
            if (themes != null) add(ShareCategory.THEMES)
            if (wallpaper != null) add(ShareCategory.WALLPAPER)
            if (personalization != null) add(ShareCategory.PERSONALIZATION)
            if (appPreferences != null) add(ShareCategory.APP_PREFERENCES)
        }

    val orderedIncludedCategories: List<ShareCategory>
        get() = ShareCategory.entries.filter { it in includedCategories }

    fun referencesCustomAudio(selected: Set<ShareCategory>): Boolean {
        if (ShareCategory.SOUNDS in selected && sounds != null) {
            if (sounds.notificationSound == MeeqatSound.CUSTOM_IMPORTED ||
                sounds.alarmSound == MeeqatSound.CUSTOM_IMPORTED
            ) return true
            if (MeeqatSound.CUSTOM_IMPORTED in sounds.perPrayerSoundOverrides.values) return true
            if (sounds.playbackDuration is AudioPlaybackDuration.Custom &&
                sounds.playbackDuration.sound == MeeqatSound.CUSTOM_IMPORTED
            ) return true
            if (sounds.alarmPlaybackDuration is AlarmPlaybackDuration.Custom &&
                sounds.alarmPlaybackDuration.sound == MeeqatSound.CUSTOM_IMPORTED
            ) return true
            if (sounds.perPrayerPlaybackOverrides.values.any {
                    it is AudioPlaybackDuration.Custom && it.sound == MeeqatSound.CUSTOM_IMPORTED
                }
            ) return true
        }
        if (ShareCategory.ALARMS in selected && ShareCategory.SOUNDS in selected && alarms != null) {
            if (alarms.rules.any { r ->
                    r.sound == MeeqatSound.CUSTOM_IMPORTED ||
                        (r.playbackDuration is AlarmPlaybackDuration.Custom &&
                            r.playbackDuration.sound == MeeqatSound.CUSTOM_IMPORTED)
                }
            ) return true
        }
        return false
    }

    fun referencesCustomPhoto(selected: Set<ShareCategory>): Boolean {
        if (ShareCategory.ALARMS in selected && alarms?.alarmBackground == AlarmBackground.PHOTO) return true
        if (ShareCategory.WALLPAPER in selected && wallpaper?.style?.background == Background.PHOTO) return true
        return false
    }

    fun referencesNightSkies(selected: Set<ShareCategory>): Boolean {
        if (ShareCategory.ALARMS in selected &&
            alarms?.alarmBackground == AlarmBackground.SKY &&
            alarms.alarmSky != null
        ) return true
        if (ShareCategory.WALLPAPER in selected &&
            wallpaper?.style?.background == Background.SKIES &&
            wallpaper.style.skies.isNotEmpty()
        ) return true
        return false
    }
}

internal data class ShareApplyResult(
    val settings: AppSettings,
    val alarmRules: List<PrayerAlarmRule>,
    val alarmDefaults: AlarmDefaults,
    val wallpaperStyle: WallpaperStyle,
    val appLanguageCode: String?,
    val languageChanged: Boolean,
    val appliedCategories: Set<ShareCategory>,
    val fellBackCustomAudio: Boolean,
    val fellBackCustomPhoto: Boolean,
    val referencesNightSkies: Boolean,
    val ignoredPlatformExtrasCount: Int,
)

/**
 * Compact cross-platform bit-packed + optional raw-DEFLATE + CRC-16 settings share codec (`MQ1-`).
 * Wire-compatible bit-for-bit with macOS `SettingsShareCodec.swift`.
 */
internal object SettingsShareCodec {
    const val PREFIX = "MQ1-"
    const val FORMAT_VERSION = 1
    private const val ALERT_EXTRAS_TAG = 0x11
    private const val WALLPAPER_EXTRAS_TAG = 0x12
    private const val MAX_DECOMPRESSED_BYTES = 32_768
    private const val MAX_ALARM_RULES = 64
    private const val MAX_STRING_BYTES = 200

    private val canonicalMethods = listOf(
        CalculationMethodOption.MUSLIM_WORLD_LEAGUE,
        CalculationMethodOption.EGYPTIAN,
        CalculationMethodOption.KARACHI,
        CalculationMethodOption.UMM_AL_QURA,
        CalculationMethodOption.DUBAI,
        CalculationMethodOption.MOONSIGHTING_COMMITTEE,
        CalculationMethodOption.NORTH_AMERICA,
        CalculationMethodOption.KUWAIT,
        CalculationMethodOption.QATAR,
        CalculationMethodOption.SINGAPORE,
        CalculationMethodOption.TEHRAN,
        CalculationMethodOption.TURKEY,
        CalculationMethodOption.JORDAN,
        CalculationMethodOption.EDMONTON,
    )

    private val canonicalMadhabs = listOf(MadhabOption.SHAFI, MadhabOption.HANAFI)

    private val canonicalHighLat = listOf(
        HighLatitudeOption.MIDDLE_OF_THE_NIGHT,
        HighLatitudeOption.SEVENTH_OF_THE_NIGHT,
        HighLatitudeOption.TWILIGHT_ANGLE,
    )

    private val canonicalHijriModes = listOf(
        HijriCalendarMode.UMM_AL_QURA,
        HijriCalendarMode.ISLAMIC_CIVIL,
        HijriCalendarMode.ISLAMIC_TABULAR,
    )

    private val canonicalSounds = listOf(
        MeeqatSound.ATHAN_CLASSIC,
        MeeqatSound.ATHAN_AAQIB,
        MeeqatSound.HIJAZ_DAWN,
        MeeqatSound.BRASS_SANCTUARY,
        MeeqatSound.FAJR_HORIZON,
        MeeqatSound.CRESCENT_ECHO,
        MeeqatSound.MEDINA_BREEZE,
        MeeqatSound.SOFT_PULSE,
        MeeqatSound.SYSTEM_DEFAULT,
        MeeqatSound.CUSTOM_IMPORTED,
    )

    private val canonicalTimingModes = listOf(
        AlarmTimingMode.MINUTES_BEFORE_END,
        AlarmTimingMode.PERCENT_ELAPSED,
        AlarmTimingMode.OFFSET_FROM_START,
    )

    private val canonicalIshaEnd = listOf(
        IshaWindowEndMode.NEXT_FAJR,
        IshaWindowEndMode.ISLAMIC_MIDNIGHT,
    )

    private val canonicalAlarmBg = listOf(
        AlarmBackground.PRAYER,
        AlarmBackground.CLASSIC,
        AlarmBackground.PHOTO,
        AlarmBackground.SKY,
    )

    private val canonicalThemes = listOf(TodayTheme.LAKESIDE, TodayTheme.ARCHITECTURE)

    private val canonicalWallBg = listOf(
        Background.NIGHT,
        Background.LAKE,
        Background.ARCHES,
        Background.PHOTO,
        Background.SKIES,
    )

    private val canonicalLanguages: List<String?> = listOf(
        null, "en", "ar", "tr", "id", "ms", "ur", "fr", "de", "es",
    )

    private val canonicalUpdateIntervals = listOf(
        UpdateCheckInterval.OFF,
        UpdateCheckInterval.EVERY_12H,
        UpdateCheckInterval.DAILY,
    )

    private val reminderPresets = listOf(5, 10, 15, 30)

    private val canonicalPrayers = listOf(
        PrayerType.FAJR,
        PrayerType.SUNRISE,
        PrayerType.DHUHR,
        PrayerType.ASR,
        PrayerType.MAGHRIB,
        PrayerType.ISHA,
        PrayerType.QIYAM,
    )

    private val dailyPrayers = listOf(
        PrayerType.FAJR,
        PrayerType.SUNRISE,
        PrayerType.DHUHR,
        PrayerType.ASR,
        PrayerType.MAGHRIB,
        PrayerType.ISHA,
    )

    private val allSkies: List<NightSky> = NightSky.entries

    // MARK: - Encode

    fun encode(
        settings: AppSettings,
        alarmRules: List<PrayerAlarmRule>,
        alarmDefaults: AlarmDefaults,
        wallpaperStyle: WallpaperStyle,
        appLanguageCode: String?,
        categories: Set<ShareCategory>,
    ): String {
        if (categories.isEmpty()) throw ShareCodeException.EmptySelection

        var mask = 0
        for (cat in categories) mask = mask or cat.bitMask

        val writer = BitWriter()
        writer.writeBits(mask, 8)

        if (ShareCategory.CALCULATION in categories) {
            encodeCalculation(settings, writer)
        }
        if (ShareCategory.SOUNDS in categories) {
            encodeSounds(settings, writer)
        }
        if (ShareCategory.NOTIFICATIONS in categories) {
            encodeNotifications(settings, writer)
        }
        if (ShareCategory.ALARMS in categories) {
            encodeAlarms(
                settings = settings,
                alarmRules = alarmRules,
                alarmDefaults = alarmDefaults,
                includeSounds = ShareCategory.SOUNDS in categories,
                w = writer,
            )
        }
        if (ShareCategory.THEMES in categories) {
            encodeThemes(settings, writer)
        }
        if (ShareCategory.WALLPAPER in categories) {
            encodeWallpaper(wallpaperStyle, writer)
        }
        if (ShareCategory.PERSONALIZATION in categories) {
            encodePersonalization(settings, normalizeLanguageCode(appLanguageCode), writer)
        }
        if (ShareCategory.APP_PREFERENCES in categories) {
            encodeAppPreferences(settings, writer)
        }

        val basePayload = writer.finishBytes()
        val payloadOut = ByteArrayOutputStream(basePayload.size + 8)
        payloadOut.write(basePayload)

        val emitDelivery = ShareCategory.ALARMS in categories &&
            settings.alarmDeliveryMode != AlarmDeliveryMode.FULL_SCREEN_ALARM
        val emitBpe = ShareCategory.NOTIFICATIONS in categories &&
            settings.beforePrayerEnds != BeforePrayerEndsConfig()
        if (emitDelivery || emitBpe) {
            val alertWriter = BitWriter()
            alertWriter.writeBit(emitDelivery)
            if (emitDelivery) {
                alertWriter.writeBit(settings.alarmDeliveryMode == AlarmDeliveryMode.POPUP_NOTIFICATION)
            }
            alertWriter.writeBit(emitBpe)
            if (emitBpe) {
                val bpe = settings.beforePrayerEnds
                alertWriter.writeBit(bpe.enabled)
                alertWriter.writeBits(bpe.clampedLeadMinutes, 7)
                alertWriter.writeBit(bpe.repeatEnabled)
                alertWriter.writeBits(bpe.clampedRepeatInterval, 6)
                alertWriter.writeBits(bpe.sanitizedTargetsMask, 7)
                alertWriter.writeBit(bpe.playSound)
            }
            val alertBytes = alertWriter.finishBytes()
            payloadOut.write(ALERT_EXTRAS_TAG)
            writeVarUintByte(alertBytes.size, payloadOut)
            payloadOut.write(alertBytes)
        }
        if (ShareCategory.WALLPAPER in categories && !wallpaperStyle.showText) {
            val wallExtWriter = BitWriter()
            wallExtWriter.writeBit(wallpaperStyle.showText)
            val wallExtBytes = wallExtWriter.finishBytes()
            payloadOut.write(WALLPAPER_EXTRAS_TAG)
            writeVarUintByte(wallExtBytes.size, payloadOut)
            payloadOut.write(wallExtBytes)
        }
        val payload = payloadOut.toByteArray()

        var isCompressed = false
        var body = payload
        val compressed = rawDeflateCompress(payload)
        if (compressed != null && compressed.size < payload.size) {
            isCompressed = true
            body = compressed
        }

        val flags = (FORMAT_VERSION and 0x07) or (if (isCompressed) 0x08 else 0x00)
        val frame = ByteArray(1 + body.size + 2)
        frame[0] = flags.toByte()
        System.arraycopy(body, 0, frame, 1, body.size)
        val crc = crc16CCITT(frame, 0, 1 + body.size)
        frame[1 + body.size] = ((crc ushr 8) and 0xFF).toByte()
        frame[2 + body.size] = (crc and 0xFF).toByte()

        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(frame)
    }

    // MARK: - Decode

    fun decode(rawCode: String): ShareableSettingsBundle {
        val stripped = rawCode.filterNot { it.isWhitespace() }
        if (stripped.isEmpty()) throw ShareCodeException.Empty

        val upperPrefix = stripped.take(4).uppercase()
        if (upperPrefix != "MQ1-" && upperPrefix != "MQ1:") {
            if (stripped.length >= 4 &&
                stripped.substring(0, 2).uppercase() == "MQ" &&
                stripped[2].isDigit() &&
                (stripped[3] == '-' || stripped[3] == ':')
            ) {
                val version = stripped[2].digitToInt()
                if (version != FORMAT_VERSION) throw ShareCodeException.UnsupportedVersion(version)
            }
            throw ShareCodeException.InvalidPrefix
        }

        val b64Part = stripped.drop(4)
        if (b64Part.isEmpty()) throw ShareCodeException.Corrupted
        val frame = base64UrlDecode(b64Part) ?: throw ShareCodeException.InvalidBase64
        if (frame.size < 4) throw ShareCodeException.Corrupted

        val expectedCrc = ((frame[frame.size - 2].toInt() and 0xFF) shl 8) or
            (frame[frame.size - 1].toInt() and 0xFF)
        if (crc16CCITT(frame, 0, frame.size - 2) != expectedCrc) {
            throw ShareCodeException.InvalidChecksum
        }

        val flags = frame[0].toInt() and 0xFF
        val version = flags and 0x07
        if (version != FORMAT_VERSION) throw ShareCodeException.UnsupportedVersion(version)
        val isCompressed = (flags and 0x08) != 0

        val rawBody = frame.copyOfRange(1, frame.size - 2)
        if (rawBody.isEmpty()) throw ShareCodeException.Corrupted

        val payload = if (isCompressed) {
            rawDeflateDecompress(rawBody)?.takeIf { it.isNotEmpty() } ?: throw ShareCodeException.Corrupted
        } else {
            rawBody
        }

        val reader = BitReader(payload)
        val mask = reader.readBits(8)
        if (mask == 0) throw ShareCodeException.Corrupted

        val calculation = if ((mask and ShareCategory.CALCULATION.bitMask) != 0) decodeCalculation(reader) else null
        val sounds = if ((mask and ShareCategory.SOUNDS.bitMask) != 0) decodeSounds(reader) else null
        val notifications = if ((mask and ShareCategory.NOTIFICATIONS.bitMask) != 0) decodeNotifications(reader) else null
        val alarms = if ((mask and ShareCategory.ALARMS.bitMask) != 0) decodeAlarms(reader) else null
        val themes = if ((mask and ShareCategory.THEMES.bitMask) != 0) decodeThemes(reader) else null
        var wallpaper = if ((mask and ShareCategory.WALLPAPER.bitMask) != 0) decodeWallpaper(reader) else null
        val personalization = if ((mask and ShareCategory.PERSONALIZATION.bitMask) != 0) decodePersonalization(reader) else null
        val appPreferences = if ((mask and ShareCategory.APP_PREFERENCES.bitMask) != 0) decodeAppPreferences(reader) else null

        // Parse known cross-platform TLVs (0x11) and skip other-platform TLVs (e.g., macOS 0x10).
        reader.alignToByte()
        val offset = intArrayOf(reader.byteOffset)
        var ignoredExtras = 0
        var alarmDeliveryMode: AlarmDeliveryMode? = null
        var beforePrayerEnds: BeforePrayerEndsConfig? = null
        while (offset[0] < payload.size) {
            val tag = payload[offset[0]++].toInt() and 0xFF
            val length = readVarUint(payload, offset)
            if (length < 0 || offset[0] + length > payload.size) throw ShareCodeException.Corrupted
            val slice = payload.copyOfRange(offset[0], offset[0] + length)
            offset[0] += length
            if (tag == ALERT_EXTRAS_TAG) {
                val extReader = BitReader(slice)
                if (extReader.readBit()) {
                    alarmDeliveryMode = if (extReader.readBit()) {
                        AlarmDeliveryMode.POPUP_NOTIFICATION
                    } else {
                        AlarmDeliveryMode.FULL_SCREEN_ALARM
                    }
                }
                if (extReader.readBit()) {
                    val bpeEnabled = extReader.readBit()
                    val lead = extReader.readBits(7)
                    val repOn = extReader.readBit()
                    val repMin = extReader.readBits(6)
                    val targets = extReader.readBits(7)
                    val sound = extReader.readBit()
                    if (lead !in BeforePrayerEndsConfig.LEAD_RANGE || repMin !in BeforePrayerEndsConfig.REPEAT_RANGE) {
                        throw ShareCodeException.Corrupted
                    }
                    beforePrayerEnds = BeforePrayerEndsConfig(
                        enabled = bpeEnabled,
                        leadMinutes = lead,
                        repeatEnabled = repOn,
                        repeatIntervalMinutes = repMin,
                        enabledTargetsMask = targets,
                        playSound = sound,
                    )
                }
            } else if (tag == WALLPAPER_EXTRAS_TAG) {
                val extReader = BitReader(slice)
                val showText = extReader.readBit()
                wallpaper = wallpaper?.let { it.copy(style = it.style.copy(showText = showText)) }
            } else {
                ignoredExtras++
            }
        }

        return ShareableSettingsBundle(
            calculation = calculation,
            sounds = sounds,
            notifications = notifications,
            alarms = alarms,
            themes = themes,
            wallpaper = wallpaper,
            personalization = personalization,
            appPreferences = appPreferences,
            alarmDeliveryMode = alarmDeliveryMode,
            beforePrayerEnds = beforePrayerEnds,
            ignoredPlatformExtrasCount = ignoredExtras,
        )
    }

    // MARK: - Apply

    fun apply(
        bundle: ShareableSettingsBundle,
        selectedCategories: Set<ShareCategory>,
        currentSettings: AppSettings,
        currentAlarmRules: List<PrayerAlarmRule>,
        currentAlarmDefaults: AlarmDefaults,
        currentWallpaperStyle: WallpaperStyle,
        currentLanguageCode: String?,
        hasLocalCustomAudio: Boolean,
        hasLocalAlarmPhoto: Boolean,
        hasLocalWallpaperPhoto: Boolean,
    ): ShareApplyResult {
        val effective = selectedCategories.intersect(bundle.includedCategories)
        var settings = currentSettings
        var rules = currentAlarmRules
        var defaults = currentAlarmDefaults
        var wallpaper = currentWallpaperStyle
        var languageCode = currentLanguageCode
        var languageChanged = false
        var fellBackAudio = false
        var fellBackPhoto = false

        fun sanitizeSound(sound: MeeqatSound, fallback: MeeqatSound): MeeqatSound {
            if (sound == MeeqatSound.CUSTOM_IMPORTED && !hasLocalCustomAudio) {
                fellBackAudio = true
                return fallback
            }
            return sound
        }

        fun sanitizeOptionalSound(sound: MeeqatSound?): MeeqatSound? {
            if (sound == null) return null
            if (sound == MeeqatSound.CUSTOM_IMPORTED && !hasLocalCustomAudio) {
                fellBackAudio = true
                return null
            }
            return sound
        }

        fun sanitizeAudioPlayback(dur: AudioPlaybackDuration, targetSound: MeeqatSound): AudioPlaybackDuration {
            if (dur is AudioPlaybackDuration.Custom &&
                dur.sound == MeeqatSound.CUSTOM_IMPORTED &&
                !hasLocalCustomAudio
            ) {
                fellBackAudio = true
                return AudioPlaybackDuration.FULL
            }
            return dur.forSound(targetSound)
        }

        fun sanitizeOptionalAudioPlayback(
            dur: AudioPlaybackDuration?,
            targetSound: MeeqatSound,
        ): AudioPlaybackDuration? {
            if (dur == null) return null
            if (dur is AudioPlaybackDuration.Custom &&
                dur.sound == MeeqatSound.CUSTOM_IMPORTED &&
                !hasLocalCustomAudio
            ) {
                fellBackAudio = true
                return null
            }
            if (dur is AudioPlaybackDuration.Custom && dur.sound != targetSound) return null
            return dur.forSound(targetSound)
        }

        fun sanitizeAlarmPlayback(dur: AlarmPlaybackDuration, targetSound: MeeqatSound): AlarmPlaybackDuration {
            if (dur is AlarmPlaybackDuration.Custom &&
                dur.sound == MeeqatSound.CUSTOM_IMPORTED &&
                !hasLocalCustomAudio
            ) {
                fellBackAudio = true
                return AlarmPlaybackDuration.DEFAULT
            }
            return dur.forSound(targetSound)
        }

        fun sanitizeOptionalAlarmPlayback(
            dur: AlarmPlaybackDuration?,
            targetSound: MeeqatSound,
        ): AlarmPlaybackDuration? {
            if (dur == null) return null
            if (dur is AlarmPlaybackDuration.Custom &&
                dur.sound == MeeqatSound.CUSTOM_IMPORTED &&
                !hasLocalCustomAudio
            ) {
                fellBackAudio = true
                return null
            }
            if (dur is AlarmPlaybackDuration.Custom && dur.sound != targetSound) return null
            return dur.forSound(targetSound)
        }

        val notifMap = settings.prayerNotifications.toMutableMap()

        // 0. Calculation & Hijri
        if (ShareCategory.CALCULATION in effective && bundle.calculation != null) {
            val calc = bundle.calculation
            for (p in dailyPrayers) {
                val existing = notifMap[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                notifMap[p] = existing.copy(
                    timeAdjustmentMinutes = (calc.timeAdjustments[p] ?: 0).coerceIn(-190, 190),
                )
            }
            settings = settings.copy(
                calculationMethod = calc.calculationMethod,
                madhab = calc.madhab,
                highLatitudeRule = calc.highLatitudeRule,
                hijri = HijriConfig(calc.hijri.mode, calc.hijri.clampedOffset),
                pendingMethodBanner = null,
                handledAutoMethodCountry = settings.location.countryCode,
                prayerNotifications = notifMap.toMap(),
            )
        }

        // 1. Sounds
        if (ShareCategory.SOUNDS in effective && bundle.sounds != null) {
            val sounds = bundle.sounds
            val notifSound = sanitizeSound(sounds.notificationSound, MeeqatSound.ATHAN_CLASSIC)
            val alarmSound = sanitizeSound(sounds.alarmSound, MeeqatSound.FAJR_HORIZON)
            for (p in dailyPrayers) {
                val existing = notifMap[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                val overrideSound = sanitizeOptionalSound(sounds.perPrayerSoundOverrides[p])
                val effectiveSound = overrideSound ?: notifSound
                notifMap[p] = existing.copy(
                    soundOverride = overrideSound,
                    playbackOverride = sanitizeOptionalAudioPlayback(
                        sounds.perPrayerPlaybackOverrides[p],
                        effectiveSound,
                    ),
                )
            }
            settings = settings.copy(
                notificationSound = notifSound,
                playbackDuration = sanitizeAudioPlayback(sounds.playbackDuration, notifSound),
                alarmSound = alarmSound,
                alarmPlaybackDuration = sanitizeAlarmPlayback(sounds.alarmPlaybackDuration, alarmSound),
                prayerNotifications = notifMap.toMap(),
            )
        }

        // 2. Notifications
        if (ShareCategory.NOTIFICATIONS in effective && bundle.notifications != null) {
            val notifs = bundle.notifications
            for (p in dailyPrayers) {
                val existing = notifMap[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                val incoming = notifs.perPrayer[p] ?: PrayerNotificationShareEntry.defaultFor(p)
                notifMap[p] = existing.copy(
                    athanAlertEnabled = incoming.athanAlertEnabled,
                    athanSoundEnabled = incoming.athanSoundEnabled,
                    reminderEnabled = incoming.reminderEnabled,
                    reminderMinutesBefore = incoming.reminderMinutesBefore.coerceIn(1, 120),
                    repeatMinutes = incoming.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES),
                )
            }
            settings = settings.copy(
                highReliabilityAthan = notifs.highReliabilityAthan,
                beforePrayerEnds = bundle.beforePrayerEnds ?: BeforePrayerEndsConfig(),
                prayerNotifications = notifMap.toMap(),
            )
        }

        // 3. Alarms
        if (ShareCategory.ALARMS in effective && bundle.alarms != null) {
            val alarms = bundle.alarms
            defaults = alarms.alarmDefaults
            val (resolvedBg, resolvedSky) = when {
                alarms.alarmBackground == AlarmBackground.PHOTO && !hasLocalAlarmPhoto -> {
                    fellBackPhoto = true
                    AlarmBackground.PRAYER to null
                }
                alarms.alarmBackground == AlarmBackground.SKY -> {
                    if (alarms.alarmSky != null) AlarmBackground.SKY to alarms.alarmSky.asset.name
                    else AlarmBackground.PRAYER to null
                }
                else -> alarms.alarmBackground to null
            }
            settings = settings.copy(
                alarmsMasterEnabled = alarms.alarmsMasterEnabled,
                alarmDeliveryMode = bundle.alarmDeliveryMode ?: AlarmDeliveryMode.FULL_SCREEN_ALARM,
                ishaWindowEndMode = alarms.ishaWindowEndMode,
                snoozeOptions = alarms.snoozeOptions,
                skippedAlarmDates = emptyMap(),
                alarmBackground = resolvedBg,
                alarmSky = resolvedSky,
            )

            val applyRuleSounds = ShareCategory.SOUNDS in effective
            rules = alarms.rules.map { rule ->
                if (applyRuleSounds) {
                    val ruleSound = sanitizeOptionalSound(rule.sound)
                    val targetSound = ruleSound ?: settings.alarmSound
                    rule.copy(
                        id = 0L,
                        sound = ruleSound,
                        playbackDuration = sanitizeOptionalAlarmPlayback(rule.playbackDuration, targetSound),
                    )
                } else {
                    rule.copy(id = 0L, sound = null, playbackDuration = null)
                }
            }
        }

        // 4. Themes
        if (ShareCategory.THEMES in effective && bundle.themes != null) {
            settings = settings.copy(
                todayTheme = bundle.themes.todayTheme,
                showSevenTimes = bundle.themes.showSevenTimes,
                dynamicSkyTheme = bundle.themes.dynamicSkyTheme,
            )
        }

        // 5. Wallpaper
        if (ShareCategory.WALLPAPER in effective && bundle.wallpaper != null) {
            var next = bundle.wallpaper.style.copy(
                photoRevision = currentWallpaperStyle.photoRevision,
                firstSlot = currentWallpaperStyle.firstSlot,
            )
            if (next.background == Background.PHOTO && !hasLocalWallpaperPhoto) {
                fellBackPhoto = true
                next = next.copy(background = Background.NIGHT)
            }
            if (next.background == Background.SKIES && next.skies.isEmpty()) {
                next = next.copy(background = Background.NIGHT)
            }
            wallpaper = next
        }

        // 6. Personalization
        if (ShareCategory.PERSONALIZATION in effective && bundle.personalization != null) {
            languageCode = bundle.personalization.appLanguageCode
            languageChanged = true
            val cleaned = buildMap {
                for (p in dailyPrayers) {
                    val raw = bundle.personalization.customNames[p]?.trim().orEmpty()
                    if (raw.isNotEmpty()) put(p, raw)
                }
            }
            settings = settings.copy(customNames = cleaned)
        }

        // 7. App preferences
        if (ShareCategory.APP_PREFERENCES in effective && bundle.appPreferences != null) {
            settings = settings.copy(
                updateCheckInterval = bundle.appPreferences.updateCheckInterval,
                updateWifiOnly = bundle.appPreferences.updateWifiOnly,
            )
        }

        return ShareApplyResult(
            settings = settings,
            alarmRules = rules,
            alarmDefaults = defaults,
            wallpaperStyle = wallpaper,
            appLanguageCode = languageCode,
            languageChanged = languageChanged,
            appliedCategories = effective,
            fellBackCustomAudio = fellBackAudio,
            fellBackCustomPhoto = fellBackPhoto,
            referencesNightSkies = bundle.referencesNightSkies(effective),
            ignoredPlatformExtrasCount = bundle.ignoredPlatformExtrasCount,
        )
    }

    // MARK: - Section Encoders / Decoders

    private fun encodeCalculation(settings: AppSettings, w: BitWriter) {
        w.writeBits(canonicalMethods.indexOf(settings.calculationMethod).takeIf { it >= 0 } ?: 3, 4)
        w.writeBits(canonicalMadhabs.indexOf(settings.madhab).takeIf { it >= 0 } ?: 0, 1)
        w.writeBits(canonicalHighLat.indexOf(settings.highLatitudeRule).takeIf { it >= 0 } ?: 0, 2)
        w.writeBits(canonicalHijriModes.indexOf(settings.hijri.mode).takeIf { it >= 0 } ?: 0, 2)
        w.writeBits(settings.hijri.clampedOffset + 2, 3)

        var adjMask = 0
        for (i in dailyPrayers.indices) {
            if (settings.adjustmentFor(dailyPrayers[i]) != 0) adjMask = adjMask or (1 shl i)
        }
        w.writeBit(adjMask != 0)
        if (adjMask != 0) {
            w.writeBits(adjMask, 6)
            for (i in dailyPrayers.indices) {
                if ((adjMask and (1 shl i)) != 0) {
                    w.writeBits(settings.adjustmentFor(dailyPrayers[i]) + 190, 9)
                }
            }
        }
    }

    private fun decodeCalculation(r: BitReader): CalculationSharePayload {
        val methodIdx = r.readBits(4)
        val madhabIdx = r.readBits(1)
        val highLatIdx = r.readBits(2)
        val hijriModeIdx = r.readBits(2)
        val hijriOffRaw = r.readBits(3)
        if (methodIdx >= canonicalMethods.size ||
            madhabIdx >= canonicalMadhabs.size ||
            highLatIdx >= canonicalHighLat.size ||
            hijriModeIdx >= canonicalHijriModes.size ||
            hijriOffRaw > 4
        ) throw ShareCodeException.Corrupted

        val adjustments = mutableMapOf<PrayerType, Int>()
        if (r.readBit()) {
            val adjMask = r.readBits(6)
            for (i in dailyPrayers.indices) {
                if ((adjMask and (1 shl i)) != 0) {
                    val raw = r.readBits(9)
                    if (raw > 380) throw ShareCodeException.Corrupted
                    adjustments[dailyPrayers[i]] = raw - 190
                }
            }
        }
        return CalculationSharePayload(
            calculationMethod = canonicalMethods[methodIdx],
            madhab = canonicalMadhabs[madhabIdx],
            highLatitudeRule = canonicalHighLat[highLatIdx],
            hijri = HijriConfig(canonicalHijriModes[hijriModeIdx], hijriOffRaw - 2),
            timeAdjustments = adjustments,
        )
    }

    private fun encodeSounds(settings: AppSettings, w: BitWriter) {
        w.writeBits(soundId(settings.notificationSound), 4)
        encodeAudioPlayback(settings.playbackDuration, w)
        w.writeBits(soundId(settings.alarmSound), 4)
        encodeAlarmPlayback(settings.alarmPlaybackDuration, w)

        var overrideMask = 0
        for (i in dailyPrayers.indices) {
            val cfg = settings.prayerNotifications[dailyPrayers[i]] ?: PerPrayerNotificationConfig.defaultFor(dailyPrayers[i])
            if (cfg.soundOverride != null || cfg.playbackOverride != null) {
                overrideMask = overrideMask or (1 shl i)
            }
        }
        w.writeBit(overrideMask != 0)
        if (overrideMask != 0) {
            w.writeBits(overrideMask, 6)
            for (i in dailyPrayers.indices) {
                if ((overrideMask and (1 shl i)) == 0) continue
                val cfg = settings.prayerNotifications[dailyPrayers[i]] ?: PerPrayerNotificationConfig.defaultFor(dailyPrayers[i])
                w.writeBit(cfg.soundOverride != null)
                if (cfg.soundOverride != null) w.writeBits(soundId(cfg.soundOverride), 4)
                w.writeBit(cfg.playbackOverride != null)
                if (cfg.playbackOverride != null) encodeAudioPlayback(cfg.playbackOverride, w)
            }
        }
    }

    private fun decodeSounds(r: BitReader): SoundsSharePayload {
        val notifSound = readSound(r)
        val playback = decodeAudioPlayback(r)
        val alarmSound = readSound(r)
        val alarmPlayback = decodeAlarmPlayback(r)

        val soundOverrides = mutableMapOf<PrayerType, MeeqatSound>()
        val playbackOverrides = mutableMapOf<PrayerType, AudioPlaybackDuration>()
        if (r.readBit()) {
            val mask = r.readBits(6)
            for (i in dailyPrayers.indices) {
                if ((mask and (1 shl i)) == 0) continue
                val prayer = dailyPrayers[i]
                if (r.readBit()) soundOverrides[prayer] = readSound(r)
                if (r.readBit()) playbackOverrides[prayer] = decodeAudioPlayback(r)
            }
        }
        return SoundsSharePayload(
            notificationSound = notifSound,
            playbackDuration = playback,
            alarmSound = alarmSound,
            alarmPlaybackDuration = alarmPlayback,
            perPrayerSoundOverrides = soundOverrides,
            perPrayerPlaybackOverrides = playbackOverrides,
        )
    }

    private fun encodeNotifications(settings: AppSettings, w: BitWriter) {
        w.writeBit(settings.highReliabilityAthan)
        var diffMask = 0
        for (i in dailyPrayers.indices) {
            val p = dailyPrayers[i]
            val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
            val entry = PrayerNotificationShareEntry(
                athanAlertEnabled = cfg.athanAlertEnabled,
                athanSoundEnabled = cfg.athanSoundEnabled,
                reminderEnabled = cfg.reminderEnabled,
                reminderMinutesBefore = cfg.reminderMinutesBefore.coerceIn(1, 120),
                repeatMinutes = cfg.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES),
            )
            if (entry != PrayerNotificationShareEntry.defaultFor(p)) {
                diffMask = diffMask or (1 shl i)
            }
        }
        w.writeBits(diffMask, 6)
        for (i in dailyPrayers.indices) {
            if ((diffMask and (1 shl i)) == 0) continue
            val p = dailyPrayers[i]
            val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
            w.writeBit(cfg.athanAlertEnabled)
            w.writeBit(cfg.athanSoundEnabled)
            w.writeBit(cfg.reminderEnabled)
            if (cfg.reminderEnabled) {
                val mins = cfg.reminderMinutesBefore.coerceIn(1, 120)
                val presetIdx = reminderPresets.indexOf(mins)
                if (presetIdx >= 0) {
                    w.writeBit(true)
                    w.writeBits(presetIdx, 2)
                } else {
                    w.writeBit(false)
                    w.writeBits(mins, 7)
                }
            }
            val rep = cfg.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES)
            w.writeBit(rep > 0)
            if (rep > 0) w.writeBits(rep, 11)
        }
    }

    private fun decodeNotifications(r: BitReader): NotificationsSharePayload {
        val highRel = r.readBit()
        val diffMask = r.readBits(6)
        val perPrayer = mutableMapOf<PrayerType, PrayerNotificationShareEntry>()
        for (i in dailyPrayers.indices) {
            val p = dailyPrayers[i]
            val def = PrayerNotificationShareEntry.defaultFor(p)
            if ((diffMask and (1 shl i)) == 0) {
                perPrayer[p] = def
                continue
            }
            val alert = r.readBit()
            val sound = r.readBit()
            val rem = r.readBit()
            val remMins = if (rem) {
                if (r.readBit()) reminderPresets[r.readBits(2)]
                else r.readBits(7).also { if (it !in 1..120) throw ShareCodeException.Corrupted }
            } else {
                def.reminderMinutesBefore
            }
            val repMins = if (r.readBit()) {
                r.readBits(11).also { if (it !in 1..MAX_REPEAT_MINUTES) throw ShareCodeException.Corrupted }
            } else {
                0
            }
            perPrayer[p] = PrayerNotificationShareEntry(
                athanAlertEnabled = alert,
                athanSoundEnabled = sound,
                reminderEnabled = rem,
                reminderMinutesBefore = remMins,
                repeatMinutes = repMins,
            )
        }
        return NotificationsSharePayload(highReliabilityAthan = highRel, perPrayer = perPrayer)
    }

    private fun encodeAlarms(
        settings: AppSettings,
        alarmRules: List<PrayerAlarmRule>,
        alarmDefaults: AlarmDefaults,
        includeSounds: Boolean,
        w: BitWriter,
    ) {
        w.writeBit(settings.alarmsMasterEnabled)
        w.writeBits(canonicalIshaEnd.indexOf(settings.ishaWindowEndMode).takeIf { it >= 0 } ?: 0, 1)

        val defaultDefaults = AlarmDefaults()
        val customDefaults = alarmDefaults != defaultDefaults
        w.writeBit(customDefaults)
        if (customDefaults) {
            w.writeBits(alarmDefaults.weekdayMask and 0x7F, 7)
            w.writeBit(alarmDefaults.repeatMinutes > 0)
            if (alarmDefaults.repeatMinutes > 0) {
                w.writeBits(alarmDefaults.repeatMinutes.coerceAtMost(MAX_REPEAT_MINUTES), 11)
            }
        }

        w.writeBit(settings.snoozeOptions.superEnabled)
        w.writeBit(settings.snoozeOptions.finalEnabled)
        if (settings.snoozeOptions.finalEnabled) {
            w.writeBits(settings.snoozeOptions.minutesBeforeEnd.coerceIn(1, 60), 6)
        }

        w.writeBits(canonicalAlarmBg.indexOf(settings.alarmBackground).takeIf { it >= 0 } ?: 0, 2)
        if (settings.alarmBackground == AlarmBackground.SKY) {
            val skyIdx = allSkies.indexOfFirst { it.asset.name == settings.alarmSky }
            w.writeBit(skyIdx >= 0)
            if (skyIdx >= 0) w.writeBits(skyIdx, 6)
        }

        val bounded = alarmRules.take(MAX_ALARM_RULES)
        w.writeVarUint(bounded.size)
        for (rule in bounded) {
            w.writeBits(canonicalPrayers.indexOf(rule.prayer).takeIf { it >= 0 } ?: 0, 3)
            w.writeBit(rule.enabled)
            w.writeBits(canonicalTimingModes.indexOf(rule.timingMode).takeIf { it >= 0 } ?: 0, 2)
            when (rule.timingMode) {
                AlarmTimingMode.MINUTES_BEFORE_END -> {
                    val v = rule.value.coerceIn(1, 360)
                    if (v <= 63) {
                        w.writeBit(true)
                        w.writeBits(v, 6)
                    } else {
                        w.writeBit(false)
                        w.writeBits(v, 9)
                    }
                }
                AlarmTimingMode.PERCENT_ELAPSED -> {
                    w.writeBits(rule.value.coerceIn(1, 99), 7)
                }
                AlarmTimingMode.OFFSET_FROM_START -> {
                    val v = rule.value.coerceIn(-180, 180)
                    if (v in 0..63) {
                        w.writeBit(true)
                        w.writeBits(v, 6)
                    } else {
                        w.writeBit(false)
                        w.writeBits(v + 180, 9)
                    }
                }
            }

            val ruleSound = if (includeSounds) rule.sound else null
            val rulePlayback = if (includeSounds) rule.playbackDuration else null
            val clampedSnooze = rule.snoozeMinutes.coerceIn(1, 60)
            val clampedRepeat = rule.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES)
            val isSimple = rule.weekdayMask == alarmDefaults.weekdayMask &&
                clampedRepeat == alarmDefaults.repeatMinutes &&
                rule.vibrate &&
                rule.crescendo &&
                clampedSnooze == 5 &&
                rule.label.isEmpty() &&
                ruleSound == null &&
                rulePlayback == null
            w.writeBit(isSimple)
            if (!isSimple) {
                val customDays = rule.weekdayMask != alarmDefaults.weekdayMask
                w.writeBit(customDays)
                if (customDays) w.writeBits(rule.weekdayMask and 0x7F, 7)
                w.writeBit(rule.vibrate)
                w.writeBit(rule.crescendo)
                val customSnooze = clampedSnooze != 5
                w.writeBit(customSnooze)
                if (customSnooze) w.writeBits(clampedSnooze, 6)
                val customRepeat = clampedRepeat != alarmDefaults.repeatMinutes
                w.writeBit(customRepeat)
                if (customRepeat) w.writeBits(clampedRepeat, 11)
                w.writeBit(ruleSound != null)
                if (ruleSound != null) w.writeBits(soundId(ruleSound), 4)
                w.writeBit(rulePlayback != null)
                if (rulePlayback != null) encodeAlarmPlayback(rulePlayback, w)
                w.writeBit(rule.label.isNotEmpty())
                if (rule.label.isNotEmpty()) w.writeString(rule.label, MAX_STRING_BYTES)
            }
        }
    }

    private fun decodeAlarms(r: BitReader): AlarmsSharePayload {
        val master = r.readBit()
        val ishaEnd = canonicalIshaEnd[r.readBits(1)]

        val alarmDefaults = if (r.readBit()) {
            val days = r.readBits(7)
            val rep = if (r.readBit()) r.readBits(11) else 0
            if (days < 1 || rep > MAX_REPEAT_MINUTES) throw ShareCodeException.Corrupted
            AlarmDefaults(weekdayMask = days, repeatMinutes = rep)
        } else {
            AlarmDefaults()
        }

        val superSnooze = r.readBit()
        val finalSnooze = r.readBit()
        val finalMins = if (finalSnooze) {
            r.readBits(6).also { if (it !in 1..60) throw ShareCodeException.Corrupted }
        } else {
            15
        }
        val snoozeOptions = SnoozeOptions(
            superEnabled = superSnooze,
            finalEnabled = finalSnooze,
            minutesBeforeEnd = finalMins,
        )

        val bg = canonicalAlarmBg[r.readBits(2)]
        var alarmSky: NightSky? = null
        if (bg == AlarmBackground.SKY && r.readBit()) {
            val skyIdx = r.readBits(6)
            if (skyIdx < allSkies.size) alarmSky = allSkies[skyIdx]
        }

        val count = r.readVarUint()
        if (count > MAX_ALARM_RULES) throw ShareCodeException.Corrupted

        val rules = ArrayList<PrayerAlarmRule>(count)
        for (i in 0 until count) {
            val prayerIdx = r.readBits(3)
            if (prayerIdx >= canonicalPrayers.size) throw ShareCodeException.Corrupted
            val prayer = canonicalPrayers[prayerIdx]
            val enabled = r.readBit()
            val modeIdx = r.readBits(2)
            if (modeIdx >= canonicalTimingModes.size) throw ShareCodeException.Corrupted
            val mode = canonicalTimingModes[modeIdx]

            val value = when (mode) {
                AlarmTimingMode.MINUTES_BEFORE_END -> {
                    val raw = if (r.readBit()) r.readBits(6) else r.readBits(9)
                    if (raw !in 1..360) throw ShareCodeException.Corrupted
                    raw
                }
                AlarmTimingMode.PERCENT_ELAPSED -> {
                    val raw = r.readBits(7)
                    if (raw !in 1..99) throw ShareCodeException.Corrupted
                    raw
                }
                AlarmTimingMode.OFFSET_FROM_START -> {
                    if (r.readBit()) {
                        r.readBits(6)
                    } else {
                        val raw = r.readBits(9)
                        if (raw > 360) throw ShareCodeException.Corrupted
                        raw - 180
                    }
                }
            }

            val isSimple = r.readBit()
            if (isSimple) {
                rules.add(
                    PrayerAlarmRule(
                        id = (i + 1).toLong(),
                        prayer = prayer,
                        enabled = enabled,
                        timingMode = mode,
                        value = value,
                        weekdayMask = alarmDefaults.weekdayMask,
                        sound = null,
                        playbackDuration = null,
                        vibrate = true,
                        crescendo = true,
                        snoozeMinutes = 5,
                        label = "",
                        repeatMinutes = alarmDefaults.repeatMinutes,
                    ),
                )
            } else {
                val days = if (r.readBit()) r.readBits(7) else alarmDefaults.weekdayMask
                val vibrate = r.readBit()
                val crescendo = r.readBit()
                val snoozeMins = if (r.readBit()) {
                    r.readBits(6).also { if (it !in 1..60) throw ShareCodeException.Corrupted }
                } else {
                    5
                }
                val repMins = if (r.readBit()) {
                    r.readBits(11).also { if (it > MAX_REPEAT_MINUTES) throw ShareCodeException.Corrupted }
                } else {
                    alarmDefaults.repeatMinutes
                }
                val sound = if (r.readBit()) readSound(r) else null
                val playback = if (r.readBit()) decodeAlarmPlayback(r) else null
                val label = if (r.readBit()) r.readString(MAX_STRING_BYTES) else ""

                rules.add(
                    PrayerAlarmRule(
                        id = (i + 1).toLong(),
                        prayer = prayer,
                        enabled = enabled,
                        timingMode = mode,
                        value = value,
                        weekdayMask = days,
                        sound = sound,
                        playbackDuration = playback,
                        vibrate = vibrate,
                        crescendo = crescendo,
                        snoozeMinutes = snoozeMins,
                        label = label,
                        repeatMinutes = repMins,
                    ),
                )
            }
        }

        return AlarmsSharePayload(
            alarmsMasterEnabled = master,
            ishaWindowEndMode = ishaEnd,
            alarmDefaults = alarmDefaults,
            snoozeOptions = snoozeOptions,
            alarmBackground = bg,
            alarmSky = alarmSky,
            rules = rules,
        )
    }

    private fun encodeThemes(settings: AppSettings, w: BitWriter) {
        w.writeBits(canonicalThemes.indexOf(settings.todayTheme).takeIf { it >= 0 } ?: 0, 1)
        w.writeBit(settings.showSevenTimes)
        w.writeBit(settings.dynamicSkyTheme)
    }

    private fun decodeThemes(r: BitReader): ThemesSharePayload {
        val theme = canonicalThemes[r.readBits(1)]
        val showSeven = r.readBit()
        val dynamicSky = r.readBit()
        return ThemesSharePayload(theme, showSeven, dynamicSky)
    }

    private fun encodeWallpaper(style: WallpaperStyle, w: BitWriter) {
        w.writeBits(canonicalWallBg.indexOf(style.background).takeIf { it >= 0 } ?: 0, 3)
        val xQ = floor(style.x.coerceIn(0f, 1f).toDouble() * 1000.0 + 0.5).toInt()
        val yQ = floor(style.y.coerceIn(0f, 1f).toDouble() * 1000.0 + 0.5).toInt()
        val insetQ = floor(style.inset.coerceIn(0f, 1f).toDouble() * 255.0 + 0.5).toInt()
        val sizeClamped = style.size.coerceIn(14, 30)

        val isDefaultLayout = xQ == 30 && yQ == 340 && insetQ == 13 &&
            sizeClamped == 19 && !style.serif && !style.gold
        w.writeBit(isDefaultLayout)
        if (!isDefaultLayout) {
            w.writeBits(xQ, 10)
            w.writeBits(yQ, 10)
            val isDefaultInset = insetQ == 13
            w.writeBit(isDefaultInset)
            if (!isDefaultInset) w.writeBits(insetQ, 8)
            w.writeBits(sizeClamped - 14, 5)
            w.writeBit(style.serif)
            w.writeBit(style.gold)
        }
        if (style.background == Background.PHOTO) {
            w.writeBit(style.fitPhoto)
            w.writeBits(style.crop.coerceIn(0, 100), 7)
        } else if (style.background == Background.SKIES) {
            val bounded = style.skies.mapNotNull { sky -> allSkies.indexOf(sky).takeIf { it >= 0 } }.take(60)
            w.writeBits(bounded.size, 6)
            for (idx in bounded) w.writeBits(idx, 6)
        }
    }

    private fun decodeWallpaper(r: BitReader): WallpaperSharePayload {
        val bgIdx = r.readBits(3)
        if (bgIdx >= canonicalWallBg.size) throw ShareCodeException.Corrupted
        val bg = canonicalWallBg[bgIdx]

        val defaults = WallpaperStyle()
        val x: Float
        val y: Float
        val inset: Float
        val size: Int
        val serif: Boolean
        val gold: Boolean
        if (r.readBit()) {
            x = defaults.x
            y = defaults.y
            inset = defaults.inset
            size = defaults.size
            serif = defaults.serif
            gold = defaults.gold
        } else {
            val xQ = r.readBits(10)
            val yQ = r.readBits(10)
            if (xQ > 1000 || yQ > 1000) throw ShareCodeException.Corrupted
            x = xQ / 1000f
            y = yQ / 1000f
            inset = if (r.readBit()) defaults.inset else r.readBits(8) / 255f
            val sizeOff = r.readBits(5)
            if (sizeOff > 16) throw ShareCodeException.Corrupted
            size = 14 + sizeOff
            serif = r.readBit()
            gold = r.readBit()
        }

        var fitPhoto = defaults.fitPhoto
        var crop = defaults.crop
        val skies = mutableListOf<NightSky>()
        if (bg == Background.PHOTO) {
            fitPhoto = r.readBit()
            crop = r.readBits(7).also { if (it > 100) throw ShareCodeException.Corrupted }
        } else if (bg == Background.SKIES) {
            val count = r.readBits(6)
            if (count > 60) throw ShareCodeException.Corrupted
            val seen = HashSet<NightSky>()
            repeat(count) {
                val skyIdx = r.readBits(6)
                if (skyIdx < allSkies.size) {
                    val sky = allSkies[skyIdx]
                    if (seen.add(sky)) skies.add(sky)
                }
            }
        }

        return WallpaperSharePayload(
            WallpaperStyle(
                background = bg,
                x = x,
                y = y,
                crop = crop,
                size = size,
                serif = serif,
                gold = gold,
                photoRevision = 0,
                inset = inset,
                fitPhoto = fitPhoto,
                skies = skies,
                firstSlot = 0L,
            ),
        )
    }

    private fun encodePersonalization(settings: AppSettings, appLanguageCode: String?, w: BitWriter) {
        val langIdx = canonicalLanguages.indexOf(appLanguageCode).takeIf { it >= 0 } ?: 0
        w.writeBits(langIdx, 4)

        var nameMask = 0
        for (i in dailyPrayers.indices) {
            if (settings.customNameOrNull(dailyPrayers[i]) != null) nameMask = nameMask or (1 shl i)
        }
        w.writeBit(nameMask != 0)
        if (nameMask != 0) {
            w.writeBits(nameMask, 6)
            for (i in dailyPrayers.indices) {
                if ((nameMask and (1 shl i)) != 0) {
                    w.writeString(settings.customNameOrNull(dailyPrayers[i]).orEmpty(), MAX_STRING_BYTES)
                }
            }
        }
    }

    private fun decodePersonalization(r: BitReader): PersonalizationSharePayload {
        val langIdx = r.readBits(4)
        val lang = if (langIdx < canonicalLanguages.size) canonicalLanguages[langIdx] else null
        val names = mutableMapOf<PrayerType, String>()
        if (r.readBit()) {
            val mask = r.readBits(6)
            for (i in dailyPrayers.indices) {
                if ((mask and (1 shl i)) != 0) {
                    val text = r.readString(MAX_STRING_BYTES).trim()
                    if (text.isNotEmpty()) names[dailyPrayers[i]] = text
                }
            }
        }
        return PersonalizationSharePayload(lang, names)
    }

    private fun encodeAppPreferences(settings: AppSettings, w: BitWriter) {
        w.writeBits(canonicalUpdateIntervals.indexOf(settings.updateCheckInterval).takeIf { it >= 0 } ?: 2, 2)
        w.writeBit(settings.updateWifiOnly)
    }

    private fun decodeAppPreferences(r: BitReader): AppPreferencesSharePayload {
        val idx = r.readBits(2)
        if (idx >= canonicalUpdateIntervals.size) throw ShareCodeException.Corrupted
        val wifiOnly = r.readBit()
        return AppPreferencesSharePayload(canonicalUpdateIntervals[idx], wifiOnly)
    }

    // MARK: - Audio & Clip Helpers

    private fun normalizeLanguageCode(raw: String?): String? {
        val clean = raw?.trim()?.lowercase()?.substringBefore('-')?.ifBlank { null } ?: return null
        return if (clean == "in") "id" else clean
    }

    private fun soundId(sound: MeeqatSound): Int =
        canonicalSounds.indexOf(sound).takeIf { it >= 0 } ?: 0

    private fun readSound(r: BitReader): MeeqatSound {
        val idx = r.readBits(4)
        if (idx >= canonicalSounds.size) throw ShareCodeException.Corrupted
        return canonicalSounds[idx]
    }

    private fun encodeClipRange(range: ClipRange, w: BitWriter) {
        val length = range.lengthMs
        val isDecisec = (range.startMs % 100L == 0L) && (length % 100L == 0L)
        w.writeBit(isDecisec)
        if (isDecisec) {
            w.writeVarUint((range.startMs / 100L).toInt())
            w.writeVarUint((length / 100L).toInt())
        } else {
            w.writeVarUint(range.startMs.toInt())
            w.writeVarUint(length.toInt())
        }
    }

    private fun decodeClipRange(r: BitReader): ClipRange {
        val isDecisec = r.readBit()
        val rawStart = r.readVarUint().toLong()
        val rawLen = r.readVarUint().toLong()
        val startMs = if (isDecisec) rawStart * 100L else rawStart
        val lenMs = if (isDecisec) rawLen * 100L else rawLen
        val endMs = startMs + lenMs
        if (startMs < 0L || lenMs <= 0L || endMs > Int.MAX_VALUE.toLong()) {
            throw ShareCodeException.Corrupted
        }
        return ClipRange(startMs, endMs)
    }

    private fun encodeAudioPlayback(dur: AudioPlaybackDuration, w: BitWriter) {
        when (dur) {
            AudioPlaybackDuration.FULL -> w.writeBits(0, 2)
            AudioPlaybackDuration.THIRTY_SECONDS -> w.writeBits(1, 2)
            AudioPlaybackDuration.SHORT_10S -> w.writeBits(2, 2)
            is AudioPlaybackDuration.Custom -> {
                w.writeBits(3, 2)
                w.writeBits(soundId(dur.sound), 4)
                encodeClipRange(dur.range, w)
            }
        }
    }

    private fun decodeAudioPlayback(r: BitReader): AudioPlaybackDuration = when (r.readBits(2)) {
        0 -> AudioPlaybackDuration.FULL
        1 -> AudioPlaybackDuration.THIRTY_SECONDS
        2 -> AudioPlaybackDuration.SHORT_10S
        3 -> {
            val sound = readSound(r)
            val range = decodeClipRange(r)
            if (sound == MeeqatSound.SYSTEM_DEFAULT) AudioPlaybackDuration.FULL
            else AudioPlaybackDuration.Custom(sound, range)
        }
        else -> throw ShareCodeException.Corrupted
    }

    private fun encodeAlarmSeconds(seconds: Int, w: BitWriter) {
        val clamped = seconds.coerceIn(AlarmPlaybackDuration.SECONDS_RANGE)
        if (clamped % 15 == 0) {
            w.writeBit(true)
            w.writeBits(clamped / 15, 6)
        } else {
            w.writeBit(false)
            w.writeBits(clamped, 10)
        }
    }

    private fun decodeAlarmSeconds(r: BitReader): Int {
        val seconds = if (r.readBit()) r.readBits(6) * 15 else r.readBits(10)
        if (seconds !in AlarmPlaybackDuration.SECONDS_RANGE) throw ShareCodeException.Corrupted
        return seconds
    }

    private fun encodeAlarmPlayback(dur: AlarmPlaybackDuration, w: BitWriter) {
        when (dur) {
            is AlarmPlaybackDuration.Timed -> {
                w.writeBits(0, 2)
                encodeAlarmSeconds(dur.seconds, w)
            }
            AlarmPlaybackDuration.Full -> w.writeBits(1, 2)
            is AlarmPlaybackDuration.Custom -> {
                w.writeBits(2, 2)
                w.writeBits(soundId(dur.sound), 4)
                encodeClipRange(dur.range, w)
                w.writeBit(dur.loopToSeconds != null)
                if (dur.loopToSeconds != null) encodeAlarmSeconds(dur.loopToSeconds, w)
            }
        }
    }

    private fun decodeAlarmPlayback(r: BitReader): AlarmPlaybackDuration = when (r.readBits(2)) {
        0 -> AlarmPlaybackDuration.Timed(decodeAlarmSeconds(r))
        1 -> AlarmPlaybackDuration.Full
        2 -> {
            val sound = readSound(r)
            val range = decodeClipRange(r)
            val loopSec = if (r.readBit()) decodeAlarmSeconds(r) else null
            if (sound == MeeqatSound.SYSTEM_DEFAULT) AlarmPlaybackDuration.DEFAULT
            else AlarmPlaybackDuration.Custom(sound, range, loopSec)
        }
        else -> throw ShareCodeException.Corrupted
    }

    // MARK: - Raw RFC 1951 DEFLATE, CRC-16, Base64URL, VarUint

    private fun rawDeflateCompress(input: ByteArray): ByteArray? {
        if (input.isEmpty()) return null
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            deflater.end()
        }
    }

    private fun rawDeflateDecompress(input: ByteArray): ByteArray? {
        if (input.isEmpty()) return null
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            var total = 0
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
                total += n
                if (total > MAX_DECOMPRESSED_BYTES) return null
                out.write(buf, 0, n)
            }
            if (!inflater.finished()) return null
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    internal fun crc16CCITT(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): Int {
        var crc = 0xFFFF
        for (i in offset until (offset + length)) {
            crc = crc xor ((bytes[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x1021) and 0xFFFF
                else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    private fun base64UrlDecode(string: String): ByteArray? {
        for (ch in string) {
            val ok = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '-' || ch == '_' || ch == '='
            if (!ok) return null
        }
        if (string.length % 4 == 1) return null
        return runCatching { Base64.getUrlDecoder().decode(string) }.getOrNull()
    }

    private fun writeVarUintByte(value: Int, out: ByteArrayOutputStream) {
        var v = value.coerceAtLeast(0)
        do {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            out.write(b)
        } while (v != 0)
    }

    private fun readVarUint(bytes: ByteArray, offset: IntArray): Int {
        var result = 0
        var shift = 0
        repeat(5) {
            if (offset[0] >= bytes.size) throw ShareCodeException.Corrupted
            val b = bytes[offset[0]++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw ShareCodeException.Corrupted
    }
}

private class BitWriter {
    private val out = ByteArrayOutputStream()
    private var currentByte = 0
    private var bitCount = 0

    fun writeBit(value: Boolean) {
        currentByte = (currentByte shl 1) or (if (value) 1 else 0)
        bitCount++
        if (bitCount == 8) {
            out.write(currentByte)
            currentByte = 0
            bitCount = 0
        }
    }

    fun writeBits(value: Int, count: Int) {
        for (i in count - 1 downTo 0) {
            writeBit(((value ushr i) and 1) != 0)
        }
    }

    fun writeVarUint(value: Int) {
        var v = value.coerceAtLeast(0)
        do {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            writeBits(b, 8)
        } while (v != 0)
    }

    fun writeString(text: String, maxBytes: Int) {
        var utf8 = text.toByteArray(StandardCharsets.UTF_8)
        if (utf8.size > maxBytes) {
            val sb = StringBuilder()
            var count = 0
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val chLen = Character.charCount(cp)
                val byteLen = String(Character.toChars(cp)).toByteArray(StandardCharsets.UTF_8).size
                if (count + byteLen > maxBytes) break
                sb.appendCodePoint(cp)
                count += byteLen
                i += chLen
            }
            utf8 = sb.toString().toByteArray(StandardCharsets.UTF_8)
        }
        writeVarUint(utf8.size)
        for (b in utf8) writeBits(b.toInt() and 0xFF, 8)
    }

    fun finishBytes(): ByteArray {
        if (bitCount > 0) {
            out.write(currentByte shl (8 - bitCount))
            currentByte = 0
            bitCount = 0
        }
        return out.toByteArray()
    }
}

private class BitReader(private val bytes: ByteArray) {
    private var bitPos = 0

    val byteOffset: Int get() = bitPos / 8

    fun readBit(): Boolean {
        val byteIdx = bitPos / 8
        if (byteIdx >= bytes.size) throw ShareCodeException.Corrupted
        val bitInByte = 7 - (bitPos % 8)
        bitPos++
        return ((bytes[byteIdx].toInt() ushr bitInByte) and 1) != 0
    }

    fun readBits(count: Int): Int {
        var value = 0
        repeat(count) {
            value = (value shl 1) or (if (readBit()) 1 else 0)
        }
        return value
    }

    fun readVarUint(): Int {
        var result = 0
        var shift = 0
        repeat(5) {
            val b = readBits(8)
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw ShareCodeException.Corrupted
    }

    fun readString(maxBytes: Int): String {
        val len = readVarUint()
        if (len < 0 || len > maxBytes) throw ShareCodeException.Corrupted
        val buf = ByteArray(len)
        for (i in 0 until len) buf[i] = readBits(8).toByte()
        return String(buf, StandardCharsets.UTF_8)
    }

    fun alignToByte() {
        val rem = bitPos % 8
        if (rem != 0) bitPos += (8 - rem)
    }
}
