package com.meeqat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.ui.LocalSoundPreview
import com.meeqat.app.ui.theme.*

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
) {
    SoundPicker(settings, alarm = true, selected = settings.alarmSound) { sound, _, _ ->
        if (sound != null) update { it.copy(alarmSound = sound) }
    }
    SoundPicker(settings, alarm = false, selected = settings.notificationSound) { sound, _, duration ->
        if (sound != null) update { it.copy(notificationSound = sound, playbackDuration = requireNotNull(duration)) }
    }
}

private data class SoundOption(val sound: MeeqatSound?, val muted: Boolean = false)

@Composable
private fun optionName(settings: AppSettings, option: SoundOption, alarm: Boolean): String {
    val default = if (alarm) settings.alarmSound else settings.notificationSound
    return when {
        option.muted -> stringResource(R.string.silent)
        option.sound == null -> stringResource(R.string.use_default) + " · " + soundName(settings, default, alarm)
        else -> soundName(settings, option.sound, alarm)
    }
}

@Composable
private fun AudioPlaybackDuration.summary(): String =
    if (this is AudioPlaybackDuration.Custom) clipTime(range.startMs) + " – " + clipTime(range.endMs)
    else stringResource(labelRes)

@Composable
private fun ListenButton(
    settings: AppSettings, source: MeeqatSound, alarm: Boolean, clip: ClipRange? = null,
) {
    val player = LocalSoundPreview.current
    val active = player?.sound == source && player.alarm == alarm && player.range == clip
    FilledTonalIconButton(onClick = {
        if (active) player?.stop() else player?.play(source, settings.customAudioFilePath, alarm, clip)
    }, modifier = Modifier.size(48.dp), colors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = if (active) ChampagneGold else ObsidianElevated,
        contentColor = if (active) ObsidianDeep else ChampagneGold,
    )) {
        Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
            if (active) stringResource(R.string.stop_audio)
            else stringResource(R.string.listen_sound, soundName(settings, source, alarm)))
    }
}

@Composable
internal fun SoundPicker(
    settings: AppSettings,
    alarm: Boolean,
    selected: MeeqatSound?,
    allowDefault: Boolean = false,
    muted: Boolean = false,
    playback: AudioPlaybackDuration? = settings.playbackDuration,
    onChange: (MeeqatSound?, Boolean, AudioPlaybackDuration?) -> Unit,
) {
    val player = LocalSoundPreview.current
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(if (alarm) R.string.alarm_sound else R.string.notification_sound)
    val current = SoundOption(if (muted) null else selected, muted)
    val default = if (alarm) settings.alarmSound else settings.notificationSound
    val source = selected ?: default
    val duration = settings.playbackFor(source, playback)
    val hasDuration = !muted && !alarm && source != MeeqatSound.SYSTEM_DEFAULT
    val summary = optionName(settings, current, alarm) + if (hasDuration) " · " + duration.summary() else ""
    DisposableEffect(player, alarm) {
        onDispose { if (player?.alarm == alarm) player.stop() }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            SettingLink(title, summary) {
                player?.stop()
                open = true
            }
        }
        if (!muted) ListenButton(settings, source, alarm, if (hasDuration) duration.previewRange() else null)
    }
    if (!open && player?.failed == true && player.alarm == alarm) {
        Text(stringResource(R.string.clip_error), color = ChampagneGold, style = MeeqatTypography.bodyMedium)
    }
    if (open) {
        val close = { player?.stop(); open = false }
        SoundSelection(settings, title, alarm, allowDefault, current, playback, close) { choice, length ->
            close()
            onChange(choice.sound, choice.muted, length)
        }
    }
}

private fun AudioPlaybackDuration.previewRange(): ClipRange? = when (this) {
    is AudioPlaybackDuration.Custom -> range
    else -> maxMillis?.let { ClipRange(0, it) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundSelection(
    settings: AppSettings, title: String, alarm: Boolean, allowDefault: Boolean,
    initial: SoundOption, initialLength: AudioPlaybackDuration?, close: () -> Unit,
    save: (SoundOption, AudioPlaybackDuration?) -> Unit,
) {
    val player = LocalSoundPreview.current
    val default = if (alarm) settings.alarmSound else settings.notificationSound
    var selected by rememberSaveable { mutableStateOf(initial.sound) }
    var silent by rememberSaveable { mutableStateOf(initial.muted) }
    var durationKey by rememberSaveable { mutableStateOf(initialLength?.storageKey) }
    var trimming by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val source = selected ?: default
    val current = SoundOption(selected, silent)
    val length = durationKey?.let { AudioPlaybackDuration.fromStorageKey(it) }
        ?.takeUnless { it is AudioPlaybackDuration.Custom && it.sound != source }
        ?: if (allowDefault) null else AudioPlaybackDuration.FULL
    val effective = length ?: settings.playbackDuration.forSound(source)
    val custom = effective as? AudioPlaybackDuration.Custom
    val options = remember(settings.customAudioFilePath, allowDefault, alarm) {
        buildList {
            if (allowDefault) add(SoundOption(null))
            if (allowDefault && !alarm) add(SoundOption(null, muted = true))
            add(SoundOption(MeeqatSound.SYSTEM_DEFAULT))
            MeeqatSound.entries.forEach { sound ->
                if (sound == MeeqatSound.SYSTEM_DEFAULT) return@forEach
                if (sound == MeeqatSound.CUSTOM_IMPORTED && settings.customAudioFilePath.isNullOrBlank()) return@forEach
                add(SoundOption(sound))
            }
        }
    }

    if (trimming) {
        AudioClipEditor(settings, source, custom?.range, onClose = { trimming = false }) { range ->
            durationKey = AudioPlaybackDuration.Custom(source, range).storageKey
            trimming = false
        }
        return
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(ObsidianDeep).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val compact = maxHeight < 560.dp || LocalDensity.current.fontScale > 1.3f
            Column(Modifier.widthIn(max = 580.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = ChampagneGold) }
                    Text(title, style = MeeqatTypography.headlineSerif, color = IvoryText)
                }
                Column(Modifier.weight(1f).then(if (compact) Modifier.verticalScroll(scroll) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!alarm && !silent) {
                        Column(Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(18.dp)).padding(14.dp)) {
                            Text(stringResource(R.string.playback_duration), style = MeeqatTypography.titleMedium, color = IvoryText)
                            if (source == MeeqatSound.SYSTEM_DEFAULT) {
                                Text(stringResource(R.string.system_duration), style = MeeqatTypography.bodyMedium, color = MutedIvory)
                            } else {
                                val chipColors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep,
                                    selectedLeadingIconColor = ObsidianDeep, labelColor = IvoryText,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (allowDefault) FilterChip(length == null, { player?.stop(); durationKey = null },
                                        { Text(stringResource(R.string.default_label)) }, colors = chipColors)
                                    AudioPlaybackDuration.presets.forEach { preset ->
                                        FilterChip(length == preset, { player?.stop(); durationKey = preset.storageKey },
                                            { Text(when (preset) {
                                                AudioPlaybackDuration.FULL -> stringResource(R.string.clip_full)
                                                else -> stringResource(R.string.clip_seconds, requireNotNull(preset.maxMillis) / 1000)
                                            }) }, colors = chipColors)
                                    }
                                    FilterChip(length is AudioPlaybackDuration.Custom, { player?.stop(); trimming = true },
                                        { Text(stringResource(R.string.duration_custom)) },
                                        leadingIcon = { Icon(Icons.Rounded.ContentCut, null, Modifier.size(16.dp)) },
                                        colors = chipColors)
                                }
                                if (custom != null) {
                                    TextButton({ player?.stop(); trimming = true }) {
                                        Text(custom.summary() + "  ·  " + stringResource(R.string.edit_clip))
                                    }
                                }
                            }
                        }
                    }
                    Text(stringResource(R.string.preview_loop_hint), style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    Column(Modifier.selectableGroup().then(if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.forEach { option ->
                            val checked = current == option
                            val optionSound = option.sound ?: default
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                                .background(if (checked) ObsidianCard else ObsidianDeep)
                                .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).heightIn(min = 58.dp)
                                    .selectable(checked, role = Role.RadioButton) {
                                        selected = option.sound
                                        silent = option.muted
                                        if (silent || player?.sound == optionSound) player?.stop()
                                        else player?.play(optionSound, settings.customAudioFilePath, alarm)
                                    }.padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    RadioButton(checked, onClick = null)
                                    Text(optionName(settings, option, alarm), style = MeeqatTypography.bodyMedium,
                                        color = if (checked) ChampagneGold else IvoryText)
                                }
                                if (!option.muted) ListenButton(settings, optionSound, alarm)
                            }
                        }
                    }
                }
                HorizontalDivider(color = SubtleBorder)
                if (player?.failed == true) Text(stringResource(R.string.clip_error), color = ChampagneGold)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (player?.sound != null) {
                        FilledIconButton({ player.stop() }) { Icon(Icons.Rounded.Stop, stringResource(R.string.stop_audio)) }
                    } else if (!silent) {
                        ListenButton(settings, source, alarm, if (alarm || source == MeeqatSound.SYSTEM_DEFAULT) null else effective.previewRange())
                    }
                    Column(Modifier.weight(1f)) {
                        Text(optionName(settings, current, alarm), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MeeqatTypography.labelLarge, color = IvoryText)
                        if (!alarm && !silent && source != MeeqatSound.SYSTEM_DEFAULT)
                            Text(effective.summary(), style = MeeqatTypography.labelMedium, color = ChampagneGold)
                    }
                    Button({ save(current, length) }) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}

@Composable
internal fun PerPrayerNotificationConfig.notificationSummary(settings: AppSettings): String {
    if (!athanAlertEnabled) return stringResource(R.string.off_state)
    val name = if (athanSoundEnabled) soundName(settings, soundOverride ?: settings.notificationSound, false) else stringResource(R.string.silent)
    return name + if (repeatMinutes > 0) " · ${intervalText(repeatMinutes)}" else ""
}
