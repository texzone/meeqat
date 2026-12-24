package com.meeqat.app.ui.screens

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.PrayerAlarmCalculator
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.DEFAULT_REPEAT_MINUTES
import com.meeqat.app.domain.model.DailyPrayerTimes
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.model.TravelerAlarms
import com.meeqat.app.domain.model.suggestTravelerMode
import com.meeqat.app.domain.model.awayFromHome
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.alarm.PendingRepeat
import com.meeqat.app.platform.alarm.ruleDescription
import com.meeqat.app.rememberClockFormat
import com.meeqat.app.shortDateFormat
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    settings: AppSettings,
    alarmRules: List<PrayerAlarmRule>,
    now: Instant,
    onProfileChange: (AlarmProfile) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onMasterToggle: (Boolean) -> Unit,
    onIshaEndChange: (IshaWindowEndMode) -> Unit,
    onToggleRule: (PrayerAlarmRule, Boolean) -> Unit,
    onSaveRule: (PrayerAlarmRule) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onTestAlarm5s: () -> Unit,
    bottomPadding: Dp,
    pendingRepeats: List<PendingRepeat>,
    onAcknowledge: (String) -> Unit,
    onUpdateNotification: (PrayerType, (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
    defaults: AlarmDefaults,
    onApplyDefaults: (AlarmDefaults) -> Unit,
    canUndoProfile: Boolean = false,
    onUndoProfile: () -> Unit = {},
    onTravelerToggle: (Boolean) -> Unit = {},
    onTravelerPromptSeen: () -> Unit = {},
    onEditHome: () -> Unit = {},
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = settings.location.zoneId
    val timeFmt = rememberClockFormat(zone)
    var editingRule by remember { mutableStateOf<PrayerAlarmRule?>(null) }
    var notificationPrayer by rememberSaveable { mutableStateOf<PrayerType?>(null) }
    var editingDefaults by rememberSaveable { mutableStateOf(false) }
    var options by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirmProfile by rememberSaveable { mutableStateOf<AlarmProfile?>(null) }
    val prayers = PrayerType.alarmOrder
    val listState = rememberLazyListState()
    var travelerInfo by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(false) }
    LaunchedEffect(settings.suggestTravelerMode, settings.travelerMode, settings.awayFromHome) {
        if (settings.suggestTravelerMode) {
            listState.scrollToItem(0)
            highlighted = true
            onTravelerPromptSeen()
        } else if (settings.travelerMode || !settings.awayFromHome) highlighted = false
    }
    val effective = remember(settings.travelerMode, alarmRules, defaults) {
        TravelerAlarms.effective(alarmRules, defaults, settings.travelerMode)
    }
    val profile = AlarmProfile.selected(alarmRules)
    val upcoming = remember(effective, settings, now.epochSecond / 60) {
        val cache = mutableMapOf<LocalDate, DailyPrayerTimes>()
        effective.associate { rule ->
            val candidate = rule.copy(enabled = true)
            val first = PrayerAlarmCalculator.findNextOccurrence(candidate, settings, now,
                dayTimesCache = cache, includeSkipped = true)
            val skipped = first?.takeIf { settings.skippedAlarmDates[rule.id] == it.prayerLocalDate }
            val next = if (skipped == null) first else PrayerAlarmCalculator.findNextOccurrence(
                candidate, settings, now, dayTimesCache = cache,
            )
            rule.id to (skipped to next)
        }
    }
    val times = upcoming.mapValues { (id, dates) ->
        pendingRepeats.firstOrNull { it.forRule(id) }?.at ?: dates.second?.triggerAt
    }
    val next = effective.filter { it.enabled && times[it.id] != null }.minByOrNull { times[it.id]!! }
    val nextText = when {
        !settings.alarmsMasterEnabled -> stringResource(R.string.alarms_paused)
        next == null -> stringResource(R.string.edit_time_hint)
        else -> {
            val name = settings.customNameOrNull(next.prayer) ?: stringResource(next.prayer.labelRes)
            val at = times[next.id]!!
            val date = at.atZone(zone).toLocalDate()
            val day = if (date == now.atZone(zone).toLocalDate()) "" else date.format(shortDateFormat(locale)) + " · "
            stringResource(R.string.widget_next, name) + " · $day${timeFmt.format(at)}"
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(ObsidianDeep),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = bottomPadding + 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.prayer_alarms_title), modifier = Modifier.weight(1f),
                    style = MeeqatTypography.displaySerif, fontSize = 33.sp, color = IvoryText)
                IconButton(onClick = { adding = true }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.add_alarm), tint = ChampagneGold)
                }
                Switch(
                    checked = settings.alarmsMasterEnabled, onCheckedChange = onMasterToggle,
                    modifier = Modifier.semantics { contentDescription = context.getString(R.string.all_alarms) },
                )
            }
            Text(nextText, style = MeeqatTypography.labelLarge, color = ChampagneGold)
        }
        item {
            TravelerCard(
                settings, highlighted, travelerInfo,
                showInfo = { travelerInfo = !travelerInfo; highlighted = false },
                toggle = { highlighted = false; onTravelerToggle(it) },
                editHome = onEditHome,
            )
        }
        item {
            AlarmProfilePicker(profile, canUndoProfile, onUndoProfile) { selected ->
                if (!settings.alarmsMasterEnabled || (profile == null && alarmRules.any { it.prayer.isObligatory })) confirmProfile = selected
                else onProfileChange(selected)
            }
        }
        item {
            SettingLink(
                stringResource(R.string.alarm_defaults),
                listOf(daysSummary(defaults.weekdayMask),
                    if (defaults.repeatMinutes == 0) stringResource(R.string.no_repeat) else intervalText(defaults.repeatMinutes)
                ).joinToString(" · "),
                Icons.Rounded.Tune,
            ) { editingDefaults = true }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ObsidianCard)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.custom_profile), Modifier.weight(1f), style = MeeqatTypography.titleMedium, color = IvoryText)
                    Text(stringResource(R.string.notify), Modifier.width(62.dp), style = MeeqatTypography.labelMedium, color = MutedIvory, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.alarm), Modifier.width(62.dp), style = MeeqatTypography.labelMedium, color = MutedIvory, textAlign = TextAlign.Center)
                }
                prayers.forEach { prayer ->
                    val name = settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes)
                    val rules = effective.filter { it.prayer == prayer }
                    val cfg = settings.prayerNotifications[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
                    HorizontalDivider(color = SubtleBorder)
                    val rows = rules.ifEmpty { listOf(defaults.newRule(prayer)) }
                    rows.forEachIndexed { index, rule ->
                        val managed = settings.travelerMode && TravelerAlarms.controls(prayer, index == 0)
                        val pending = pendingRepeats.firstOrNull { it.forRule(rule.id) }
                        val title = if (index == 0) name else rule.label.ifBlank { "$name · ${index + 1}" }
                        val time = times[rule.id]?.let(timeFmt::format)
                        val timing = when {
                            prayer == PrayerType.QIYAM && rule.id == 0L -> stringResource(R.string.last_third_night)
                            rule.id == 0L -> null
                            else -> context.ruleDescription(rule)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).clickable(
                                    role = Role.Button, onClickLabel = stringResource(R.string.edit_alarm_for, title),
                                ) { editingRule = rule }.padding(vertical = 10.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(title, style = MeeqatTypography.titleMedium, color = IvoryText)
                                Text(
                                    listOfNotNull(
                                        time ?: if (rule.id == 0L) stringResource(R.string.add_alarm) else stringResource(R.string.select_days),
                                        timing,
                                        if (rule.id != 0L && rule.repeatMinutes > 0) intervalText(rule.repeatMinutes) else null,
                                    ).joinToString(" · "),
                                    style = MeeqatTypography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = if (rule.enabled && settings.alarmsMasterEnabled) ChampagneGold else MutedIvory,
                                )
                            }
                            if (index == 0 && prayer != PrayerType.QIYAM) {
                                IconButton(onClick = { notificationPrayer = prayer }, modifier = Modifier.width(62.dp)) {
                                    val state = when {
                                        cfg.athanAlertEnabled -> stringResource(R.string.on_state)
                                        cfg.reminderEnabled -> stringResource(R.string.reminder_only)
                                        else -> stringResource(R.string.off_state)
                                    }
                                    Icon(
                                        when {
                                            cfg.athanAlertEnabled -> Icons.Rounded.NotificationsActive
                                            cfg.reminderEnabled -> Icons.Rounded.Notifications
                                            else -> Icons.Rounded.NotificationsOff
                                        },
                                        stringResource(R.string.notification_for, name, state),
                                        tint = if (cfg.athanAlertEnabled || cfg.reminderEnabled) ChampagneGold else MutedIvory,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                            Box(Modifier.width(62.dp), contentAlignment = Alignment.Center) {
                                RuleSwitch(rule.enabled, managed, settings.alarmsMasterEnabled,
                                    context.getString(R.string.alarm_for, title)) { onToggleRule(rule, it) }
                            }
                        }
                        if (pending != null) {
                            TextButton(onClick = { onAcknowledge(pending.key) }) {
                                Text(stringResource(if (pending.snoozed) R.string.dismiss_alarm else R.string.ack_alarm))
                            }
                        } else if (rule.enabled && settings.alarmsMasterEnabled) {
                            val (skipped, scheduled) = upcoming[rule.id] ?: (null to null)
                            val target = skipped ?: scheduled
                            if (target != null && target.triggerAt > now) {
                                val date = target.ringLocalDate.format(shortDateFormat(locale))
                                val detail = "$date · ${timeFmt.format(target.triggerAt)}"
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (skipped != null) stringResource(R.string.alarm_skipped, detail) else detail,
                                        Modifier.weight(1f), style = MeeqatTypography.labelMedium,
                                        color = if (skipped != null) ChampagneGold else MutedIvory,
                                    )
                                    TextButton(onClick = {
                                        onUpdateSettings { current ->
                                            val updated = if (skipped != null) current.skippedAlarmDates - rule.id
                                                else current.skippedAlarmDates + (rule.id to target.prayerLocalDate)
                                            current.copy(skippedAlarmDates = updated)
                                        }
                                    }) {
                                        Text(stringResource(if (skipped != null) R.string.undo else R.string.skip_next))
                                    }
                                }
                            }
                        }
                    }
                    pendingRepeats.firstOrNull { it.forNotification(prayer) }?.let { pending ->
                        TextButton(onClick = { onAcknowledge(pending.key) }) {
                            Text(stringResource(R.string.ack_notification) + " · " + timeFmt.format(pending.at))
                        }
                    }
                }
            }
        }
        item {
            SettingLink(stringResource(R.string.sounds_options), stringResource(R.string.sounds_hint), Icons.Rounded.Tune) { options = true }
        }
    }

    if (editingDefaults) {
        ModalBottomSheet(
            onDismissRequest = { editingDefaults = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianCard,
        ) {
            AlarmDefaultsEditor(defaults) {
                onApplyDefaults(it)
                editingDefaults = false
            }
        }
    }

    confirmProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmProfile = null },
            containerColor = ObsidianCard,
            title = { Text(stringResource(if (profile == null) R.string.replace_profile else R.string.resume_alarms), style = MeeqatTypography.headlineSerif) },
            text = {
                Text(stringResource(R.string.profile_effect, stringResource(target.titleRes)) +
                    if (settings.alarmsMasterEnabled) "" else " " + stringResource(R.string.resume_hint))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmProfile = null
                    onProfileChange(target)
                }) { Text(stringResource(R.string.use_profile, stringResource(target.titleRes))) }
            },
            dismissButton = {
                TextButton(onClick = { confirmProfile = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.add_alarm), style = MeeqatTypography.headlineSerif) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    prayers.forEach { prayer ->
                        TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                            adding = false
                            editingRule = defaults.newRule(prayer).copy(enabled = true, value = 0)
                        }) { Text(settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (options) {
        ModalBottomSheet(
            onDismissRequest = { options = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianDeep,
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.default_sounds), style = MeeqatTypography.headlineSerif, color = IvoryText)
                DefaultSounds(settings, onUpdateSettings)
                Text(stringResource(R.string.sounds_per_prayer),
                    style = MeeqatTypography.bodyMedium, color = MutedIvory)
                HorizontalDivider(color = SubtleBorder)
                ChoiceSetting(stringResource(R.string.end_isha), settings.ishaWindowEndMode, IshaWindowEndMode.entries,
                    { stringResource(it.labelRes) }, onIshaEndChange)
                OutlinedButton(onClick = onTestAlarm5s, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.test_alarm) + " · 5 s")
                }
                Button(onClick = { options = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.done))
                }
            }
        }
    }

    notificationPrayer?.let { prayer ->
        val cfg = settings.prayerNotifications[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
        ModalBottomSheet(
            onDismissRequest = { notificationPrayer = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianCard,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes),
                    style = MeeqatTypography.headlineSerif, color = IvoryText)
                PrayerNotificationControls(settings, cfg) { change -> onUpdateNotification(prayer, change) }
                Button(onClick = { notificationPrayer = null }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.done))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editingRule?.let { draft ->
        val canDelete = draft.id != 0L && (alarmRules.count { it.prayer == draft.prayer } > 1 || !draft.prayer.isObligatory)
        val original = alarmRules.firstOrNull { it.id == draft.id }
        val managed = settings.travelerMode && TravelerAlarms.controls(
            draft.prayer, alarmRules.firstOrNull { it.prayer == draft.prayer }?.id == draft.id,
        )
        AlarmRuleEditorSheet(
            initial = draft, managed = managed,
            settings = settings,
            now = now,
            onSave = { updated ->
                // Opening and saving a borrowed rule must not make the loan permanent.
                if (!managed) onSaveRule(updated)
                else if (original == null || updated != draft) {
                    onSaveRule(updated.copy(enabled = original?.enabled ?: false))
                }
                editingRule = null
            },
            onDelete = if (canDelete) {
                {
                    onDeleteRule(draft.id)
                    editingRule = null
                }
            } else {
                null
            },
            onDismiss = { editingRule = null },
        )
    }
}

@Composable
private fun RuleSwitch(
    checked: Boolean, managed: Boolean, master: Boolean, title: String, toggle: (Boolean) -> Unit,
) {
    val travel = stringResource(R.string.traveler_mode)
    val state = stringResource(if (checked) R.string.on_state else R.string.off_state)
    Switch(
        checked = checked, onCheckedChange = toggle, enabled = master && !managed,
        modifier = Modifier.semantics {
            contentDescription = title
            if (managed) stateDescription = "$travel · $state"
        },
        thumbContent = if (managed) {
            { Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = if (checked && master) ChampagneGold else ObsidianDeep) }
        } else null,
        colors = if (managed && master) SwitchDefaults.colors(
            disabledCheckedTrackColor = ChampagneGold,
            disabledCheckedThumbColor = ObsidianDeep,
            disabledUncheckedThumbColor = MutedIvory,
            disabledUncheckedTrackColor = ObsidianElevated,
            disabledUncheckedBorderColor = MutedIvory,
        ) else SwitchDefaults.colors(),
    )
}

@Composable
private fun AlarmProfilePicker(
    selected: AlarmProfile?,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onSelect: (AlarmProfile) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alarm_profiles), Modifier.weight(1f), style = MeeqatTypography.titleMedium, color = IvoryText)
            if (canUndo) {
                TextButton(onClick = onUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.undo))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 278.dp * LocalDensity.current.fontScale
            val option: @Composable (AlarmProfile, Modifier) -> Unit = { profile, modifier ->
                val active = profile == selected
                val color = if (active) ObsidianDeep else IvoryText
                val amount = if (profile == AlarmProfile.PUNCTUAL) "+" + stringResource(R.string.minute_count, 15) else percentText(profile.value)
                val button = modifier.clip(RoundedCornerShape(13.dp))
                    .background(if (active) ChampagneGold else ObsidianElevated)
                    .selectable(active, role = Role.RadioButton) {
                        onSelect(profile)
                    }
                    .heightIn(min = 48.dp)
                if (stacked) {
                    Row(
                        button.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(profile.titleRes), style = MeeqatTypography.labelLarge, color = color)
                        Text(amount, style = MeeqatTypography.labelMedium, color = color)
                    }
                } else {
                    Column(
                        button.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(stringResource(profile.titleRes), style = MeeqatTypography.labelLarge, color = color)
                        Text(amount, style = MeeqatTypography.labelMedium, color = color)
                    }
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.selectableGroup()) {
                    AlarmProfile.entries.forEach { option(it, Modifier.fillMaxWidth()) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.selectableGroup()) {
                    AlarmProfile.entries.forEach { option(it, Modifier.weight(1f)) }
                }
            }
        }
        val description = when (selected) {
            AlarmProfile.PUNCTUAL -> stringResource(R.string.desc_punctual)
            AlarmProfile.BALANCED -> stringResource(R.string.desc_balanced)
            AlarmProfile.DELAYED -> stringResource(R.string.desc_delayed)
            null -> stringResource(R.string.desc_custom)
        }
        Text(description, style = MeeqatTypography.labelMedium, color = MutedIvory)
    }
}

@Composable
private fun percentText(value: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, value) { java.text.NumberFormat.getPercentInstance(locale).format(value / 100.0) }
}

@Composable
private fun daysSummary(mask: Int): String {
    if (mask == WeekdayMask.ALL) return stringResource(R.string.every_day)
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L..6L).map(first::plus).filter { WeekdayMask.isEnabled(mask, it) }
        .joinToString(" · ") { it.getDisplayName(TextStyle.SHORT, locale) }
}

@Composable
private fun AlarmDays(mask: Int, change: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    Text(stringResource(R.string.alarm_days), style = MeeqatTypography.labelMedium, color = IvoryText)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(7) { index ->
            val day = first.plus(index.toLong())
            val on = WeekdayMask.isEnabled(mask, day)
            val fullName = day.getDisplayName(TextStyle.FULL, locale)
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (on) ChampagneGold else ObsidianElevated)
                    .toggleable(on, role = Role.Checkbox) { change(mask xor WeekdayMask.bitFor(day)) }
                    .semantics { contentDescription = fullName },
                contentAlignment = Alignment.Center,
            ) {
                Text(day.getDisplayName(TextStyle.NARROW, locale), Modifier.clearAndSetSemantics {},
                    style = MeeqatTypography.labelLarge, color = if (on) ObsidianDeep else IvoryText)
            }
        }
    }
    Text(if (mask == WeekdayMask.EMPTY) stringResource(R.string.select_day) else daysSummary(mask),
        style = MeeqatTypography.labelMedium, color = if (mask == WeekdayMask.EMPTY) ChampagneGold else MutedIvory)
}

@Composable
internal fun AlarmDefaultsEditor(defaults: AlarmDefaults, apply: (AlarmDefaults) -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(defaults.weekdayMask) }
    var repeating by rememberSaveable { mutableStateOf(defaults.repeatMinutes > 0) }
    var input by rememberSaveable {
        mutableStateOf((defaults.repeatMinutes.takeIf { it > 0 } ?: DEFAULT_REPEAT_MINUTES).toString())
    }
    val interval = if (repeating) input.toIntOrNull() ?: 0 else 0
    val valid = !repeating || interval in 1..MAX_REPEAT_MINUTES
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.alarm_defaults), style = MeeqatTypography.headlineSerif, color = IvoryText)
        AlarmDays(days) { days = it }
        ToggleSetting(stringResource(R.string.repeat_alarm), repeating) { repeating = it }
        if (repeating) RepeatIntervalField(input, valid) { input = it }
        Text(stringResource(R.string.default_explanation), style = MeeqatTypography.bodyMedium, color = MutedIvory)
        Button(onClick = { apply(AlarmDefaults(days, interval)) }, enabled = days != WeekdayMask.EMPTY && valid,
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.apply_all))
        }
    }
}

private enum class TimingChoice(val profile: AlarmProfile? = null) {
    START,
    PUNCTUAL(AlarmProfile.PUNCTUAL),
    BALANCED(AlarmProfile.BALANCED),
    DELAYED(AlarmProfile.DELAYED),
    CUSTOM,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmRuleEditorSheet(
    initial: PrayerAlarmRule,
    managed: Boolean,
    settings: AppSettings,
    now: Instant,
    onSave: (PrayerAlarmRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = settings.location.zoneId
    val today = now.atZone(zone).toLocalDate()
    val qiyam = initial.prayer == PrayerType.QIYAM
    // The night ending at today's Fajr belongs to yesterday's prayer calculation.
    val firstDate = if (qiyam) today.minusDays(1) else today
    val todayTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate, settings) }
    val tomorrowTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate.plusDays(1), settings) }
    val dayAfterTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate.plusDays(2), settings) }
    val timeFmt = rememberClockFormat(zone)

    var enabled by rememberSaveable { mutableStateOf(if (managed) initial.id != 0L && initial.enabled else initial.enabled || initial.id == 0L) }
    var details by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var repeatMinutes by rememberSaveable { mutableIntStateOf(initial.repeatMinutes) }
    var mode by rememberSaveable { mutableStateOf(initial.timingMode) }
    var value by rememberSaveable { mutableIntStateOf(initial.value) }
    var weekdayMask by rememberSaveable { mutableIntStateOf(initial.weekdayMask) }
    var sound by rememberSaveable { mutableStateOf(initial.sound) }
    var playbackDurationKey by rememberSaveable { mutableStateOf(initial.playbackDuration?.storageKey) }
    var vibrate by rememberSaveable { mutableStateOf(initial.vibrate) }
    var crescendo by rememberSaveable { mutableStateOf(initial.crescendo) }
    var snoozeMinutes by rememberSaveable { mutableIntStateOf(initial.snoozeMinutes) }
    var label by rememberSaveable { mutableStateOf(initial.label) }
    val playbackDuration = AlarmPlaybackDuration.overrideFromStorageKey(playbackDurationKey)

    val draftRule = PrayerAlarmRule(
        id = initial.id,
        prayer = initial.prayer,
        enabled = enabled,
        timingMode = mode,
        value = value,
        weekdayMask = weekdayMask,
        sound = sound,
        playbackDuration = playbackDuration,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        repeatMinutes = repeatMinutes,
        label = label,
    )
    val todayPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, todayTimes, tomorrowTimes, settings.ishaWindowEndMode, zone)
    val tomorrowPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, tomorrowTimes, dayAfterTimes, settings.ishaWindowEndMode, zone)
    val prayerLabel = settings.customNameOrNull(initial.prayer) ?: stringResource(initial.prayer.labelRes)
    @Composable fun dayLabel(date: LocalDate) = when (date) {
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> date.format(shortDateFormat(locale))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ObsidianCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.alarm_for, prayerLabel),
                    modifier = Modifier.weight(1f),
                    style = MeeqatTypography.headlineSerif,
                    color = IvoryText,
                )
                RuleSwitch(enabled, managed, true, stringResource(R.string.enable_alarm)) { enabled = it }
            }
            if (managed) Text(stringResource(R.string.traveler_managed),
                style = MeeqatTypography.bodyMedium, color = ChampagneGold)
            Column(
                modifier = Modifier.fillMaxWidth().background(ObsidianElevated, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(dayLabel(todayPreview.ringLocalDate), style = MeeqatTypography.labelMedium, color = MutedIvory)
                        Text(timeFmt.format(todayPreview.triggerAt), style = MeeqatTypography.tabularTime, color = ChampagneGold)
                    }
                    Column {
                        Text(dayLabel(tomorrowPreview.ringLocalDate), style = MeeqatTypography.labelMedium, color = MutedIvory)
                        Text(timeFmt.format(tomorrowPreview.triggerAt), style = MeeqatTypography.tabularTime, color = IvoryText)
                    }
                }
                val startName = if (qiyam) stringResource(R.string.last_third) else stringResource(R.string.start)
                val endName = when (initial.prayer) {
                    PrayerType.FAJR -> stringResource(R.string.prayer_sunrise)
                    PrayerType.QIYAM -> stringResource(R.string.prayer_fajr)
                    else -> stringResource(R.string.end)
                }
                Text(
                    "$startName ${timeFmt.format(todayPreview.windowStart)} · $endName ${timeFmt.format(todayPreview.windowEnd)}",
                    style = MeeqatTypography.labelMedium, color = MutedIvory,
                )
                if (todayPreview.wasClampedToStart) {
                    Text(stringResource(R.string.short_window), style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
            }

            if (!qiyam) {
                val timing = when {
                    custom -> TimingChoice.CUSTOM
                    mode == AlarmTimingMode.OFFSET_FROM_START && value == 0 -> TimingChoice.START
                    else -> TimingChoice.entries.firstOrNull { it.profile?.matches(draftRule) == true } ?: TimingChoice.CUSTOM
                }
                ChoiceSetting(stringResource(R.string.alarm_time), timing, TimingChoice.entries, { choice ->
                    when (val preset = choice.profile) {
                        null -> stringResource(if (choice == TimingChoice.START) R.string.at_start else R.string.custom_time)
                        else -> stringResource(preset.titleRes) + " · " + context.ruleDescription(draftRule.copy(timingMode = preset.mode, value = preset.value))
                    }
                }) { choice ->
                    custom = choice == TimingChoice.CUSTOM
                    if (choice.profile != null) {
                        mode = choice.profile.mode
                        value = choice.profile.value
                    } else if (choice == TimingChoice.START) {
                        mode = AlarmTimingMode.OFFSET_FROM_START
                        value = 0
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val fajr = initial.prayer == PrayerType.FAJR
                ChoiceSetting(stringResource(R.string.measure_from), mode, AlarmTimingMode.entries, { item ->
                    when (item) {
                        AlarmTimingMode.MINUTES_BEFORE_END -> when {
                            fajr -> stringResource(R.string.before_sunrise)
                            qiyam -> stringResource(R.string.before_fajr)
                            else -> stringResource(R.string.before_end)
                        }
                        AlarmTimingMode.PERCENT_ELAPSED -> stringResource(R.string.window_percent)
                        AlarmTimingMode.OFFSET_FROM_START -> if (qiyam) stringResource(R.string.qiyam_start) else stringResource(R.string.prayer_start)
                    }
                }) { selected ->
                    if (mode != selected) {
                        mode = selected
                        value = when (mode) {
                            AlarmTimingMode.MINUTES_BEFORE_END -> 15
                            AlarmTimingMode.PERCENT_ELAPSED -> 50
                            AlarmTimingMode.OFFSET_FROM_START -> 0
                        }
                    }
                }
                val range = when (mode) {
                    AlarmTimingMode.MINUTES_BEFORE_END -> 1..180
                    AlarmTimingMode.PERCENT_ELAPSED -> 1..99
                    AlarmTimingMode.OFFSET_FROM_START -> -180..180
                }
                val amount = if (mode == AlarmTimingMode.PERCENT_ELAPSED) percentText(value) else stringResource(R.string.minute_count, value)
                NumberStepper(amount, value, range) { step -> value = (value + step).coerceIn(range) }
                Slider(
                    value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
                    onValueChange = { value = it.roundToInt() },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                )
                Text(
                    context.ruleDescription(draftRule),
                    style = MeeqatTypography.bodyMedium, color = ChampagneGold,
                )
            }
            AlarmSoundPicker(
                settings = settings,
                selected = sound,
                allowDefault = true,
                playback = playbackDuration,
            ) { selected, duration ->
                sound = selected
                playbackDurationKey = duration?.storageKey
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RepeatControls(stringResource(R.string.repeat_alarm), repeatMinutes) { repeatMinutes = it }
                if (repeatMinutes > 0 && todayPreview.triggerAt.plusSeconds(repeatMinutes * 60L) >= todayPreview.windowEnd) {
                    Text(stringResource(R.string.repeat_late), style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
                HorizontalDivider(color = SubtleBorder)
                AlarmDays(weekdayMask) { weekdayMask = it }
            }

            TextButton(onClick = { details = !details }) {
                Text(if (details) stringResource(R.string.hide_options) else stringResource(R.string.more_options))
            }
            if (details) {
                ToggleSetting(stringResource(R.string.vibrate), vibrate) { vibrate = it }
                ToggleSetting(stringResource(R.string.crescendo), crescendo) { crescendo = it }
                Column {
                    Text(stringResource(R.string.snooze_time), style = MeeqatTypography.bodyMedium, color = IvoryText)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { mins ->
                            FilterChip(
                                selected = snoozeMinutes == mins,
                                onClick = { snoozeMinutes = mins },
                                label = { Text(stringResource(R.string.minute_count, mins), style = MeeqatTypography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.optional_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    onClick = {
                        val zdt = todayPreview.triggerAt.atZone(zone)
                        val clockIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                            putExtra(AlarmClock.EXTRA_HOUR, zdt.hour)
                            putExtra(AlarmClock.EXTRA_MINUTES, zdt.minute)
                            putExtra(AlarmClock.EXTRA_MESSAGE, "$prayerLabel · ${context.ruleDescription(draftRule)}")
                        }
                        runCatching { context.startActivity(clockIntent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MutedIvory, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.copy_clock), color = MutedIvory, style = MeeqatTypography.labelSmall)
                }
            }
        }

        HorizontalDivider(color = SubtleBorder)
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onDelete != null) {
                OutlinedButton(
                    onClick = onDelete,
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE07A5F)),
                ) {
                    Text(stringResource(R.string.delete), color = Color(0xFFE07A5F))
                }
            }
            Button(
                onClick = { onSave(draftRule) },
                enabled = weekdayMask != WeekdayMask.EMPTY,
                modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
            ) {
                Text(stringResource(R.string.save_alarm), fontWeight = FontWeight.Bold)
            }
        }
    }
}
