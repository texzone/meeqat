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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.Undo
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.PrayerAlarmCalculator
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.DailyPrayerTimes
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.alarm.PendingRepeat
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
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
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
    onPreviewSound: (MeeqatSound, Boolean) -> Unit,
    bottomPadding: Dp,
    pendingRepeats: List<PendingRepeat>,
    onAcknowledge: (String) -> Unit,
    onUpdateNotification: (PrayerType, (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
    canUndoProfile: Boolean = false,
    onUndoProfile: () -> Unit = {},
) {
    val zone = settings.location.zoneId
    val timeFmt = remember(zone) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
    }
    var editingRule by remember { mutableStateOf<PrayerAlarmRule?>(null) }
    var notificationPrayer by rememberSaveable { mutableStateOf<PrayerType?>(null) }
    var options by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirmProfile by rememberSaveable { mutableStateOf<AlarmProfile?>(null) }
    val prayers = PrayerType.alarmOrder
    val profile = AlarmProfile.selected(alarmRules)
    val times = remember(alarmRules, settings, now.epochSecond / 60, pendingRepeats) {
        val cache = mutableMapOf<LocalDate, DailyPrayerTimes>()
        alarmRules.associate { rule ->
            val upcoming = PrayerAlarmCalculator.findNextOccurrence(rule.copy(enabled = true), settings, now, dayTimesCache = cache)
            rule.id to (pendingRepeats.firstOrNull { it.forRule(rule.id) }?.at ?: upcoming?.triggerAt)
        }
    }
    val next = alarmRules.filter { it.enabled && times[it.id] != null }.minByOrNull { times[it.id]!! }
    val nextText = when {
        !settings.alarmsMasterEnabled -> "Alarms paused · Notifications unchanged"
        next == null -> "Tap a time or bell to edit"
        else -> {
            val name = settings.customNameOrNull(next.prayer) ?: stringResource(next.prayer.labelRes)
            val at = times[next.id]!!
            val date = at.atZone(zone).toLocalDate()
            val day = if (date == now.atZone(zone).toLocalDate()) "" else date.format(DateTimeFormatter.ofPattern("EEE, MMM d")) + " · "
            "Next · $name · $day${timeFmt.format(at)}"
        }
    }
    LazyColumn(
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
                    modifier = Modifier.semantics { contentDescription = "All alarms" },
                )
            }
            Text(nextText, style = MeeqatTypography.labelLarge, color = ChampagneGold)
        }
        item {
            AlarmProfilePicker(profile, canUndoProfile, onUndoProfile) { selected ->
                if (profile == null && alarmRules.any { it.prayer.isObligatory }) confirmProfile = selected
                else onProfileChange(selected)
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ObsidianCard)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Custom profile", Modifier.weight(1f), style = MeeqatTypography.titleMedium, color = IvoryText)
                    Text("Notify", Modifier.width(62.dp), style = MeeqatTypography.labelMedium, color = MutedIvory, textAlign = TextAlign.Center)
                    Text("Alarm", Modifier.width(62.dp), style = MeeqatTypography.labelMedium, color = MutedIvory, textAlign = TextAlign.Center)
                }
                prayers.forEach { prayer ->
                    val name = settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes)
                    val rules = alarmRules.filter { it.prayer == prayer }
                    val cfg = settings.prayerNotifications[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
                    HorizontalDivider(color = SubtleBorder)
                    val rows = rules.ifEmpty { listOf(PrayerAlarmRule(prayer = prayer)) }
                    rows.forEachIndexed { index, rule ->
                        val pending = pendingRepeats.firstOrNull { it.forRule(rule.id) }
                        val title = if (index == 0) name else rule.label.ifBlank { "$name · ${index + 1}" }
                        val time = times[rule.id]?.let(timeFmt::format)
                        val timing = when {
                            prayer == PrayerType.QIYAM && rule.id == 0L -> "Last third of the night"
                            rule.id == 0L -> null
                            else -> PrayerAlarmCalculator.describeRuleShort(rule)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).clickable(
                                    role = Role.Button, onClickLabel = "Edit $title alarm",
                                ) { editingRule = rule }.padding(vertical = 10.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(title, style = MeeqatTypography.titleMedium, color = IvoryText)
                                Text(
                                    listOfNotNull(
                                        time ?: if (rule.id == 0L) "Add alarm" else "Select days",
                                        timing,
                                        if (rule.repeatMinutes > 0) "Every ${rule.repeatMinutes} min" else null,
                                    ).joinToString(" · "),
                                    style = MeeqatTypography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = if (rule.enabled && settings.alarmsMasterEnabled) ChampagneGold else MutedIvory,
                                )
                            }
                            if (index == 0 && prayer != PrayerType.QIYAM) {
                                IconButton(onClick = { notificationPrayer = prayer }, modifier = Modifier.width(62.dp)) {
                                    val state = when {
                                        cfg.athanAlertEnabled -> "on"
                                        cfg.reminderEnabled -> "early reminder only"
                                        else -> "off"
                                    }
                                    Icon(
                                        when {
                                            cfg.athanAlertEnabled -> Icons.Rounded.NotificationsActive
                                            cfg.reminderEnabled -> Icons.Rounded.Notifications
                                            else -> Icons.Rounded.NotificationsOff
                                        },
                                        "$name notification, $state",
                                        tint = if (cfg.athanAlertEnabled || cfg.reminderEnabled) ChampagneGold else MutedIvory,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                            Box(Modifier.width(62.dp), contentAlignment = Alignment.Center) {
                                Switch(
                                    checked = rule.enabled,
                                    enabled = settings.alarmsMasterEnabled,
                                    onCheckedChange = { onToggleRule(rule, it) },
                                    modifier = Modifier.semantics { contentDescription = "$title alarm" },
                                )
                            }
                        }
                        if (pending != null) {
                            TextButton(onClick = { onAcknowledge(pending.key) }) { Text("Acknowledge alarm") }
                        }
                    }
                    pendingRepeats.firstOrNull { it.forNotification(prayer) }?.let { pending ->
                        TextButton(onClick = { onAcknowledge(pending.key) }) {
                            Text("Acknowledge notification · ${timeFmt.format(pending.at)}")
                        }
                    }
                }
            }
        }
        item {
            SettingLink("Sounds & options", "Alarm and notification defaults", Icons.Rounded.Tune) { options = true }
        }
    }

    confirmProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmProfile = null },
            containerColor = ObsidianCard,
            title = { Text("Replace custom profile?", style = MeeqatTypography.headlineSerif) },
            text = {
                Text("The ${target.title} profile will replace the first alarm time for each of the five prayers. Sunrise, Qiyam and extra alarms will stay unchanged.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmProfile = null
                    onProfileChange(target)
                }) { Text("Use ${target.title}") }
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
                            editingRule = PrayerAlarmRule(prayer = prayer, enabled = true, value = 0)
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
                Text("Default sounds", style = MeeqatTypography.headlineSerif, color = IvoryText)
                DefaultSounds(settings, onUpdateSettings, onPreviewSound)
                Text("Tap a prayer time or bell to choose a different sound for that prayer.",
                    style = MeeqatTypography.bodyMedium, color = MutedIvory)
                HorizontalDivider(color = SubtleBorder)
                ChoiceSetting("End of Isha", settings.ishaWindowEndMode, IshaWindowEndMode.entries,
                    { stringResource(it.labelRes) }, onIshaEndChange)
                OutlinedButton(onClick = onTestAlarm5s, modifier = Modifier.fillMaxWidth()) {
                    Text("Test alarm · 5 s")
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
                PrayerNotificationControls(settings, cfg, onPreviewSound) { change -> onUpdateNotification(prayer, change) }
                Button(onClick = { notificationPrayer = null }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.done))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editingRule?.let { draft ->
        val canDelete = draft.id != 0L && (alarmRules.count { it.prayer == draft.prayer } > 1 || !draft.prayer.isObligatory)
        AlarmRuleEditorSheet(
            initial = draft,
            settings = settings,
            now = now,
            onPreviewSound = onPreviewSound,
            onSave = { updated ->
                onSaveRule(updated)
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
            Text("Alarm profiles", Modifier.weight(1f), style = MeeqatTypography.titleMedium, color = IvoryText)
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
                val amount = if (profile == AlarmProfile.PUNCTUAL) "+15 min" else "${profile.value}%"
                val button = modifier.clip(RoundedCornerShape(13.dp))
                    .background(if (active) ChampagneGold else ObsidianElevated)
                    .selectable(active, role = Role.RadioButton) {
                        if (!active) onSelect(profile)
                    }
                    .heightIn(min = 48.dp)
                if (stacked) {
                    Row(
                        button.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(profile.title, style = MeeqatTypography.labelLarge, color = color)
                        Text(amount, style = MeeqatTypography.labelMedium, color = color)
                    }
                } else {
                    Column(
                        button.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(profile.title, style = MeeqatTypography.labelLarge, color = color)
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
            AlarmProfile.PUNCTUAL -> "15 minutes after each prayer starts."
            AlarmProfile.BALANCED -> "Halfway through each prayer window."
            AlarmProfile.DELAYED -> "When 80% of each prayer window has passed."
            null -> "Custom times. Tap a time below to edit it."
        }
        Text(description, style = MeeqatTypography.labelMedium, color = MutedIvory)
    }
}

private enum class TimingChoice(val title: String, val profile: AlarmProfile? = null) {
    START("At prayer start"),
    PUNCTUAL("Punctual · 15 min after start", AlarmProfile.PUNCTUAL),
    BALANCED("Balanced · 50% elapsed", AlarmProfile.BALANCED),
    DELAYED("Delayed · 80% elapsed", AlarmProfile.DELAYED),
    CUSTOM("Custom time"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmRuleEditorSheet(
    initial: PrayerAlarmRule,
    settings: AppSettings,
    now: Instant,
    onPreviewSound: (MeeqatSound, Boolean) -> Unit,
    onSave: (PrayerAlarmRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val zone = settings.location.zoneId
    val today = now.atZone(zone).toLocalDate()
    val qiyam = initial.prayer == PrayerType.QIYAM
    // The night ending at today's Fajr belongs to yesterday's prayer calculation.
    val firstDate = if (qiyam) today.minusDays(1) else today
    val todayTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate, settings) }
    val tomorrowTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate.plusDays(1), settings) }
    val dayAfterTimes = remember(firstDate, settings) { PrayerCalculationEngine.calculateDay(firstDate.plusDays(2), settings) }
    val timeFmt = remember(zone) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
    }

    var enabled by rememberSaveable { mutableStateOf(initial.enabled || initial.id == 0L) }
    var details by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var repeatMinutes by rememberSaveable { mutableIntStateOf(initial.repeatMinutes) }
    var mode by rememberSaveable { mutableStateOf(initial.timingMode) }
    var value by rememberSaveable { mutableIntStateOf(initial.value) }
    var weekdayMask by rememberSaveable { mutableIntStateOf(initial.weekdayMask) }
    var sound by rememberSaveable { mutableStateOf(initial.sound) }
    var vibrate by rememberSaveable { mutableStateOf(initial.vibrate) }
    var crescendo by rememberSaveable { mutableStateOf(initial.crescendo) }
    var snoozeMinutes by rememberSaveable { mutableIntStateOf(initial.snoozeMinutes) }
    var label by rememberSaveable { mutableStateOf(initial.label) }

    val draftRule = PrayerAlarmRule(
        id = initial.id,
        prayer = initial.prayer,
        enabled = enabled,
        timingMode = mode,
        value = value,
        weekdayMask = weekdayMask,
        sound = sound,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        repeatMinutes = repeatMinutes,
        label = label,
    )
    val todayPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, todayTimes, tomorrowTimes, settings.ishaWindowEndMode, zone)
    val tomorrowPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, tomorrowTimes, dayAfterTimes, settings.ishaWindowEndMode, zone)
    val prayerLabel = settings.customNameOrNull(initial.prayer) ?: stringResource(initial.prayer.labelRes)
    fun dayLabel(date: LocalDate) = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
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
                    text = "$prayerLabel alarm",
                    modifier = Modifier.weight(1f),
                    style = MeeqatTypography.headlineSerif,
                    color = IvoryText,
                )
                Switch(checked = enabled, onCheckedChange = { enabled = it },
                    modifier = Modifier.semantics { contentDescription = "Enable alarm" })
            }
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
                val startName = if (qiyam) "Last third" else "Start"
                val endName = when (initial.prayer) {
                    PrayerType.FAJR -> "Sunrise"
                    PrayerType.QIYAM -> "Fajr"
                    else -> "End"
                }
                Text(
                    "$startName ${timeFmt.format(todayPreview.windowStart)} · $endName ${timeFmt.format(todayPreview.windowEnd)}",
                    style = MeeqatTypography.labelMedium, color = MutedIvory,
                )
                if (todayPreview.wasClampedToStart) {
                    Text("Short window. The alarm rings at the start.", style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
            }

            if (!qiyam) {
                val timing = when {
                    custom -> TimingChoice.CUSTOM
                    mode == AlarmTimingMode.OFFSET_FROM_START && value == 0 -> TimingChoice.START
                    else -> TimingChoice.entries.firstOrNull { it.profile?.matches(draftRule) == true } ?: TimingChoice.CUSTOM
                }
                ChoiceSetting("Alarm time", timing, TimingChoice.entries, { it.title }) { choice ->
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
                ChoiceSetting("Measure from", mode, AlarmTimingMode.entries, { item ->
                    when (item) {
                        AlarmTimingMode.MINUTES_BEFORE_END -> when {
                            fajr -> "Before sunrise"
                            qiyam -> "Before Fajr"
                            else -> "Before the end"
                        }
                        AlarmTimingMode.PERCENT_ELAPSED -> "Percentage of prayer window"
                        AlarmTimingMode.OFFSET_FROM_START -> if (qiyam) "Qiyam start" else "Prayer start"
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
                val amount = if (mode == AlarmTimingMode.PERCENT_ELAPSED) "$value%" else "$value min"
                NumberStepper(amount, value, range) { step -> value = (value + step).coerceIn(range) }
                Slider(
                    value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
                    onValueChange = { value = it.roundToInt() },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                )
                Text(
                    PrayerAlarmCalculator.describeRuleShort(draftRule),
                    style = MeeqatTypography.bodyMedium, color = ChampagneGold,
                )
            }
            SoundPicker(settings, alarm = true, selected = sound, allowDefault = true, preview = onPreviewSound) { selected, _ ->
                sound = selected
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RepeatControls("Repeat alarm", repeatMinutes) { repeatMinutes = it }
                if (repeatMinutes > 0 && todayPreview.triggerAt.plusSeconds(repeatMinutes * 60L) >= todayPreview.windowEnd) {
                    Text("The window ends before the first repeat.", style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
                HorizontalDivider(color = SubtleBorder)
                Text("Alarm days", style = MeeqatTypography.labelMedium, color = IvoryText)
                if (weekdayMask == WeekdayMask.EMPTY) {
                    Text("Select at least one day.", style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
                val dayLabels = listOf("S", "M", "T", "W", "T", "F", "S")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayLabels.forEachIndexed { idx, sym ->
                        val on = WeekdayMask.isEnabledIndex(weekdayMask, idx)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) ChampagneGold else ObsidianElevated)
                                .border(1.dp, if (on) ChampagneGold else SubtleBorder, RoundedCornerShape(10.dp))
                                .clickable { weekdayMask = WeekdayMask.toggleIndex(weekdayMask, idx) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(sym, style = MeeqatTypography.labelLarge, color = if (on) ObsidianDeep else IvoryText)
                        }
                    }
                }
            }

            TextButton(onClick = { details = !details }) {
                Text(if (details) "Hide options" else "More options")
            }
            if (details) {
                ToggleSetting("Vibrate", vibrate) { vibrate = it }
                ToggleSetting("Gradually raise volume", crescendo) { crescendo = it }
                Column {
                    Text("Snooze duration", style = MeeqatTypography.bodyMedium, color = IvoryText)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { mins ->
                            FilterChip(
                                selected = snoozeMinutes == mins,
                                onClick = { snoozeMinutes = mins },
                                label = { Text("${mins}m", style = MeeqatTypography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Optional label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    onClick = {
                        val zdt = todayPreview.triggerAt.atZone(zone)
                        val clockIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                            putExtra(AlarmClock.EXTRA_HOUR, zdt.hour)
                            putExtra(AlarmClock.EXTRA_MINUTES, zdt.minute)
                            putExtra(AlarmClock.EXTRA_MESSAGE, "$prayerLabel · ${PrayerAlarmCalculator.describeRuleShort(draftRule)}")
                        }
                        runCatching { context.startActivity(clockIntent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MutedIvory, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy once to Clock", color = MutedIvory, style = MeeqatTypography.labelSmall)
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
                Text("Save alarm", fontWeight = FontWeight.Bold)
            }
        }
    }
}
