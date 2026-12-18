package com.meeqat.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.domain.alarm.PrayerAlarmCalculator
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.HijriCalendarEngine
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.components.HijriCalendarBottomSheet
import com.meeqat.app.ui.components.LivingSkyHeroCard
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

data class PrayerRowHighlight(
    val isActive: Boolean,
    val isPast: Boolean,
)

object TodayHighlightLogic {
    /**
     * Computes row highlight state cleanly, handling 00:00 -> Fajr (when yesterday's Isha is still active
     * in the Hero, so NONE of today's 6 prayers are past or currently active yet).
     */
    fun computeRowState(
        prayer: PrayerType,
        selectedDayOffset: Int,
        activeCurrentPrayer: PrayerType,
        isPostMidnightBeforeFajr: Boolean,
    ): PrayerRowHighlight {
        if (selectedDayOffset != 0 || isPostMidnightBeforeFajr) {
            return PrayerRowHighlight(isActive = false, isPast = false)
        }
        return PrayerRowHighlight(
            isActive = prayer == activeCurrentPrayer,
            isPast = prayer.index < activeCurrentPrayer.index,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    settings: AppSettings,
    alarmRules: List<PrayerAlarmRule>,
    now: Instant,
    compassReading: CompassReading,
    isAthanPlaying: Boolean,
    onStopAthan: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlarms: () -> Unit,
    onUpdateHijri: (HijriCalendarMode?, Int?) -> Unit,
    onTogglePrayerSound: (PrayerType, Boolean) -> Unit,
    onTogglePrayerAlert: (PrayerType, Boolean) -> Unit,
    onUndoAutoMethod: () -> Unit,
    onAcknowledgeAutoMethod: () -> Unit,
    bottomPadding: Dp,
) {
    val zone = settings.location.zoneId
    val today = remember(now, zone) { now.atZone(zone).toLocalDate() }
    var selectedDayOffset by remember { mutableIntStateOf(0) }
    var showHijriSheet by remember { mutableStateOf(false) }

    val selectedDate = today.plusDays(selectedDayOffset.toLong())
    val yesterdayTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today.minusDays(1), settings) }
    val todayTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today, settings) }
    val tomorrowTimes = remember(today, settings) { PrayerCalculationEngine.calculateDay(today.plusDays(1), settings) }
    val browsedTimes = remember(selectedDate, settings) {
        if (selectedDayOffset == 0) todayTimes else PrayerCalculationEngine.calculateDay(selectedDate, settings)
    }

    val active = remember(now, yesterdayTimes, todayTimes, tomorrowTimes) {
        PrayerCalculationEngine.resolveActivePrayer(now, yesterdayTimes, todayTimes, tomorrowTimes)
    }
    val isPostMidnightBeforeFajr = now.isBefore(todayTimes.fajr)

    // Evaluate active window alarms against the TRUE active window (yesterday->today if 00:00..Fajr) & WeekdayMask
    val activeWindowAlarms = remember(
        active.currentPrayer,
        isPostMidnightBeforeFajr,
        alarmRules,
        yesterdayTimes,
        todayTimes,
        tomorrowTimes,
        settings.ishaWindowEndMode,
        settings.alarmsMasterEnabled,
    ) {
        if (!settings.alarmsMasterEnabled) {
            emptyList()
        } else {
            val windowDay = if (isPostMidnightBeforeFajr) yesterdayTimes else todayTimes
            val windowNextDay = if (isPostMidnightBeforeFajr) todayTimes else tomorrowTimes
            alarmRules
                .filter { it.enabled && it.prayer == active.currentPrayer }
                .map { rule ->
                    PrayerAlarmCalculator.evaluateForDay(
                        rule = rule,
                        dayTimes = windowDay,
                        nextDayTimes = windowNextDay,
                        ishaEndMode = settings.ishaWindowEndMode,
                        zoneId = zone,
                    )
                }
                .filter { occ -> WeekdayMask.isEnabled(occ.rule.weekdayMask, occ.ringLocalDate.dayOfWeek) }
        }
    }

    val timeFmt = remember(zone) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
    }
    val shortDayFmt = remember { DateTimeFormatter.ofPattern("EEE", Locale.getDefault()) }

    val remSec = Duration.between(now, active.nextPrayerStart).seconds.coerceAtLeast(0L)
    val h = remSec / 3600
    val m = (remSec % 3600) / 60
    val s = remSec % 60
    val countdownText = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)

    val activePrayerLabel = settings.customNameOrNull(active.currentPrayer) ?: stringResource(active.currentPrayer.labelRes)
    val nextPrayerLabel = settings.customNameOrNull(active.nextPrayer) ?: stringResource(active.nextPrayer.labelRes)

    val hijriText = remember(selectedDate, settings.hijri) {
        HijriCalendarEngine.formatHijri(selectedDate, settings.hijri)
    }
    val gregorianShort = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = bottomPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(com.meeqat.app.R.string.app_name),
                            style = MeeqatTypography.headlineSerif,
                            color = IvoryText,
                            fontSize = 28.sp,
                        )
                        Text(
                            text = "ميقات",
                            style = MeeqatTypography.arabicCalligraphy,
                            color = ChampagneGold.copy(alpha = 0.85f),
                            fontSize = 18.sp,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenLocation)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = "Location",
                            tint = ChampagneGold,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${settings.location.name} · ${stringResource(settings.calculationMethod.labelRes).substringBefore('(').trim()}",
                            style = MeeqatTypography.labelSmall,
                            color = MutedIvory,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isAthanPlaying) {
                        IconButton(
                            onClick = onStopAthan,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ChampagneGold.copy(alpha = 0.2f)),
                        ) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = "Stop Audio", tint = ChampagneGold)
                        }
                    }
                    Box {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ObsidianCard)
                                .border(1.dp, SubtleBorder, CircleShape),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = IvoryText)
                        }
                        if (!settings.availableUpdateTag.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(ChampagneGold),
                            )
                        }
                    }
                }
            }
        }

        settings.pendingMethodBanner?.let { banner ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianElevated)
                        .border(1.dp, ChampagneGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column {
                        Text(
                            text = "Calculation Method Updated (${banner.countryCode})",
                            style = MeeqatTypography.labelLarge,
                            color = ChampagneGold,
                        )
                        Text(
                            text = "${stringResource(banner.oldMethod.labelRes)} → ${stringResource(banner.newMethod.labelRes)}",
                            style = MeeqatTypography.labelSmall,
                            color = MutedIvory,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onUndoAutoMethod) {
                            Text(stringResource(com.meeqat.app.R.string.undo), color = IvoryText)
                        }
                        TextButton(onClick = onAcknowledgeAutoMethod) {
                            Text(stringResource(com.meeqat.app.R.string.ok), color = ChampagneGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            LivingSkyHeroCard(
                active = active,
                activePrayerLabel = activePrayerLabel,
                nextPrayerLabel = nextPrayerLabel,
                countdownText = countdownText,
                hijriDateText = hijriText,
                gregorianDateText = gregorianShort,
                activeWindowAlarms = activeWindowAlarms,
                zoneId = zone,
                dynamicSky = settings.dynamicSkyTheme,
                tiltRollDeg = compassReading.rollDegrees,
                tiltPitchDeg = compassReading.pitchDegrees,
                onHijriPillClick = { showHijriSheet = true },
                onAlarmBarClick = onOpenAlarms,
            )
        }

        item {
            val offsets = remember { (-1..5).toList() }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(offsets) { offset ->
                    val d = today.plusDays(offset.toLong())
                    val selected = offset == selectedDayOffset
                    Column(
                        modifier = Modifier
                            .width(58.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) ChampagneGold else ObsidianCard)
                            .border(
                                1.dp,
                                if (selected) ChampagneGold else SubtleBorder,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { selectedDayOffset = offset }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (offset == 0) stringResource(com.meeqat.app.R.string.today) else d.format(shortDayFmt),
                            style = MeeqatTypography.labelSmall,
                            color = if (selected) ObsidianDeep else MutedIvory,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = d.dayOfMonth.toString(),
                            style = MeeqatTypography.tabularTime,
                            color = if (selected) ObsidianDeep else IvoryText,
                        )
                    }
                }
            }
        }

        items(PrayerType.dailyPrayers, key = { it.storageKey }) { prayer ->
            val highlight = TodayHighlightLogic.computeRowState(
                prayer = prayer,
                selectedDayOffset = selectedDayOffset,
                activeCurrentPrayer = active.currentPrayer,
                isPostMidnightBeforeFajr = isPostMidnightBeforeFajr,
            )
            val pLabel = settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes)
            val pTimeStr = timeFmt.format(browsedTimes.timeFor(prayer))
            val notifCfg = settings.prayerNotifications[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
            val activeAlarmsForPrayer = alarmRules.filter { it.enabled && it.prayer == prayer }

            PrayerCardRow(
                prayer = prayer,
                label = pLabel,
                timeText = pTimeStr,
                isActive = highlight.isActive,
                isPast = highlight.isPast,
                progress = if (highlight.isActive) active.progress else 0f,
                notifConfig = notifCfg,
                activeAlarmCount = if (settings.alarmsMasterEnabled) activeAlarmsForPrayer.size else 0,
                firstAlarmSummary = activeAlarmsForPrayer.firstOrNull()?.let { PrayerAlarmCalculator.describeRuleShort(it) },
                onToggleSound = { onTogglePrayerSound(prayer, !notifCfg.athanAlertEnabled || !notifCfg.athanSoundEnabled) },
                onToggleAlert = { onTogglePrayerAlert(prayer, !notifCfg.athanAlertEnabled) },
                onClickAlarms = onOpenAlarms,
            )
        }

        item {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianCard)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("ISLAMIC MIDNIGHT", style = MeeqatTypography.labelSmall, color = MutedIvory)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = timeFmt.format(browsedTimes.middleOfTheNight),
                        style = MeeqatTypography.tabularTime,
                        color = IvoryText,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("LAST THIRD · QIYAM", style = MeeqatTypography.labelSmall, color = ChampagneGold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = timeFmt.format(browsedTimes.lastThirdOfTheNight),
                        style = MeeqatTypography.tabularTime,
                        color = ChampagneGold,
                    )
                }
            }
        }
    }

    if (showHijriSheet) {
        HijriCalendarBottomSheet(
            referenceDate = selectedDate,
            config = settings.hijri,
            onSelectMode = { onUpdateHijri(it, null) },
            onAdjustOffset = { onUpdateHijri(null, it) },
            onDismiss = { showHijriSheet = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrayerCardRow(
    prayer: PrayerType,
    label: String,
    timeText: String,
    isActive: Boolean,
    isPast: Boolean,
    progress: Float,
    notifConfig: PerPrayerNotificationConfig,
    activeAlarmCount: Int,
    firstAlarmSummary: String?,
    onToggleSound: () -> Unit,
    onToggleAlert: () -> Unit,
    onClickAlarms: () -> Unit,
) {
    val containerColor = if (isActive) ObsidianElevated else ObsidianCard
    val borderColor = if (isActive) ChampagneGold.copy(alpha = 0.65f) else SubtleBorder
    val titleColor = when {
        isActive -> ChampagneGold
        isPast -> MutedIvory.copy(alpha = 0.58f)
        else -> IvoryText
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .border(if (isActive) 1.4.dp else 1.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable(onClick = onClickAlarms)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 300.dp * LocalDensity.current.fontScale
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = label,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            style = if (isActive) MeeqatTypography.headlineSerif else MeeqatTypography.titleMedium,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (label != prayer.arabicName) Text(
                            text = prayer.arabicName,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            style = MeeqatTypography.arabicCalligraphy,
                            fontSize = 15.sp,
                            color = titleColor.copy(alpha = 0.7f),
                        )
                    }
                    if (compact) Text(timeText, style = MeeqatTypography.tabularTime, color = titleColor)
                    if (activeAlarmCount > 0 && firstAlarmSummary != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = if (activeAlarmCount == 1) firstAlarmSummary else "$activeAlarmCount alarms · $firstAlarmSummary",
                                style = MeeqatTypography.labelSmall,
                                color = ChampagneGold.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!compact) Text(
                        text = timeText,
                        modifier = Modifier.padding(start = 6.dp),
                        style = MeeqatTypography.tabularTime.copy(fontSize = if (isActive) 19.sp else 16.sp),
                        color = titleColor,
                    )
                    IconButton(onClick = onToggleAlert, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (notifConfig.athanAlertEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = "Toggle alert",
                            tint = if (notifConfig.athanAlertEnabled) ChampagneGold.copy(alpha = 0.85f) else MutedIvory.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (prayer.isObligatory) {
                        IconButton(onClick = onToggleSound, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (notifConfig.athanSoundEnabled && notifConfig.athanAlertEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = "Toggle sound",
                                tint = if (notifConfig.athanSoundEnabled && notifConfig.athanAlertEnabled) IvoryText.copy(alpha = 0.85f) else MutedIvory.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isActive) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = ChampagneGold,
                    trackColor = IvoryText.copy(alpha = 0.12f),
                )
            }
        }
    }
}
