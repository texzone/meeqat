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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meeqat.app.R
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmPlaybackPlan
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.platform.audio.AudioDuration
import com.meeqat.app.ui.LocalSoundPreview
import com.meeqat.app.ui.theme.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    AlarmSoundPicker(
        settings = settings,
        selected = settings.alarmSound,
        playback = settings.alarmPlaybackDuration,
    ) { sound, duration ->
        if (sound != null) {
            update {
                it.copy(
                    alarmSound = sound,
                    alarmPlaybackDuration = requireNotNull(duration),
                )
            }
        }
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
internal fun formatDurationSeconds(seconds: Int): String = when {
    seconds < 60 -> stringResource(R.string.clip_seconds, seconds)
    seconds % 60 == 0 -> stringResource(R.string.minute_count, seconds / 60)
    else -> "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

internal fun formatApproxDuration(ms: Long): String {
    val roundedSec = ((ms + 500L) / 1_000L).coerceAtLeast(1L)
    return "${roundedSec / 60}:${(roundedSec % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun AlarmPlaybackDuration.summary(): String = when (this) {
    is AlarmPlaybackDuration.Timed -> formatDurationSeconds(seconds)
    AlarmPlaybackDuration.Full -> stringResource(R.string.alarm_full_clip)
    is AlarmPlaybackDuration.Custom -> clipTime(range.startMs) + " – " + clipTime(range.endMs)
}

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

@Composable
private fun rememberAlarmSoundDurationMs(settings: AppSettings, sound: MeeqatSound): Long? {
    val context = LocalContext.current
    if (sound.rawResId != null) {
        return remember(sound) { AudioDuration.readMs(context, sound, null, alarm = true) }
    }
    val customPath = settings.customAudioFilePath
    val customKey = if (sound == MeeqatSound.CUSTOM_IMPORTED && !customPath.isNullOrBlank()) {
        val file = File(customPath)
        "${settings.customAudioDisplayName}|$customPath|${file.lastModified()}|${file.length()}"
    } else {
        null
    }
    val duration by produceState<Long?>(initialValue = null, sound, customKey) {
        value = withContext(Dispatchers.IO) {
            AudioDuration.readMs(context, sound, customPath, alarm = true)
        }
    }
    return duration
}

@Composable
internal fun AlarmSoundPicker(
    settings: AppSettings,
    selected: MeeqatSound?,
    allowDefault: Boolean = false,
    playback: AlarmPlaybackDuration? = settings.alarmPlaybackDuration,
    onChange: (MeeqatSound?, AlarmPlaybackDuration?) -> Unit,
) {
    val player = LocalSoundPreview.current
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.alarm_sound)
    val current = SoundOption(selected)
    val source = selected ?: settings.alarmSound
    val duration = settings.alarmPlaybackFor(source, playback)
    val sourceDurationMs = rememberAlarmSoundDurationMs(settings, source)
    val summary = optionName(settings, current, alarm = true) + " · " + duration.summary()
    DisposableEffect(player) {
        onDispose { if (player?.alarm == true) player.stop() }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            SettingLink(title, summary) {
                player?.stop()
                open = true
            }
        }
        ListenButton(settings, source, alarm = true, clip = duration.previewRange(sourceDurationMs))
    }
    if (!open && player?.failed == true && player.alarm) {
        Text(stringResource(R.string.clip_error), color = ChampagneGold, style = MeeqatTypography.bodyMedium)
    }
    if (open) {
        val close = { player?.stop(); open = false }
        AlarmSoundSelection(settings, title, allowDefault, current, playback, close) { choice, length ->
            close()
            onChange(choice.sound, length)
        }
    }
}

private fun AudioPlaybackDuration.previewRange(): ClipRange? = when (this) {
    is AudioPlaybackDuration.Custom -> range
    else -> maxMillis?.let { ClipRange(0, it) }
}

private fun AlarmPlaybackDuration.previewRange(sourceDurationMs: Long?): ClipRange? = when (this) {
    is AlarmPlaybackDuration.Custom -> range
    is AlarmPlaybackDuration.Timed -> if (sourceDurationMs != null && sourceDurationMs > millis) {
        ClipRange(0, millis)
    } else null
    AlarmPlaybackDuration.Full -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmSoundSelection(
    settings: AppSettings,
    title: String,
    allowDefault: Boolean,
    initial: SoundOption,
    initialLength: AlarmPlaybackDuration?,
    close: () -> Unit,
    save: (SoundOption, AlarmPlaybackDuration?) -> Unit,
) {
    val player = LocalSoundPreview.current
    var selected by rememberSaveable { mutableStateOf(initial.sound) }
    var durationKey by rememberSaveable { mutableStateOf(initialLength?.storageKey) }
    var lastTimedSeconds by rememberSaveable {
        mutableIntStateOf(
            (initialLength as? AlarmPlaybackDuration.Timed)?.seconds
                ?: (initialLength as? AlarmPlaybackDuration.Custom)?.loopToSeconds
                ?: (settings.alarmPlaybackDuration as? AlarmPlaybackDuration.Timed)?.seconds
                ?: (settings.alarmPlaybackDuration as? AlarmPlaybackDuration.Custom)?.loopToSeconds
                ?: AlarmPlaybackDuration.DEFAULT_SECONDS,
        )
    }
    var trimming by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val source = selected ?: settings.alarmSound
    val current = SoundOption(selected)
    val parsedLength = durationKey?.let { AlarmPlaybackDuration.fromStorageKey(it) }
        ?.takeUnless { it is AlarmPlaybackDuration.Custom && it.sound != source }
        ?.takeUnless { source == MeeqatSound.SYSTEM_DEFAULT && (it is AlarmPlaybackDuration.Custom || it is AlarmPlaybackDuration.Full) }
    val length = parsedLength ?: if (allowDefault) null else AlarmPlaybackDuration.DEFAULT
    val effective = (length ?: settings.alarmPlaybackDuration).forSound(source)
    val custom = effective as? AlarmPlaybackDuration.Custom
    val sourceDurationMs = rememberAlarmSoundDurationMs(settings, source)
    val plan = remember(effective, sourceDurationMs) {
        AlarmPlaybackPlan.resolve(effective, sourceDurationMs)
    }
    val options = remember(settings.customAudioFilePath, allowDefault) {
        buildList {
            if (allowDefault) add(SoundOption(null))
            add(SoundOption(MeeqatSound.SYSTEM_DEFAULT))
            MeeqatSound.entries.forEach { sound ->
                if (sound == MeeqatSound.SYSTEM_DEFAULT) return@forEach
                if (sound == MeeqatSound.CUSTOM_IMPORTED && settings.customAudioFilePath.isNullOrBlank()) return@forEach
                add(SoundOption(sound))
            }
        }
    }

    if (trimming) {
        AudioClipEditor(
            settings = settings,
            sound = source,
            initial = custom?.range,
            onClose = { trimming = false },
            onSave = { range ->
                val loopSec = when {
                    custom != null && custom.sound == source -> custom.loopToSeconds
                        ?.takeIf { range.lengthMs < it * 1_000L }
                    range.lengthMs < AlarmPlaybackDuration.SHORT_CUSTOM_AUTO_LOOP_MS -> lastTimedSeconds
                    else -> null
                }
                durationKey = AlarmPlaybackDuration.Custom(source, range, loopSec).storageKey
                trimming = false
            },
            alarm = true,
        )
        return
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(ObsidianDeep).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val compact = maxHeight < 720.dp || LocalDensity.current.fontScale > 1.15f
            Column(Modifier.widthIn(max = 580.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = ChampagneGold) }
                    Text(title, style = MeeqatTypography.headlineSerif, color = IvoryText)
                }
                Column(Modifier.weight(1f).then(if (compact) Modifier.verticalScroll(scroll) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.alarm_ring_duration), style = MeeqatTypography.titleMedium, color = IvoryText)
                        val chipColors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep,
                            selectedLeadingIconColor = ObsidianDeep, labelColor = IvoryText,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (allowDefault) {
                                FilterChip(
                                    selected = length == null,
                                    onClick = { player?.stop(); durationKey = null },
                                    label = { Text(stringResource(R.string.default_label)) },
                                    colors = chipColors,
                                )
                            }
                            AlarmPlaybackDuration.PRESET_SECONDS.forEach { sec ->
                                val preset = AlarmPlaybackDuration.Timed(sec)
                                FilterChip(
                                    selected = length == preset,
                                    onClick = {
                                        player?.stop()
                                        lastTimedSeconds = sec
                                        durationKey = preset.storageKey
                                    },
                                    label = { Text(formatDurationSeconds(sec)) },
                                    colors = chipColors,
                                )
                            }
                            if (source != MeeqatSound.SYSTEM_DEFAULT) {
                                FilterChip(
                                    selected = length == AlarmPlaybackDuration.Full,
                                    onClick = {
                                        player?.stop()
                                        durationKey = AlarmPlaybackDuration.Full.storageKey
                                    },
                                    label = { Text(stringResource(R.string.clip_full)) },
                                    colors = chipColors,
                                )
                                FilterChip(
                                    selected = length is AlarmPlaybackDuration.Custom,
                                    onClick = { player?.stop(); trimming = true },
                                    label = { Text(stringResource(R.string.duration_custom)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCut, null, Modifier.size(16.dp)) },
                                    colors = chipColors,
                                )
                            }
                        }

                        val timed = effective as? AlarmPlaybackDuration.Timed
                        if (timed != null) {
                            NumberStepper(
                                text = formatDurationSeconds(timed.seconds),
                                value = timed.seconds,
                                range = AlarmPlaybackDuration.SECONDS_RANGE,
                            ) { delta ->
                                player?.stop()
                                val next = (timed.seconds + delta * AlarmPlaybackDuration.STEP_SECONDS)
                                    .coerceIn(AlarmPlaybackDuration.SECONDS_RANGE)
                                lastTimedSeconds = next
                                durationKey = AlarmPlaybackDuration.Timed(next).storageKey
                            }
                        }

                        if (custom != null) {
                            TextButton({ player?.stop(); trimming = true }) {
                                Text(custom.summary() + "  ·  " + stringResource(R.string.edit_alarm_clip))
                            }
                            val loopTarget = custom.loopToSeconds ?: lastTimedSeconds
                            if (custom.range.lengthMs < loopTarget * 1_000L) {
                                ToggleSetting(
                                    label = stringResource(R.string.alarm_loop_custom, formatDurationSeconds(loopTarget)),
                                    checked = custom.loopToSeconds != null,
                                ) { enabled ->
                                    player?.stop()
                                    val updated = custom.copy(loopToSeconds = if (enabled) loopTarget else null)
                                    durationKey = updated.storageKey
                                }
                            }
                        }

                        val hint = when {
                            source == MeeqatSound.SYSTEM_DEFAULT ->
                                stringResource(R.string.alarm_system_duration_hint, formatApproxDuration(plan.expectedTotalMs))
                            effective is AlarmPlaybackDuration.Custom -> {
                                val repeats = plan.repeatCount
                                if (repeats != null && repeats > 1) {
                                    stringResource(R.string.alarm_loop_summary, repeats, formatApproxDuration(plan.expectedTotalMs))
                                } else {
                                    stringResource(R.string.alarm_trimmed_summary, clipTime(plan.expectedTotalMs))
                                }
                            }
                            effective is AlarmPlaybackDuration.Full -> {
                                val repeats = plan.repeatCount
                                when {
                                    repeats != null && repeats > 1 ->
                                        stringResource(R.string.alarm_loop_summary, repeats, formatApproxDuration(plan.expectedTotalMs))
                                    sourceDurationMs != null ->
                                        stringResource(R.string.alarm_full_summary, formatApproxDuration(sourceDurationMs))
                                    else -> null
                                }
                            }
                            effective is AlarmPlaybackDuration.Timed -> {
                                val repeats = plan.repeatCount
                                when {
                                    repeats != null && repeats > 1 ->
                                        stringResource(R.string.alarm_loop_summary, repeats, formatApproxDuration(plan.expectedTotalMs))
                                    sourceDurationMs != null && sourceDurationMs > effective.millis ->
                                        stringResource(
                                            R.string.alarm_long_clip_hint,
                                            formatApproxDuration(effective.millis),
                                            formatApproxDuration(sourceDurationMs),
                                        )
                                    sourceDurationMs != null ->
                                        stringResource(R.string.alarm_full_summary, formatApproxDuration(sourceDurationMs))
                                    else -> null
                                }
                            }
                            else -> null
                        }
                        if (hint != null) {
                            Text(hint, style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                        }
                    }

                    Text(stringResource(R.string.preview_loop_hint), style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    Column(Modifier.selectableGroup().then(if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.forEach { option ->
                            val checked = current == option
                            val optionSound = option.sound ?: settings.alarmSound
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                                .background(if (checked) ObsidianCard else ObsidianDeep)
                                .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).heightIn(min = 58.dp)
                                    .selectable(checked, role = Role.RadioButton) {
                                        selected = option.sound
                                        if (player?.sound == optionSound) player?.stop()
                                        else player?.play(optionSound, settings.customAudioFilePath, isAlarm = true)
                                    }.padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    RadioButton(checked, onClick = null)
                                    Text(optionName(settings, option, alarm = true), style = MeeqatTypography.bodyMedium,
                                        color = if (checked) ChampagneGold else IvoryText)
                                }
                                ListenButton(settings, optionSound, alarm = true)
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
                    } else {
                        ListenButton(settings, source, alarm = true, clip = effective.previewRange(sourceDurationMs))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(optionName(settings, current, alarm = true), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MeeqatTypography.labelLarge, color = IvoryText)
                        Text(effective.summary(), style = MeeqatTypography.labelMedium, color = ChampagneGold)
                    }
                    Button({ save(current, length) }) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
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
        AudioClipEditor(settings, source, custom?.range, onClose = { trimming = false }, onSave = { range ->
            durationKey = AudioPlaybackDuration.Custom(source, range).storageKey
            trimming = false
        })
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
