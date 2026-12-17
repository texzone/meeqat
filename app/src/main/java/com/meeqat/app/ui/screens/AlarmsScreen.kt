package com.meeqat.app.ui.screens

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.PrayerAlarmCalculator
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AlarmsScreen(
    settings: AppSettings,
    alarmRules: List<PrayerAlarmRule>,
    now: Instant,
    onMasterToggle: (Boolean) -> Unit,
    onIshaEndChange: (IshaWindowEndMode) -> Unit,
    onToggleRule: (PrayerAlarmRule, Boolean) -> Unit,
    onSaveRule: (PrayerAlarmRule) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onTestAlarm5s: () -> Unit,
    onPreviewSound: (MeeqatSound) -> Unit,
    bottomPadding: Dp,
) {
    val zone = settings.location.zoneId
    val timeFmt = remember(zone) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
    }
    val dateFmt = remember(zone) {
        DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()).withZone(zone)
    }

    val upcomingAll = remember(alarmRules, settings, now.epochSecond / 30L) {
        PrayerAlarmCalculator.findNextOccurrences(alarmRules, settings, now)
    }
    val nextAlarm = upcomingAll.firstOrNull()
    var editingRule by remember { mutableStateOf<PrayerAlarmRule?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = bottomPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(stringResource(R.string.prayer_alarms_title), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
                    Text(
                        text = "Auto-updating native Android Alarm Clock",
                        style = MeeqatTypography.labelSmall,
                        color = ChampagneGold,
                    )
                }
                Switch(
                    checked = settings.alarmsMasterEnabled,
                    onCheckedChange = onMasterToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianDeep,
                        checkedTrackColor = ChampagneGold,
                    ),
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ChampagneGold.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Text("NEXT SCHEDULED ALARM", style = MeeqatTypography.labelSmall, color = ChampagneGold, letterSpacing = 1.sp)
                }
                if (nextAlarm != null) {
                    val remMin = Duration.between(now, nextAlarm.triggerAt).toMinutes().coerceAtLeast(0L)
                    val remStr = if (remMin >= 60) "${remMin / 60}h ${remMin % 60}m" else "${remMin}m"
                    val pName = settings.customNameOrNull(nextAlarm.rule.prayer) ?: stringResource(nextAlarm.rule.prayer.labelRes)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = timeFmt.format(nextAlarm.triggerAt),
                                style = MeeqatTypography.tabularHero,
                                color = IvoryText,
                            )
                            Text(
                                text = "$pName · ${PrayerAlarmCalculator.describeRuleShort(nextAlarm.rule)} · ${dateFmt.format(nextAlarm.triggerAt)}",
                                style = MeeqatTypography.bodyMedium,
                                color = MutedIvory,
                            )
                        }
                        Text(
                            text = "in $remStr",
                            style = MeeqatTypography.tabularTime,
                            color = ChampagneGold,
                        )
                    }
                } else {
                    Text(
                        text = if (settings.alarmsMasterEnabled) "Toggle any prayer alarm below to arm daily auto-updating alarms." else "All prayer alarms paused.",
                        style = MeeqatTypography.bodyMedium,
                        color = MutedIvory,
                    )
                }

                HorizontalDivider(color = SubtleBorder)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Isha Window End Definition", style = MeeqatTypography.labelMedium, color = IvoryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IshaWindowEndMode.entries.forEach { mode ->
                            val selected = settings.ishaWindowEndMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onIshaEndChange(mode) },
                                label = { Text(stringResource(mode.labelRes), style = MeeqatTypography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ChampagneGold,
                                    selectedLabelColor = ObsidianDeep,
                                ),
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onTestAlarm5s,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Native Alarm (5s · Lock Screen)", color = IvoryText, style = MeeqatTypography.labelLarge)
                }
            }
        }

        val prayersOrdered = listOf(PrayerType.FAJR, PrayerType.DHUHR, PrayerType.ASR, PrayerType.MAGHRIB, PrayerType.ISHA, PrayerType.SUNRISE)
        items(prayersOrdered, key = { it.storageKey }) { prayer ->
            val rulesForPrayer = alarmRules.filter { it.prayer == prayer }
            val pName = settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ObsidianCard)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(pName, style = MeeqatTypography.headlineSerif, fontSize = 24.sp, color = IvoryText)
                        Text(prayer.arabicName, style = MeeqatTypography.arabicCalligraphy, fontSize = 15.sp, color = ChampagneGold.copy(alpha = 0.75f))
                    }
                    TextButton(
                        onClick = {
                            editingRule = PrayerAlarmRule(
                                id = 0L,
                                prayer = prayer,
                                enabled = true,
                                timingMode = AlarmTimingMode.PERCENT_ELAPSED,
                                value = 70,
                                weekdayMask = WeekdayMask.ALL,
                                sound = settings.selectedSound,
                            )
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.add_alarm), color = ChampagneGold, style = MeeqatTypography.labelLarge)
                    }
                }

                if (rulesForPrayer.isEmpty()) {
                    Text(
                        text = "No alarms yet — tap + Add alarm for pre-end, % elapsed, or Suhoor/offset rules.",
                        style = MeeqatTypography.labelSmall,
                        color = MutedIvory.copy(alpha = 0.7f),
                    )
                } else {
                    rulesForPrayer.forEachIndexed { idx, rule ->
                        if (idx > 0) HorizontalDivider(color = SubtleBorder)
                        val occ = upcomingAll.firstOrNull { it.rule.id == rule.id }
                            ?: PrayerAlarmCalculator.findNextOccurrence(rule.copy(enabled = true), settings, now)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { editingRule = rule }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = occ?.let { timeFmt.format(it.triggerAt) } ?: "--:--",
                                        style = MeeqatTypography.tabularTime.copy(fontSize = 20.sp),
                                        color = if (rule.enabled && settings.alarmsMasterEnabled) IvoryText else MutedIvory.copy(alpha = 0.55f),
                                    )
                                    Text(
                                        text = PrayerAlarmCalculator.describeRuleShort(rule),
                                        style = MeeqatTypography.labelMedium,
                                        color = ChampagneGold,
                                    )
                                }
                                if (rule.label.isNotBlank()) {
                                    Text(rule.label, style = MeeqatTypography.labelSmall, color = MutedIvory)
                                }
                                if (occ != null) {
                                    Text(
                                        text = "Next: ${dateFmt.format(occ.triggerAt)} · Window ${timeFmt.format(occ.windowStart)}–${timeFmt.format(occ.windowEnd)}",
                                        style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MutedIvory.copy(alpha = 0.7f),
                                    )
                                    if (occ.wasClampedToStart) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFF0B45B), modifier = Modifier.size(12.dp))
                                            Text("Clamped to prayer start (short window)", style = MeeqatTypography.labelSmall, color = Color(0xFFF0B45B))
                                        }
                                    }
                                }
                            }
                            if (rulesForPrayer.size > 1 || prayer == PrayerType.SUNRISE) {
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MutedIvory.copy(alpha = 0.65f))
                                }
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleRule(rule, it) },
                                enabled = settings.alarmsMasterEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianDeep,
                                    checkedTrackColor = ChampagneGold,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    editingRule?.let { draft ->
        val canDelete = draft.id != 0L && (alarmRules.count { it.prayer == draft.prayer } > 1 || draft.prayer == PrayerType.SUNRISE)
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmRuleEditorSheet(
    initial: PrayerAlarmRule,
    settings: AppSettings,
    now: Instant,
    onPreviewSound: (MeeqatSound) -> Unit,
    onSave: (PrayerAlarmRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val zone = settings.location.zoneId
    val today = remember(now, zone) { now.atZone(zone).toLocalDate() }
    val todayTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today, settings) }
    val tomorrowTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today.plusDays(1), settings) }
    val dayAfterTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today.plusDays(2), settings) }
    val timeFmt = remember(zone) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
    }

    var mode by remember { mutableStateOf(initial.timingMode) }
    var value by remember { mutableIntStateOf(initial.value) }
    var weekdayMask by remember { mutableIntStateOf(initial.weekdayMask) }
    var sound by remember { mutableStateOf(initial.sound) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var crescendo by remember { mutableStateOf(initial.crescendo) }
    var snoozeMinutes by remember { mutableIntStateOf(initial.snoozeMinutes) }
    var label by remember { mutableStateOf(initial.label) }

    val draftRule = PrayerAlarmRule(
        id = initial.id,
        prayer = initial.prayer,
        enabled = true,
        timingMode = mode,
        value = value,
        weekdayMask = weekdayMask,
        sound = sound,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        label = label,
    )
    val todayPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, todayTimes, tomorrowTimes, settings.ishaWindowEndMode, zone)
    val tomorrowPreview = PrayerAlarmCalculator.evaluateForDay(draftRule, tomorrowTimes, dayAfterTimes, settings.ishaWindowEndMode, zone)
    val prayerLabel = settings.customNameOrNull(initial.prayer) ?: stringResource(initial.prayer.labelRes)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (initial.id == 0L) "New $prayerLabel Alarm" else "Edit $prayerLabel Alarm",
                style = MeeqatTypography.headlineSerif,
                fontSize = 28.sp,
                color = IvoryText,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AlarmTimingMode.entries.forEach { m ->
                    val selected = mode == m
                    FilterChip(
                        selected = selected,
                        onClick = {
                            mode = m
                            value = when (m) {
                                AlarmTimingMode.MINUTES_BEFORE_END -> value.coerceIn(5, 180)
                                AlarmTimingMode.PERCENT_ELAPSED -> if (value in 1..99) value else 70
                                AlarmTimingMode.OFFSET_FROM_START -> value.coerceIn(-120, 120)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(m.labelRes), style = MeeqatTypography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChampagneGold,
                            selectedLabelColor = ObsidianDeep,
                        ),
                    )
                }
            }

            // Live RTL-aware Visual Prayer-Window Timeline (Start ──◆── End)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ChampagneGold.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("TODAY", style = MeeqatTypography.labelSmall, color = MutedIvory)
                        Text(timeFmt.format(todayPreview.triggerAt), style = MeeqatTypography.tabularHero.copy(fontSize = 26.sp), color = ChampagneGold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("TOMORROW", style = MeeqatTypography.labelSmall, color = MutedIvory)
                        Text(timeFmt.format(tomorrowPreview.triggerAt), style = MeeqatTypography.tabularTime.copy(fontSize = 18.sp), color = IvoryText)
                    }
                }

                Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                    val cy = size.height / 2f
                    val trackW = size.width
                    fun posX(frac: Float): Float {
                        val f = frac.coerceIn(0f, 1f)
                        return if (isRtl) trackW * (1f - f) else trackW * f
                    }
                    val startX = posX(0f)
                    val endX = posX(1f)
                    val mx = posX(todayPreview.windowFraction).coerceIn(8f, trackW - 8f)
                    drawLine(IvoryText.copy(alpha = 0.2f), Offset(startX, cy), Offset(endX, cy), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(ChampagneGold.copy(alpha = 0.65f), Offset(startX, cy), Offset(mx, cy), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(ObsidianDeep, radius = 8.dp.toPx(), center = Offset(mx, cy))
                    drawCircle(ChampagneGold, radius = 6.dp.toPx(), center = Offset(mx, cy))
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Start ${timeFmt.format(todayPreview.windowStart)}", style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MutedIvory)
                    Text(PrayerAlarmCalculator.describeRuleShort(draftRule), style = MeeqatTypography.labelSmall, color = ChampagneGold)
                    Text("End ${timeFmt.format(todayPreview.windowEnd)}", style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MutedIvory)
                }

                if (todayPreview.wasClampedToStart) {
                    Text(
                        text = "Offset exceeds window length today — safely clamped to prayer start.",
                        style = MeeqatTypography.labelSmall,
                        color = Color(0xFFF0B45B),
                    )
                }
            }

            // Quick Presets + Precision ±1 Stepper + Slider
            val range = when (mode) {
                AlarmTimingMode.MINUTES_BEFORE_END -> 1..180
                AlarmTimingMode.PERCENT_ELAPSED -> 1..99
                AlarmTimingMode.OFFSET_FROM_START -> -180..180
            }
            val presets = when (mode) {
                AlarmTimingMode.MINUTES_BEFORE_END -> listOf(10 to "10m", 15 to "15m", 20 to "20m", 30 to "30m")
                AlarmTimingMode.PERCENT_ELAPSED -> listOf(50 to "50%", 70 to "70%", 80 to "80%", 90 to "90%")
                AlarmTimingMode.OFFSET_FROM_START -> listOf(-30 to "-30m", -15 to "-15m", 0 to "Start", 15 to "+15m")
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { (presetVal, presetLbl) ->
                            FilterChip(
                                selected = value == presetVal,
                                onClick = { value = presetVal },
                                label = { Text(presetLbl, style = MeeqatTypography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { value = (value - 1).coerceIn(range) }) {
                            Text("−1", color = ChampagneGold, style = MeeqatTypography.labelLarge)
                        }
                        TextButton(onClick = { value = (value + 1).coerceIn(range) }) {
                            Text("+1", color = ChampagneGold, style = MeeqatTypography.labelLarge)
                        }
                    }
                }
                Slider(
                    value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
                    onValueChange = { value = it.roundToInt() },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = ChampagneGold,
                        activeTrackColor = ChampagneGold,
                    ),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Repeat Days", style = MeeqatTypography.labelMedium, color = IvoryText)
                val dayLabels = listOf("S", "M", "T", "W", "T", "F", "S")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayLabels.forEachIndexed { idx, sym ->
                        val on = WeekdayMask.isEnabledIndex(weekdayMask, idx)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Alarm Sound", style = MeeqatTypography.labelMedium, color = IvoryText)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MeeqatSound.entries.forEach { s ->
                        FilterChip(
                            selected = sound == s,
                            onClick = {
                                sound = s
                                onPreviewSound(s)
                            },
                            label = { Text(stringResource(s.labelRes), style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ChampagneGold,
                                selectedLabelColor = ObsidianDeep,
                            ),
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Vibrate", style = MeeqatTypography.bodyMedium, color = IvoryText)
                Switch(checked = vibrate, onCheckedChange = { vibrate = it }, colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Gradual Volume (Crescendo)", style = MeeqatTypography.bodyMedium, color = IvoryText)
                Switch(checked = crescendo, onCheckedChange = { crescendo = it }, colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Snooze Duration: $snoozeMinutes min", style = MeeqatTypography.bodyMedium, color = IvoryText)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                label = { Text("Optional label (e.g. Suhoor, Final reminder)") },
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
                Text("Copy once to System Clock (does not auto-update)", color = MutedIvory, style = MeeqatTypography.labelSmall)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                ) {
                    Text("Save Auto-Updating Alarm", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
