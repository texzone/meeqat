package com.meeqat.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig

@Composable
internal fun soundName(settings: AppSettings, sound: MeeqatSound, alarm: Boolean): String = when (sound) {
    MeeqatSound.SYSTEM_DEFAULT -> if (alarm) stringResource(R.string.android_alarm) else stringResource(R.string.android_notification)
    MeeqatSound.CUSTOM_IMPORTED -> settings.customAudioDisplayName ?: stringResource(sound.labelRes)
    else -> stringResource(sound.labelRes).removeSuffix(" (CC0)")
}

@Composable
internal fun DefaultSounds(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit,
    preview: (MeeqatSound, Boolean) -> Unit,
) {
    SoundPicker(settings, alarm = true, selected = settings.alarmSound, preview = preview) { sound, _ ->
        if (sound != null) update { it.copy(alarmSound = sound) }
    }
    SoundPicker(settings, alarm = false, selected = settings.notificationSound, preview = preview) { sound, _ ->
        if (sound != null) update { it.copy(notificationSound = sound) }
    }
}

private data class SoundOption(val sound: MeeqatSound?, val muted: Boolean = false)

@Composable
internal fun SoundPicker(
    settings: AppSettings,
    alarm: Boolean,
    selected: MeeqatSound?,
    allowDefault: Boolean = false,
    muted: Boolean = false,
    preview: (MeeqatSound, Boolean) -> Unit,
    onChange: (MeeqatSound?, Boolean) -> Unit,
) {
    val default = if (alarm) settings.alarmSound else settings.notificationSound
    val options = buildList {
        if (allowDefault) add(SoundOption(null))
        if (allowDefault && !alarm) add(SoundOption(null, muted = true))
        add(SoundOption(MeeqatSound.SYSTEM_DEFAULT))
        MeeqatSound.entries.forEach { sound ->
            if (sound == MeeqatSound.SYSTEM_DEFAULT) return@forEach
            if (sound == MeeqatSound.CUSTOM_IMPORTED && settings.customAudioFilePath.isNullOrBlank()) return@forEach
            add(SoundOption(sound))
        }
    }
    ChoiceSetting(
        title = if (alarm) stringResource(R.string.alarm_sound) else stringResource(R.string.notification_sound),
        selected = SoundOption(if (muted) null else selected, muted),
        values = options,
        label = { choice ->
            when {
                choice.muted -> stringResource(R.string.silent)
                choice.sound == null -> stringResource(R.string.use_default) + " · " + soundName(settings, default, alarm)
                else -> soundName(settings, choice.sound, alarm)
            }
        },
    ) { choice ->
        onChange(choice.sound, choice.muted)
        if (!choice.muted) preview(choice.sound ?: default, alarm)
    }
}

@Composable
internal fun PerPrayerNotificationConfig.notificationSummary(settings: AppSettings): String {
    if (!athanAlertEnabled) return stringResource(R.string.off_state)
    val name = if (athanSoundEnabled) soundName(settings, soundOverride ?: settings.notificationSound, false) else stringResource(R.string.silent)
    return name + if (repeatMinutes > 0) " · ${intervalText(repeatMinutes)}" else ""
}
