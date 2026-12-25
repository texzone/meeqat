package com.meeqat.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.domain.alarm.AlarmDeliveryMode
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.platform.alarm.ActiveAlarmPayload
import com.meeqat.app.platform.alarm.AlarmRingingScreen
import com.meeqat.app.platform.alarm.AlarmRingingService
import com.meeqat.app.platform.alarm.RepeatSpec
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import com.meeqat.app.platform.alarm.importAlarmPhoto
import com.meeqat.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AlarmSettings(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit,
    test: () -> Unit,
) {
    val options = settings.snoozeOptions
    fun change(transform: (SnoozeOptions) -> SnoozeOptions) {
        update { it.copy(snoozeOptions = transform(it.snoozeOptions)) }
    }
    Text(stringResource(R.string.alarm_delivery_title), style = MeeqatTypography.titleMedium, color = ChampagneGold)
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AlarmDeliveryMode.entries.forEach { mode ->
            val active = settings.alarmDeliveryMode == mode
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(ObsidianCard)
                    .border(1.dp, if (active) ChampagneGold else SubtleBorder, shape)
                    .selectable(active, true, Role.RadioButton) {
                        update { it.copy(alarmDeliveryMode = mode) }
                    }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(active, onClick = null)
                Column {
                    Text(
                        stringResource(mode.labelRes),
                        style = MeeqatTypography.titleMedium,
                        color = if (active) ChampagneGold else IvoryText,
                    )
                    Text(
                        stringResource(mode.descRes),
                        style = MeeqatTypography.bodyMedium,
                        color = MutedIvory,
                    )
                }
            }
        }
    }
    Text(stringResource(R.string.alarm_background), style = MeeqatTypography.titleMedium, color = ChampagneGold)
    AlarmBackgroundPicker(settings, update)
    Text(stringResource(R.string.alarm_actions), style = MeeqatTypography.titleMedium, color = ChampagneGold)
    SettingsPanel {
        ToggleSetting(stringResource(R.string.super_snooze), options.superEnabled,
            stringResource(R.string.super_hint)) { enabled -> change { it.copy(superEnabled = enabled) } }
        HorizontalDivider(color = SubtleBorder)
        ToggleSetting(stringResource(R.string.final_reminder), options.finalEnabled,
            stringResource(R.string.final_hint)) { enabled -> change { it.copy(finalEnabled = enabled) } }
        if (options.finalEnabled) {
            NumberStepper(stringResource(R.string.minutes_before_end, options.minutesBeforeEnd),
                options.minutesBeforeEnd, SnoozeOptions.MINUTES_RANGE) { delta ->
                change { it.copy(minutesBeforeEnd = (it.minutesBeforeEnd + delta).coerceIn(SnoozeOptions.MINUTES_RANGE)) }
            }
        }
        Text(stringResource(R.string.prayer_delay_warning), style = MeeqatTypography.bodyMedium, color = ChampagneGold)
    }
    Text(stringResource(R.string.alarm_ring_duration), style = MeeqatTypography.titleMedium, color = ChampagneGold)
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
    OutlinedButton(onClick = test, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.test_alarm) + " · 5 s")
    }
}

@Composable
private fun AlarmBackgroundPicker(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var gallery by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val sky = NightSky.entries.find { it.asset.name == settings.alarmSky }
    if (gallery) {
        NightSkyGallery(listOfNotNull(sky), onClose = { gallery = false }, allowRotation = false) { selected ->
            gallery = false
            revision++
            update { it.copy(alarmBackground = AlarmBackground.SKY, alarmSky = selected.single().asset.name) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            saving = true
            try {
                context.importAlarmPhoto(uri)
                revision++
                update { it.copy(alarmBackground = AlarmBackground.PHOTO, alarmSky = null) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error = true
            } finally {
                saving = false
            }
        }
    }
    var prayer by rememberSaveable { mutableStateOf(PrayerType.FAJR) }
    val sample = remember(context, settings, prayer, revision) {
        val intent = ScheduleCoordinator.testAlarmIntent(context, settings, System.currentTimeMillis())
        intent.putExtra(AlarmRingingService.EXTRA_PRAYER_KEY, prayer.storageKey)
        intent.putExtra(AlarmRingingService.EXTRA_PRAYER_NAME, settings.customNameOrNull(prayer) ?: context.getString(prayer.labelRes))
        ActiveAlarmPayload(intent, requireNotNull(RepeatSpec.from(intent)))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.weight(.75f).aspectRatio(.46f).clip(RoundedCornerShape(16.dp))
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp)).clearAndSetSemantics {}) {
            val density = Density(LocalDensity.current.density * (maxWidth / 390.dp), 1f)
            CompositionLocalProvider(LocalDensity provides density) {
                AlarmRingingScreen(sample, preview = true, onDismiss = {}, onSnooze = {})
            }
        }
        Column(Modifier.weight(1f).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AlarmBackground.entries.forEach { option ->
                val active = settings.alarmBackground == option
                val shape = RoundedCornerShape(14.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(ObsidianCard)
                    .border(1.dp, if (active) ChampagneGold else SubtleBorder, shape)
                    .selectable(active, !saving, Role.RadioButton) {
                        error = false
                        when (option) {
                            AlarmBackground.SKY -> gallery = true
                            AlarmBackground.PHOTO -> runCatching { picker.launch("image/*") }.onFailure { error = true }
                            else -> update { it.copy(alarmBackground = option, alarmSky = null) }
                        }
                    }.heightIn(min = 52.dp).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(active, onClick = null)
                    Column {
                        Text(stringResource(option.label), style = MeeqatTypography.bodyMedium,
                            color = if (active) ChampagneGold else IvoryText)
                        val subtitle = when (option) {
                            AlarmBackground.PRAYER -> settings.todayTheme.labelRes
                            AlarmBackground.SKY -> sky?.label
                            else -> null
                        }
                        if (subtitle != null) Text(stringResource(subtitle), style = MeeqatTypography.labelMedium, color = MutedIvory)
                    }
                }
            }
        }
    }
    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (error) Text(stringResource(R.string.wall_image_error), color = ChampagneGold)
    if (settings.alarmBackground == AlarmBackground.PRAYER) {
        ChoiceSetting(stringResource(R.string.preview_prayer), prayer, PrayerType.entries, { stringResource(it.labelRes) }) { prayer = it }
    }
}
