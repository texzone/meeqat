package com.meeqat.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.domain.alarm.BeforePrayerEndsConfig
import com.meeqat.app.domain.alarm.BeforePrayerEndsTarget
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.MethodUpdateBanner
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.domain.model.awayFromHome
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.meeqatDataStore: DataStore<Preferences> by preferencesDataStore(name = "meeqat_settings")

class SettingsRepository internal constructor(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.meeqatDataStore)

    private object Keys {
        val LOC_NAME = stringPreferencesKey("loc_name")
        val LOC_LAT = doublePreferencesKey("loc_lat")
        val LOC_LON = doublePreferencesKey("loc_lon")
        val LOC_TZ = stringPreferencesKey("loc_tz")
        val LOC_GPS = booleanPreferencesKey("loc_gps")
        val LOC_COUNTRY = stringPreferencesKey("loc_country")

        val CALC_METHOD = stringPreferencesKey("calc_method")
        val MADHAB = stringPreferencesKey("madhab")
        val HIGH_LAT = stringPreferencesKey("high_lat")

        val ALARM_SOUND = stringPreferencesKey("alarm_sound")
        val SOUND = stringPreferencesKey("selected_sound")
        val CUSTOM_AUDIO_NAME = stringPreferencesKey("custom_audio_name")
        val CUSTOM_AUDIO_PATH = stringPreferencesKey("custom_audio_path")
        val PLAYBACK_DURATION = stringPreferencesKey("playback_duration")
        val ALARM_PLAYBACK_DURATION = stringPreferencesKey("alarm_playback_duration")
        val HIGH_REL_ATHAN = booleanPreferencesKey("high_rel_athan")

        val DYNAMIC_SKY = booleanPreferencesKey("dynamic_sky")
        val TODAY_THEME = stringPreferencesKey("today_theme")
        val SHOW_SEVEN = booleanPreferencesKey("show_seven_times")
        val HIJRI_MODE = stringPreferencesKey("hijri_mode")
        val HIJRI_OFFSET = intPreferencesKey("hijri_offset")

        val TRAVELER = booleanPreferencesKey("traveler_mode")
        val TRAVEL_SEEN = booleanPreferencesKey("travel_prompt_seen")
        val HOME_NAME = stringPreferencesKey("home_name")
        val HOME_LAT = doublePreferencesKey("home_lat")
        val HOME_LON = doublePreferencesKey("home_lon")
        val HOME_TZ = stringPreferencesKey("home_tz")
        val HOME_COUNTRY = stringPreferencesKey("home_country")
        val ALARM_BACKGROUND = stringPreferencesKey("alarm_background")
        val ALARM_SKY = stringPreferencesKey("alarm_sky")
        val SUPER_SNOOZE = booleanPreferencesKey("super_snooze")
        val FINAL_SNOOZE = booleanPreferencesKey("final_snooze")
        val FINAL_MINUTES = intPreferencesKey("final_minutes")
        val SKIPPED_ALARMS = stringSetPreferencesKey("skipped_alarm_dates")
        val ALARMS_MASTER = booleanPreferencesKey("alarms_master")
        val ALARM_DELIVERY_MODE = stringPreferencesKey("alarm_delivery_mode")
        val BPE_ENABLED = booleanPreferencesKey("bpe_enabled")
        val BPE_LEAD_MIN = intPreferencesKey("bpe_lead_min")
        val BPE_REPEAT_ENABLED = booleanPreferencesKey("bpe_repeat_enabled")
        val BPE_REPEAT_INTERVAL = intPreferencesKey("bpe_repeat_interval")
        val BPE_TARGETS_MASK = intPreferencesKey("bpe_targets_mask")
        val BPE_PLAY_SOUND = booleanPreferencesKey("bpe_play_sound")
        val ISHA_END_MODE = stringPreferencesKey("isha_end_mode")

        val HANDLED_COUNTRY = stringPreferencesKey("handled_auto_country")
        val BANNER_OLD = stringPreferencesKey("banner_old_method")
        val BANNER_NEW = stringPreferencesKey("banner_new_method")
        val BANNER_CC = stringPreferencesKey("banner_cc")

        val NEEDS_LOCATION_SETUP = booleanPreferencesKey("needs_location_setup")
        val UPDATE_INTERVAL = stringPreferencesKey("update_interval")
        val UPDATE_WIFI_ONLY = booleanPreferencesKey("update_wifi_only")
        val AVAILABLE_UPDATE_TAG = stringPreferencesKey("available_update_tag")

        fun customName(p: PrayerType) = stringPreferencesKey("custom_name_${p.storageKey}")
        fun alertEnabled(p: PrayerType) = booleanPreferencesKey("alert_${p.storageKey}")
        fun notificationOverride(p: PrayerType) = stringPreferencesKey("notification_override_${p.storageKey}")
        fun playbackOverride(p: PrayerType) = stringPreferencesKey("playback_override_${p.storageKey}")
        fun systemSound(p: PrayerType) = booleanPreferencesKey("system_sound_${p.storageKey}")
        fun soundEnabled(p: PrayerType) = booleanPreferencesKey("sound_${p.storageKey}")
        fun reminderEnabled(p: PrayerType) = booleanPreferencesKey("rem_${p.storageKey}")
        fun repeatMin(p: PrayerType) = intPreferencesKey("repeat_min_${p.storageKey}")
        fun reminderMin(p: PrayerType) = intPreferencesKey("rem_min_${p.storageKey}")
        fun adjMin(p: PrayerType) = intPreferencesKey("adj_min_${p.storageKey}")
    }

    val settingsFlow: Flow<AppSettings> = store.data.map(::readSettings)

    private fun readSettings(prefs: Preferences): AppSettings {
        val storedLocName = prefs[Keys.LOC_NAME]?.trim().orEmpty()
        val isFreshInstall = storedLocName.isEmpty()
        val loc = if (isFreshInstall) {
            LocationConfig()
        } else {
            LocationConfig(
                name = storedLocName,
                latitude = prefs[Keys.LOC_LAT] ?: 21.4225,
                longitude = prefs[Keys.LOC_LON] ?: 39.8262,
                timeZoneId = prefs[Keys.LOC_TZ] ?: "Asia/Riyadh",
                useCurrentLocation = prefs[Keys.LOC_GPS] ?: false,
                countryCode = prefs[Keys.LOC_COUNTRY]?.ifBlank { null },
            )
        }

        val needsSetup = prefs[Keys.NEEDS_LOCATION_SETUP] ?: isFreshInstall
        val homeName = prefs[Keys.HOME_NAME]
        val home = when {
            // Old versions kept only the latest location. Never promote the setup fallback.
            homeName == null && !needsSetup && loc != LocationConfig() -> loc.copy(useCurrentLocation = false)
            homeName.isNullOrBlank() -> null
            else -> LocationConfig(
                name = homeName,
                latitude = prefs[Keys.HOME_LAT] ?: loc.latitude,
                longitude = prefs[Keys.HOME_LON] ?: loc.longitude,
                timeZoneId = prefs[Keys.HOME_TZ] ?: loc.timeZoneId,
                countryCode = prefs[Keys.HOME_COUNTRY]?.ifBlank { null },
            )
        }

        val customNames = buildMap {
            PrayerType.entries.forEach { p ->
                val v = prefs[Keys.customName(p)]
                if (!v.isNullOrBlank()) put(p, v)
            }
        }

        val prayerNotifs = PrayerType.entries.associateWith { p ->
            val def = PerPrayerNotificationConfig.defaultFor(p)
            PerPrayerNotificationConfig(
                athanAlertEnabled = prefs[Keys.alertEnabled(p)] ?: def.athanAlertEnabled,
                soundOverride = MeeqatSound.overrideFromKey(prefs[Keys.notificationOverride(p)])
                    ?: MeeqatSound.SYSTEM_DEFAULT.takeIf { prefs[Keys.systemSound(p)] == true },
                playbackOverride = prefs[Keys.playbackOverride(p)]?.let { AudioPlaybackDuration.fromStorageKey(it) },
                athanSoundEnabled = prefs[Keys.soundEnabled(p)] ?: def.athanSoundEnabled,
                reminderEnabled = prefs[Keys.reminderEnabled(p)] ?: def.reminderEnabled,
                repeatMinutes = (prefs[Keys.repeatMin(p)] ?: 0).coerceIn(0, MAX_REPEAT_MINUTES),
                reminderMinutesBefore = (prefs[Keys.reminderMin(p)] ?: def.reminderMinutesBefore).coerceIn(1, 120),
                timeAdjustmentMinutes = (prefs[Keys.adjMin(p)] ?: def.timeAdjustmentMinutes).coerceIn(-190, 190),
            )
        }

        val bannerOld = prefs[Keys.BANNER_OLD]
        val bannerNew = prefs[Keys.BANNER_NEW]
        val bannerCc = prefs[Keys.BANNER_CC]
        val banner = if (!bannerOld.isNullOrBlank() && !bannerNew.isNullOrBlank() && !bannerCc.isNullOrBlank()) {
            MethodUpdateBanner(
                oldMethod = CalculationMethodOption.fromStorageKey(bannerOld),
                newMethod = CalculationMethodOption.fromStorageKey(bannerNew),
                countryCode = bannerCc,
            )
        } else {
            null
        }

        val storedMethod = prefs[Keys.CALC_METHOD]
        val resolvedMethod = if (isFreshInstall && storedMethod.isNullOrBlank()) {
            CalculationMethodOption.UMM_AL_QURA
        } else {
            CalculationMethodOption.fromStorageKey(storedMethod)
        }
        val resolvedHandledCountry = if (isFreshInstall && prefs[Keys.HANDLED_COUNTRY].isNullOrBlank()) {
            "SA"
        } else {
            prefs[Keys.HANDLED_COUNTRY]?.ifBlank { null }
        }

        val theme = TodayTheme.fromStorageKey(prefs[Keys.TODAY_THEME])
        return AppSettings(
            location = loc,
            calculationMethod = resolvedMethod,
            madhab = MadhabOption.fromStorageKey(prefs[Keys.MADHAB]),
            highLatitudeRule = HighLatitudeOption.fromStorageKey(prefs[Keys.HIGH_LAT]),
            customNames = customNames,
            notificationSound = MeeqatSound.fromStorageKey(prefs[Keys.SOUND]),
            alarmSound = MeeqatSound.overrideFromKey(prefs[Keys.ALARM_SOUND]) ?: MeeqatSound.FAJR_HORIZON,
            customAudioDisplayName = prefs[Keys.CUSTOM_AUDIO_NAME]?.ifBlank { null },
            customAudioFilePath = prefs[Keys.CUSTOM_AUDIO_PATH]?.ifBlank { null },
            playbackDuration = AudioPlaybackDuration.fromStorageKey(prefs[Keys.PLAYBACK_DURATION]),
            alarmPlaybackDuration = AlarmPlaybackDuration.fromStorageKey(prefs[Keys.ALARM_PLAYBACK_DURATION]),
            highReliabilityAthan = prefs[Keys.HIGH_REL_ATHAN] ?: false,
            prayerNotifications = prayerNotifs,
            dynamicSkyTheme = prefs[Keys.DYNAMIC_SKY] ?: true,
            todayTheme = theme,
            // Keep the layout used by installations that predate independent layout selection.
            showSevenTimes = prefs[Keys.SHOW_SEVEN] ?: (theme == TodayTheme.LAKESIDE),
            hijri = HijriConfig(
                mode = HijriCalendarMode.fromStorageKey(prefs[Keys.HIJRI_MODE]),
                dayOffset = (prefs[Keys.HIJRI_OFFSET] ?: 0).coerceIn(-2, 2),
            ),
            alarmBackground = AlarmBackground.fromKey(prefs[Keys.ALARM_BACKGROUND]),
            alarmSky = prefs[Keys.ALARM_SKY],
            snoozeOptions = SnoozeOptions(
                superEnabled = prefs[Keys.SUPER_SNOOZE] ?: false,
                finalEnabled = prefs[Keys.FINAL_SNOOZE] ?: false,
                minutesBeforeEnd = (prefs[Keys.FINAL_MINUTES] ?: 15).coerceIn(SnoozeOptions.MINUTES_RANGE),
            ),
            skippedAlarmDates = prefs[Keys.SKIPPED_ALARMS].orEmpty().mapNotNull { entry ->
                runCatching { entry.substringBefore(':').toLong() to LocalDate.parse(entry.substringAfter(':')) }.getOrNull()
            }.toMap(),
            alarmsMasterEnabled = prefs[Keys.ALARMS_MASTER] ?: true,
            alarmDeliveryMode = AlarmDeliveryMode.fromStorageKey(prefs[Keys.ALARM_DELIVERY_MODE]),
            beforePrayerEnds = BeforePrayerEndsConfig(
                enabled = prefs[Keys.BPE_ENABLED] ?: false,
                leadMinutes = (prefs[Keys.BPE_LEAD_MIN] ?: 15).coerceIn(BeforePrayerEndsConfig.LEAD_RANGE),
                repeatEnabled = prefs[Keys.BPE_REPEAT_ENABLED] ?: false,
                repeatIntervalMinutes = (prefs[Keys.BPE_REPEAT_INTERVAL] ?: 5).coerceIn(BeforePrayerEndsConfig.REPEAT_RANGE),
                enabledTargetsMask = (prefs[Keys.BPE_TARGETS_MASK] ?: BeforePrayerEndsTarget.ALL_MASK) and BeforePrayerEndsTarget.ALL_MASK,
                playSound = prefs[Keys.BPE_PLAY_SOUND] ?: true,
            ),
            ishaWindowEndMode = IshaWindowEndMode.fromStorageKey(prefs[Keys.ISHA_END_MODE]),
            handledAutoMethodCountry = resolvedHandledCountry,
            pendingMethodBanner = banner,
            needsLocationSetup = needsSetup,
            homeBase = home,
            travelerMode = prefs[Keys.TRAVELER] ?: false,
            travelPromptSeen = prefs[Keys.TRAVEL_SEEN] ?: false,
            updateCheckInterval = UpdateCheckInterval.fromStorageKey(prefs[Keys.UPDATE_INTERVAL]),
            updateWifiOnly = prefs[Keys.UPDATE_WIFI_ONLY] ?: true,
            availableUpdateTag = prefs[Keys.AVAILABLE_UPDATE_TAG]?.ifBlank { null },
        )
    }

    suspend fun getCurrent(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val updated = store.edit { prefs ->
            val previous = readSettings(prefs)
            val changed = transform(previous)
            val settings = if (changed.homeBase == null && changed.location != previous.location) {
                changed.copy(homeBase = changed.location.copy(useCurrentLocation = false))
            } else changed
            prefs[Keys.TRAVELER] = settings.travelerMode
            prefs[Keys.TRAVEL_SEEN] = settings.awayFromHome && settings.travelPromptSeen
            val home = settings.homeBase
            prefs[Keys.HOME_NAME] = home?.name.orEmpty()
            if (home != null) {
                prefs[Keys.HOME_LAT] = home.latitude
                prefs[Keys.HOME_LON] = home.longitude
                prefs[Keys.HOME_TZ] = home.timeZoneId
                prefs[Keys.HOME_COUNTRY] = home.countryCode.orEmpty()
            } else {
                prefs.remove(Keys.HOME_LAT)
                prefs.remove(Keys.HOME_LON)
                prefs.remove(Keys.HOME_TZ)
                prefs.remove(Keys.HOME_COUNTRY)
            }
            prefs[Keys.LOC_NAME] = settings.location.name
            prefs[Keys.LOC_LAT] = settings.location.latitude
            prefs[Keys.LOC_LON] = settings.location.longitude
            prefs[Keys.LOC_TZ] = settings.location.timeZoneId
            prefs[Keys.LOC_GPS] = settings.location.useCurrentLocation
            prefs[Keys.LOC_COUNTRY] = settings.location.countryCode.orEmpty()

            prefs[Keys.CALC_METHOD] = settings.calculationMethod.storageKey
            prefs[Keys.MADHAB] = settings.madhab.storageKey
            prefs[Keys.HIGH_LAT] = settings.highLatitudeRule.storageKey

            prefs[Keys.SOUND] = settings.notificationSound.storageKey
            prefs[Keys.ALARM_SOUND] = settings.alarmSound.storageKey
            if (settings.customAudioDisplayName != null) {
                prefs[Keys.CUSTOM_AUDIO_NAME] = settings.customAudioDisplayName
            } else {
                prefs.remove(Keys.CUSTOM_AUDIO_NAME)
            }
            if (settings.customAudioFilePath != null) {
                prefs[Keys.CUSTOM_AUDIO_PATH] = settings.customAudioFilePath
            } else {
                prefs.remove(Keys.CUSTOM_AUDIO_PATH)
            }
            prefs[Keys.PLAYBACK_DURATION] = settings.playbackDuration.storageKey
            prefs[Keys.ALARM_PLAYBACK_DURATION] = settings.alarmPlaybackDuration.storageKey
            prefs[Keys.HIGH_REL_ATHAN] = settings.highReliabilityAthan

            prefs[Keys.DYNAMIC_SKY] = settings.dynamicSkyTheme
            prefs[Keys.TODAY_THEME] = settings.todayTheme.storageKey
            prefs[Keys.SHOW_SEVEN] = settings.showSevenTimes
            prefs[Keys.HIJRI_MODE] = settings.hijri.mode.storageKey
            prefs[Keys.HIJRI_OFFSET] = settings.hijri.clampedOffset

            prefs[Keys.ALARM_BACKGROUND] = settings.alarmBackground.name
            if (settings.alarmSky == null) prefs.remove(Keys.ALARM_SKY) else prefs[Keys.ALARM_SKY] = settings.alarmSky
            prefs[Keys.SUPER_SNOOZE] = settings.snoozeOptions.superEnabled
            prefs[Keys.FINAL_SNOOZE] = settings.snoozeOptions.finalEnabled
            prefs[Keys.FINAL_MINUTES] = settings.snoozeOptions.minutesBeforeEnd
            prefs[Keys.SKIPPED_ALARMS] = settings.skippedAlarmDates.map { (id, date) -> "$id:$date" }.toSet()
            prefs[Keys.ALARMS_MASTER] = settings.alarmsMasterEnabled
            prefs[Keys.ALARM_DELIVERY_MODE] = settings.alarmDeliveryMode.storageKey
            prefs[Keys.BPE_ENABLED] = settings.beforePrayerEnds.enabled
            prefs[Keys.BPE_LEAD_MIN] = settings.beforePrayerEnds.clampedLeadMinutes
            prefs[Keys.BPE_REPEAT_ENABLED] = settings.beforePrayerEnds.repeatEnabled
            prefs[Keys.BPE_REPEAT_INTERVAL] = settings.beforePrayerEnds.clampedRepeatInterval
            prefs[Keys.BPE_TARGETS_MASK] = settings.beforePrayerEnds.sanitizedTargetsMask
            prefs[Keys.BPE_PLAY_SOUND] = settings.beforePrayerEnds.playSound
            prefs[Keys.ISHA_END_MODE] = settings.ishaWindowEndMode.storageKey

            prefs[Keys.HANDLED_COUNTRY] = settings.handledAutoMethodCountry.orEmpty()
            val banner = settings.pendingMethodBanner
            if (banner != null) {
                prefs[Keys.BANNER_OLD] = banner.oldMethod.storageKey
                prefs[Keys.BANNER_NEW] = banner.newMethod.storageKey
                prefs[Keys.BANNER_CC] = banner.countryCode
            } else {
                prefs.remove(Keys.BANNER_OLD)
                prefs.remove(Keys.BANNER_NEW)
                prefs.remove(Keys.BANNER_CC)
            }

            prefs[Keys.NEEDS_LOCATION_SETUP] = settings.needsLocationSetup
            prefs[Keys.UPDATE_INTERVAL] = settings.updateCheckInterval.storageKey
            prefs[Keys.UPDATE_WIFI_ONLY] = settings.updateWifiOnly
            if (!settings.availableUpdateTag.isNullOrBlank()) {
                prefs[Keys.AVAILABLE_UPDATE_TAG] = settings.availableUpdateTag
            } else {
                prefs.remove(Keys.AVAILABLE_UPDATE_TAG)
            }

            PrayerType.entries.forEach { p ->
                val custom = settings.customNames[p].orEmpty().trim()
                if (custom.isBlank()) prefs.remove(Keys.customName(p)) else prefs[Keys.customName(p)] = custom

                val notif = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                prefs[Keys.alertEnabled(p)] = notif.athanAlertEnabled
                prefs.remove(Keys.systemSound(p))
                val overrideKey = Keys.notificationOverride(p)
                if (notif.soundOverride != null) prefs[overrideKey] = notif.soundOverride.storageKey
                else prefs.remove(overrideKey)
                val length = notif.playbackOverride
                if (length == null) prefs.remove(Keys.playbackOverride(p))
                else prefs[Keys.playbackOverride(p)] = length.storageKey
                prefs[Keys.soundEnabled(p)] = notif.athanSoundEnabled
                prefs[Keys.reminderEnabled(p)] = notif.reminderEnabled
                prefs[Keys.repeatMin(p)] = notif.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES)
                prefs[Keys.reminderMin(p)] = notif.reminderMinutesBefore.coerceIn(1, 120)
                prefs[Keys.adjMin(p)] = notif.timeAdjustmentMinutes.coerceIn(-190, 190)
            }
        }
        return readSettings(updated)
    }

    suspend fun save(settings: AppSettings) {
        update { settings }
    }
}
