package com.meeqat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.model.ActivePrayerSnapshot
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.DailyPrayerTimes
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.locationLabel
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.ObsidianDeep
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.abs

// Qiyam is a visual period within Isha. Alarms and widgets still use the original prayer windows.
internal fun displayWindow(
    active: ActivePrayerSnapshot,
    night: DailyPrayerTimes,
    now: Instant,
): ActivePrayerSnapshot {
    val start = night.lastThirdOfTheNight
    if (active.currentPrayer != PrayerType.ISHA || start < active.currentPrayerStart ||
        now < start || now >= active.nextPrayerStart
    ) return active
    val duration = active.nextPrayerStart.toEpochMilli() - start.toEpochMilli()
    return active.copy(
        currentPrayer = PrayerType.QIYAM,
        currentPrayerStart = start,
        progress = (now.toEpochMilli() - start.toEpochMilli()).toFloat() / duration.coerceAtLeast(1L),
    )
}

@Composable
internal fun TodayFace(
    settings: AppSettings,
    period: PrayerType,
    startTime: String,
    countdown: String,
    day: DailyPrayerTimes,
    night: DailyPrayerTimes,
    timeFormat: DateTimeFormatter,
    gregorian: String,
    hijri: String,
    isAthanPlaying: Boolean,
    onStopAthan: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenHijri: () -> Unit,
    onOpenSchedule: () -> Unit,
    bottomPadding: Dp,
    banner: @Composable () -> Unit,
) {
    val seven = settings.showSevenTimes
    val scene = TodayScene(settings.todayTheme, if (settings.dynamicSkyTheme) period else PrayerType.ISHA)
    val title = settings.customNameOrNull(period) ?: stringResource(period.labelRes)
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        SceneBackground(scene, Modifier.matchParentSize())
        // Keep both the handset status bar and the controls legible over varied light.
        val sky = if (scene.brightSky) Color(0xFFFFEBCF) else ObsidianDeep
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to ObsidianDeep.copy(alpha = 0.40f),
            0.065f to sky.copy(alpha = 0.28f),
            0.24f to sky.copy(alpha = 0.26f),
            0.39f to Color.Transparent,
            (if (seven) 0.43f else 0.58f) to Color.Transparent,
            (if (seven) 0.54f else 0.76f) to ObsidianDeep.copy(alpha = if (seven) 0.68f else 0.51f),
            1f to ObsidianDeep.copy(alpha = 0.84f),
        )))
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val compact = maxHeight < 600.dp * LocalDensity.current.fontScale
            val height = maxHeight
            val needsScroll = scroll.maxValue > 0
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                    .scheduleSwipe(needsScroll, seven, onOpenSchedule)
                    .verticalScroll(scroll, enabled = needsScroll).heightIn(min = height)
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    TodayHeader(
                        settings, scene, gregorian, hijri, isAthanPlaying, onStopAthan,
                        onOpenLocation, onOpenTimetable, onOpenHijri,
                    )
                    banner()
                    Spacer(Modifier.height(if (compact) 6.dp else 16.dp))
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.all_prayer_times),
                            onClick = onOpenSchedule),
                        horizontalAlignment = if (seven) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        if (!seven && title != period.arabicName) {
                            Text(period.arabicName, style = MeeqatTypography.arabicCalligraphy, color = scene.ink)
                        }
                        val size = when {
                            compact -> 42
                            title.length > 9 -> 46
                            seven -> 68
                            else -> 60
                        }
                        val arabicScript = title.any { it in '\u0600'..'\u06ff' }
                        val typography = if (arabicScript) MeeqatTypography.arabicCalligraphy else MeeqatTypography.displaySerif
                        BasicText(
                            text = title,
                            style = typography.copy(color = scene.ink, lineHeight = TextUnit.Unspecified,
                                letterSpacing = if (arabicScript) 0.sp else (-1).sp),
                            autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = size.sp, stepSize = 2.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(startTime, color = scene.ink,
                            style = if (seven) MeeqatTypography.headlineSerif else MeeqatTypography.tabularTime,
                            fontSize = if (seven) 29.sp else 22.sp)
                        if (seven) {
                            Text(countdown, Modifier.padding(top = 5.dp),
                                style = MeeqatTypography.titleMedium, color = scene.ink)
                        }
                    }
                }
                // Allow extra room when larger accessibility fonts require scrolling.
                Spacer(Modifier.height(if (compact) 80.dp else 18.dp))
                if (seven) {
                    SevenTimes(settings, period, day, night, timeFormat, (height * 0.048f).coerceIn(32.dp, 46.dp), onOpenSchedule)
                } else {
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpenSchedule).padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(countdown, color = IvoryText, style = MeeqatTypography.headlineSerif.copy(fontFeatureSettings = "tnum"))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.KeyboardArrowUp, null, tint = IvoryText)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.all_prayer_times), color = IvoryText, style = MeeqatTypography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.scheduleSwipe(needsScroll: Boolean, seven: Boolean, open: () -> Unit): Modifier {
    if (needsScroll && seven) return this
    return pointerInput(needsScroll, seven) {
        val threshold = 48.dp.toPx()
        if (needsScroll) {
            // Let large text and short screens scroll, but still open on the first upward gesture.
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        val delta = change.position - down.position
                        if (-delta.y > threshold && -delta.y > abs(delta.x)) open()
                        break
                    }
                }
            }
        } else {
            var distance = 0f
            detectVerticalDragGestures(
                onDragStart = { distance = 0f },
                onVerticalDrag = { _, amount -> distance -= amount },
                onDragEnd = { if (distance > threshold) open() },
            )
        }
    }
}

@Composable
private fun TodayHeader(
    settings: AppSettings,
    scene: TodayScene,
    gregorian: String,
    hijri: String,
    playing: Boolean,
    stop: () -> Unit,
    location: () -> Unit,
    timetable: () -> Unit,
    calendar: () -> Unit,
) {
    val seven = settings.showSevenTimes
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (seven) {
                Text(stringResource(R.string.app_name), Modifier.clickable(onClick = calendar),
                    color = scene.ink, style = MeeqatTypography.displaySerif, fontSize = 32.sp, lineHeight = 35.sp)
            }
            Row(
                Modifier.clickable(role = Role.Button, onClick = location).heightIn(min = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocationOn, stringResource(R.string.location), Modifier.size(17.dp), tint = scene.ink)
                Spacer(Modifier.width(3.dp))
                Text(LocalContext.current.locationLabel(settings.location), style = MeeqatTypography.titleMedium, color = scene.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!seven) {
                Text("$gregorian  ·  $hijri", Modifier.clickable(onClick = calendar).padding(vertical = 4.dp),
                    style = MeeqatTypography.labelMedium, color = scene.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (playing) {
            IconButton(onClick = stop) {
                Icon(Icons.Rounded.StopCircle, stringResource(R.string.stop_audio), tint = scene.ink)
            }
        }
        IconButton(onClick = timetable) {
            Icon(Icons.Rounded.CalendarMonth, stringResource(R.string.timetable_title), Modifier.size(26.dp), tint = scene.ink)
        }
    }
}

@Composable
internal fun SevenTimes(
    settings: AppSettings,
    period: PrayerType,
    day: DailyPrayerTimes,
    night: DailyPrayerTimes,
    timeFormat: DateTimeFormatter,
    rowHeight: Dp,
    onOpen: (() -> Unit)? = null,
) {
    val action = if (onOpen == null) Modifier else Modifier.clickable(
        role = Role.Button, onClickLabel = stringResource(R.string.all_prayer_times), onClick = onOpen,
    )
    Column(Modifier.fillMaxWidth().then(action)) {
        todayOrder.forEach { prayer ->
            val current = period == prayer && (prayer == PrayerType.QIYAM || night.localDate == day.localDate)
            val color = if (current) Color(0xFFFFD67F) else IvoryText
            val time = if (prayer == PrayerType.QIYAM) night.lastThirdOfTheNight else day.timeFor(prayer)
            Row(
                Modifier.fillMaxWidth().heightIn(min = rowHeight).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).background(if (current) color else Color.Transparent, CircleShape))
                Spacer(Modifier.width(12.dp))
                val icon = when (prayer) {
                    PrayerType.FAJR, PrayerType.SUNRISE, PrayerType.MAGHRIB -> Icons.Outlined.WbTwilight
                    PrayerType.DHUHR -> Icons.Outlined.LightMode
                    PrayerType.ASR -> Icons.Outlined.CloudQueue
                    PrayerType.ISHA -> Icons.Outlined.Bedtime
                    PrayerType.QIYAM -> Icons.Outlined.NightsStay
                }
                Icon(icon, null, Modifier.size(20.dp).rotate(if (prayer == PrayerType.MAGHRIB) 180f else 0f), tint = color)
                Spacer(Modifier.width(14.dp))
                Text(settings.customNameOrNull(prayer) ?: stringResource(prayer.labelRes),
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MeeqatTypography.headlineSerif.copy(fontSize = 21.sp, lineHeight = 24.sp),
                    fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold, color = color)
                Text(timeFormat.format(time), style = MeeqatTypography.tabularTime, color = color)
            }
        }
    }
}
