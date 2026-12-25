package com.meeqat.app.data.prefs

import android.content.Context
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.domain.alarm.BeforePrayerEndsConfig
import com.meeqat.app.domain.alarm.BeforePrayerEndsTarget
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.domain.model.TodayTheme
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

object DirectBootSnapshotStore {
    private const val PREFS_NAME = "meeqat_direct_boot_snapshot"
    private const val KEY_JSON = "snapshot_v1"

    data class ScheduleSnapshot(
        val settings: AppSettings,
        val alarmRules: List<PrayerAlarmRule>,
    )

    private fun prefs(context: Context) =
        context.applicationContext
            .createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, settings: AppSettings, rules: List<PrayerAlarmRule>) {
        val root = JSONObject().apply {
            put("loc_name", settings.location.name)
            put("loc_lat", settings.location.latitude)
            put("loc_lon", settings.location.longitude)
            put("loc_tz", settings.location.timeZoneId)
            put("loc_gps", settings.location.useCurrentLocation)
            put("loc_cc", settings.location.countryCode.orEmpty())
            put("method", settings.calculationMethod.storageKey)
            put("madhab", settings.madhab.storageKey)
            put("high_lat", settings.highLatitudeRule.storageKey)
            put("sound", settings.notificationSound.storageKey)
            put("alarm_sound", settings.alarmSound.storageKey)
            put("custom_audio_path", settings.customAudioFilePath.orEmpty())
            put("duration", settings.playbackDuration.storageKey)
            put("alarm_duration", settings.alarmPlaybackDuration.storageKey)
            put("high_rel_athan", settings.highReliabilityAthan)
            put("alarm_background", settings.alarmBackground.name)
            put("alarm_sky", settings.alarmSky)
            put("theme", settings.todayTheme.storageKey)
            put("super_snooze", settings.snoozeOptions.superEnabled)
            put("final_snooze", settings.snoozeOptions.finalEnabled)
            put("final_minutes", settings.snoozeOptions.minutesBeforeEnd)
            put("alarms_master", settings.alarmsMasterEnabled)
            put("alarm_delivery", settings.alarmDeliveryMode.storageKey)
            put("bpe_enabled", settings.beforePrayerEnds.enabled)
            put("bpe_lead", settings.beforePrayerEnds.clampedLeadMinutes)
            put("bpe_repeat_on", settings.beforePrayerEnds.repeatEnabled)
            put("bpe_repeat_min", settings.beforePrayerEnds.clampedRepeatInterval)
            put("bpe_targets", settings.beforePrayerEnds.sanitizedTargetsMask)
            put("bpe_sound", settings.beforePrayerEnds.playSound)
            put("isha_end", settings.ishaWindowEndMode.storageKey)

            val names = JSONObject()
            settings.customNames.forEach { (p, n) -> names.put(p.storageKey, n) }
            put("custom_names", names)

            val notifObj = JSONObject()
            PrayerType.entries.forEach { p ->
                val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                notifObj.put(
                    p.storageKey,
                    JSONObject().apply {
                        put("alert", cfg.athanAlertEnabled)
                        put("repeat_min", cfg.repeatMinutes)
                        put("sound", cfg.athanSoundEnabled)
                        put("sound_override", cfg.soundOverride?.storageKey)
                        put("playback_override", cfg.playbackOverride?.storageKey)
                        put("rem", cfg.reminderEnabled)
                        put("rem_min", cfg.reminderMinutesBefore)
                        put("adj_min", cfg.timeAdjustmentMinutes)
                    },
                )
            }
            put("notifications", notifObj)

            val rulesArr = JSONArray()
            rules.forEach { r ->
                rulesArr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        settings.skippedAlarmDates[r.id]?.let { put("skip", it.toString()) }
                        put("prayer", r.prayer.storageKey)
                        put("enabled", r.enabled)
                        put("mode", r.timingMode.storageKey)
                        put("value", r.value)
                        put("weekdays", r.weekdayMask)
                        put("sound", r.sound?.storageKey.orEmpty())
                        put("playback_duration", r.playbackDuration?.storageKey.orEmpty())
                        put("vibrate", r.vibrate)
                        put("crescendo", r.crescendo)
                        put("snooze", r.snoozeMinutes)
                        put("repeat_min", r.repeatMinutes)
                        put("label", r.label)
                    },
                )
            }
            put("rules", rulesArr)
        }
        prefs(context).edit().putString(KEY_JSON, root.toString()).apply()
    }

    fun load(context: Context): ScheduleSnapshot? {
        val raw = prefs(context).getString(KEY_JSON, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val loc = LocationConfig(
                name = root.optString("loc_name", ""),
                latitude = root.optDouble("loc_lat", 37.3230),
                longitude = root.optDouble("loc_lon", -122.0322),
                timeZoneId = root.optString("loc_tz", java.time.ZoneId.systemDefault().id),
                useCurrentLocation = root.optBoolean("loc_gps", false),
                countryCode = root.optString("loc_cc", "").ifBlank { null },
            )
            val customNames = mutableMapOf<PrayerType, String>()
            root.optJSONObject("custom_names")?.let { obj ->
                PrayerType.entries.forEach { p ->
                    val v = obj.optString(p.storageKey, "")
                    if (v.isNotBlank()) customNames[p] = v
                }
            }
            val notifs = mutableMapOf<PrayerType, PerPrayerNotificationConfig>()
            val notifObj = root.optJSONObject("notifications")
            PrayerType.entries.forEach { p ->
                val def = PerPrayerNotificationConfig.defaultFor(p)
                val o = notifObj?.optJSONObject(p.storageKey)
                notifs[p] = if (o == null) def else PerPrayerNotificationConfig(
                    repeatMinutes = o.optInt("repeat_min", 0).coerceIn(0, MAX_REPEAT_MINUTES),
                    athanAlertEnabled = o.optBoolean("alert", def.athanAlertEnabled),
                    soundOverride = MeeqatSound.overrideFromKey(o.optString("sound_override"))
                        ?: MeeqatSound.SYSTEM_DEFAULT.takeIf { o.optBoolean("system_sound", false) },
                    playbackOverride = o.optString("playback_override").takeIf { it.isNotBlank() }
                        ?.let { AudioPlaybackDuration.fromStorageKey(it) },
                    athanSoundEnabled = o.optBoolean("sound", def.athanSoundEnabled),
                    reminderEnabled = o.optBoolean("rem", def.reminderEnabled),
                    reminderMinutesBefore = o.optInt("rem_min", def.reminderMinutesBefore),
                    timeAdjustmentMinutes = o.optInt("adj_min", def.timeAdjustmentMinutes),
                )
            }
            val settings = AppSettings(
                location = loc,
                calculationMethod = CalculationMethodOption.fromStorageKey(root.optString("method")),
                madhab = MadhabOption.fromStorageKey(root.optString("madhab")),
                highLatitudeRule = HighLatitudeOption.fromStorageKey(root.optString("high_lat")),
                customNames = customNames,
                notificationSound = MeeqatSound.fromStorageKey(root.optString("sound")),
                alarmSound = MeeqatSound.overrideFromKey(root.optString("alarm_sound")) ?: MeeqatSound.FAJR_HORIZON,
                customAudioFilePath = root.optString("custom_audio_path", "").ifBlank { null },
                playbackDuration = AudioPlaybackDuration.fromStorageKey(root.optString("duration")),
                alarmPlaybackDuration = AlarmPlaybackDuration.fromStorageKey(root.optString("alarm_duration").ifBlank { null }),
                highReliabilityAthan = root.optBoolean("high_rel_athan", false),
                prayerNotifications = notifs,
                alarmBackground = AlarmBackground.fromKey(root.optString("alarm_background")),
                alarmSky = root.optString("alarm_sky").ifBlank { null },
                todayTheme = TodayTheme.fromStorageKey(root.optString("theme")),
                snoozeOptions = SnoozeOptions(
                    superEnabled = root.optBoolean("super_snooze", false),
                    finalEnabled = root.optBoolean("final_snooze", false),
                    minutesBeforeEnd = root.optInt("final_minutes", 15).coerceIn(SnoozeOptions.MINUTES_RANGE),
                ),
                alarmsMasterEnabled = root.optBoolean("alarms_master", true),
                alarmDeliveryMode = AlarmDeliveryMode.fromStorageKey(root.optString("alarm_delivery").ifBlank { null }),
                beforePrayerEnds = BeforePrayerEndsConfig(
                    enabled = root.optBoolean("bpe_enabled", false),
                    leadMinutes = root.optInt("bpe_lead", 15).coerceIn(BeforePrayerEndsConfig.LEAD_RANGE),
                    repeatEnabled = root.optBoolean("bpe_repeat_on", false),
                    repeatIntervalMinutes = root.optInt("bpe_repeat_min", 5).coerceIn(BeforePrayerEndsConfig.REPEAT_RANGE),
                    enabledTargetsMask = root.optInt("bpe_targets", BeforePrayerEndsTarget.ALL_MASK) and BeforePrayerEndsTarget.ALL_MASK,
                    playSound = root.optBoolean("bpe_sound", true),
                ),
                ishaWindowEndMode = IshaWindowEndMode.fromStorageKey(root.optString("isha_end")),
            )
            val skipped = mutableMapOf<Long, LocalDate>()
            val rules = mutableListOf<PrayerAlarmRule>()
            val arr = root.optJSONArray("rules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.has("skip")) skipped[o.getLong("id")] = LocalDate.parse(o.getString("skip"))
                rules.add(
                    PrayerAlarmRule(
                        id = o.optLong("id", i.toLong() + 1L),
                        prayer = PrayerType.fromStorageKey(o.optString("prayer")),
                        enabled = o.optBoolean("enabled", false),
                        timingMode = AlarmTimingMode.fromStorageKey(o.optString("mode")),
                        value = o.optInt("value", 15),
                        weekdayMask = o.optInt("weekdays", 0b1111111),
                        sound = MeeqatSound.overrideFromKey(o.optString("sound")),
                        playbackDuration = AlarmPlaybackDuration.overrideFromStorageKey(o.optString("playback_duration")),
                        vibrate = o.optBoolean("vibrate", true),
                        crescendo = o.optBoolean("crescendo", true),
                        repeatMinutes = o.optInt("repeat_min", 0).coerceIn(0, MAX_REPEAT_MINUTES),
                        snoozeMinutes = o.optInt("snooze", 5),
                        label = o.optString("label", ""),
                    ),
                )
            }
            ScheduleSnapshot(settings = settings.copy(skippedAlarmDates = skipped), alarmRules = rules)
        }.getOrNull()
    }
}
