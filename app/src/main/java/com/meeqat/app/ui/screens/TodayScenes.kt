package com.meeqat.app.ui.screens

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.prayer.HijriCalendarEngine
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.rememberClockFormat
import com.meeqat.app.shortDateFormat
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianDeep
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val todayOrder = PrayerType.dailyPrayers + PrayerType.QIYAM

internal data class TodayScene(val theme: TodayTheme, val prayer: PrayerType) {
    private val lake get() = theme == TodayTheme.LAKESIDE

    @get:DrawableRes
    val artwork: Int get() = when (prayer) {
        PrayerType.FAJR -> if (lake) R.drawable.lakeside_fajr else R.drawable.architecture_fajr
        PrayerType.SUNRISE -> if (lake) R.drawable.lakeside_sunrise else R.drawable.architecture_sunrise
        PrayerType.DHUHR -> if (lake) R.drawable.lakeside_dhuhr else R.drawable.architecture_dhuhr
        PrayerType.ASR -> if (lake) R.drawable.lakeside_asr else R.drawable.architecture_asr
        PrayerType.MAGHRIB -> if (lake) R.drawable.lakeside_maghrib else R.drawable.architecture_maghrib
        PrayerType.ISHA -> if (lake) R.drawable.lakeside_isha else R.drawable.architecture_isha
        PrayerType.QIYAM -> if (lake) R.drawable.lakeside_qiyam else R.drawable.architecture_qiyam
    }

    val brightSky get() = prayer == PrayerType.SUNRISE || prayer == PrayerType.ASR ||
        (!lake && prayer == PrayerType.DHUHR)

    val ink: Color get() = when {
        brightSky && prayer == PrayerType.DHUHR -> Color(0xFF062935)
        brightSky -> Color(0xFF391D19)
        else -> IvoryText
    }
}

// The app and live wallpaper use the same 1440 × 3200 nodpi assets. Decode
// smaller versions for preview cards and smaller displays without bundling copies.
internal fun Resources.decodeScene(@DrawableRes key: Int, thumbnail: Boolean = false): Bitmap {
    val metrics = displayMetrics
    val shortEdge = minOf(metrics.widthPixels, metrics.heightPixels)
    val longEdge = maxOf(metrics.widthPixels, metrics.heightPixels)
    return BitmapFactory.decodeResource(this, key, BitmapFactory.Options().apply {
        inSampleSize = when {
            thumbnail -> 4
            shortEdge <= 720 && longEdge <= 1600 -> 2
            else -> 1
        }
    })
}

// Only the Themes page supplies these images. Its swatches and miniature screens
// share each decode and release the preview cache when the page leaves composition.
private val LocalPreviewArt = compositionLocalOf<Map<TodayTheme, ImageBitmap>?> { null }

@Composable
private fun rememberPreviewArt(period: PrayerType): Map<TodayTheme, ImageBitmap> {
    val resources = LocalContext.current.resources
    val cache = remember(resources) { LruCache<Int, ImageBitmap>(6) }
    var images by remember(resources) { mutableStateOf(emptyMap<TodayTheme, ImageBitmap>()) }
    LaunchedEffect(period, resources) {
        images = withContext(Dispatchers.Default) {
            TodayTheme.entries.associateWith { theme ->
                val key = TodayScene(theme, period).artwork
                cache.get(key) ?: resources.decodeScene(key, thumbnail = true).asImageBitmap().also {
                    it.prepareToDraw()
                    cache.put(key, it)
                }
            }
        }
    }
    return images
}

@Composable
internal fun SceneBackground(scene: TodayScene, modifier: Modifier = Modifier) {
    val previews = LocalPreviewArt.current
    if (previews != null) {
        Crossfade(previews[scene.theme], modifier, tween(250), label = "Preview scene") { bitmap ->
            if (bitmap != null) {
                Image(bitmap, null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        return
    }
    val resources = LocalContext.current.resources
    var current by remember(resources) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(scene.artwork, resources) {
        current = withContext(Dispatchers.IO) {
            resources.decodeScene(scene.artwork).asImageBitmap().also { it.prepareToDraw() }
        }
    }
    Crossfade(current, modifier, tween(650), label = "Prayer scene") { bitmap ->
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High)
        }
    }
}

private enum class PreviewSheet {
    CLOSED, SUMMARY, ADVANCED;

    fun up() = if (this == CLOSED) SUMMARY else ADVANCED
    fun down() = if (this == ADVANCED) SUMMARY else CLOSED
}

@Composable
internal fun ThemePicker(
    settings: AppSettings,
    onTheme: (TodayTheme) -> Unit,
    onLayout: (Boolean) -> Unit,
) {
    var preview by rememberSaveable { mutableStateOf(PrayerType.MAGHRIB) }
    fun move(delta: Int) {
        preview = todayOrder[(todayOrder.indexOf(preview) + delta + todayOrder.size) % todayOrder.size]
    }
    val locale = LocalConfiguration.current.locales[0]
    val zone = settings.location.zoneId
    val date = LocalDate.now(zone)
    val day = remember(date, settings.location, settings.calculationMethod, settings.madhab,
        settings.highLatitudeRule, settings.prayerNotifications) {
        PrayerCalculationEngine.calculateDay(date, settings)
    }
    val timeFormat = rememberClockFormat(zone)
    val next = preview.next()
    val nextTime = if (next == PrayerType.FAJR) remember(day, settings) {
        PrayerCalculationEngine.calculateDay(date.plusDays(1), settings).fajr
    } else day.timeFor(next)
    val nextName = settings.customNameOrNull(next) ?: stringResource(next.labelRes)
    val caption = "$nextName  ·  ${timeFormat.format(nextTime)}"

    CompositionLocalProvider(LocalPreviewArt provides rememberPreviewArt(preview)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TodayTheme.entries.forEach { theme ->
                val active = theme == settings.todayTheme
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.weight(1f).height(88.dp).clip(shape)
                    .selectable(active, role = Role.RadioButton) { if (!active) onTheme(theme) }
                    .then(if (active) Modifier.border(2.dp, ChampagneGold, shape) else Modifier)) {
                    SceneBackground(TodayScene(theme, preview), Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                        0f to Color.Transparent, 1f to ObsidianDeep.copy(alpha = 0.94f),
                    )))
                    Text(stringResource(theme.labelRes), Modifier.align(Alignment.BottomStart).padding(12.dp),
                        style = MeeqatTypography.titleMedium, color = IvoryText)
                    if (active) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(7.dp)
                        .size(20.dp).background(ObsidianDeep, CircleShape), tint = ChampagneGold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.preview_scene), Modifier.weight(1f), style = MeeqatTypography.labelLarge, color = MutedIvory)
            IconButton(onClick = { move(-1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_scene), tint = ChampagneGold)
            }
            Text(stringResource(preview.labelRes), style = MeeqatTypography.titleMedium, color = IvoryText)
            IconButton(onClick = { move(1) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_scene), tint = ChampagneGold)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Row(Modifier.widthIn(max = 480.dp).fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (seven in listOf(true, false)) {
                    val active = settings.showSevenTimes == seven
                    val shape = RoundedCornerShape(18.dp)
                    var sheet by remember(preview, settings.todayTheme) { mutableStateOf(PreviewSheet.CLOSED) }
                    LaunchedEffect(active) { if (!active) sheet = PreviewSheet.CLOSED }
                    val previewLabel = when (sheet) {
                        PreviewSheet.CLOSED -> null
                        PreviewSheet.SUMMARY -> stringResource(R.string.preview_schedule)
                        PreviewSheet.ADVANCED -> stringResource(R.string.advanced)
                    }
                    val select: () -> Unit = {
                        if (!active) onLayout(seven)
                        else if (!seven) {
                            sheet = if (sheet == PreviewSheet.ADVANCED) PreviewSheet.CLOSED else sheet.up()
                        }
                    }
                    Column(
                        Modifier.weight(1f).selectable(active, role = Role.RadioButton, onClick = select)
                            .semantics { if (previewLabel != null) stateDescription = previewLabel },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().aspectRatio(0.5f).clip(shape)
                                .consumeWindowInsets(WindowInsets.statusBars)
                                .then(if (active) Modifier.border(2.dp, ChampagneGold, shape) else Modifier),
                        ) {
                            // Use the actual Today layout and local prayer times. Keep preview taps isolated.
                            val scale = maxWidth / 390.dp
                            val density = Density(LocalDensity.current.density * scale, 1f)
                            CompositionLocalProvider(LocalDensity provides density) {
                                Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                                    TodayFace(
                                        settings = settings.copy(showSevenTimes = seven, dynamicSkyTheme = true),
                                        period = preview, startTime = timeFormat.format(day.timeFor(preview)),
                                        countdown = caption, day = day, night = day, timeFormat = timeFormat,
                                        gregorian = date.format(shortDateFormat(locale)),
                                        hijri = HijriCalendarEngine.formatHijri(date, settings.hijri, locale),
                                        isAthanPlaying = false, onStopAthan = {}, onOpenLocation = {},
                                        onOpenTimetable = {}, onOpenHijri = {}, onOpenSchedule = {}, bottomPadding = 24.dp,
                                    ) {}
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = sheet != PreviewSheet.CLOSED,
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                        enter = slideInVertically { it }, exit = slideOutVertically { it },
                                    ) {
                                        val full = sheet == PreviewSheet.ADVANCED
                                        Column(
                                            Modifier.fillMaxWidth().animateContentSize().fillMaxHeight(if (full) 1f else 0.5f)
                                                .background(ObsidianDeep, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.height(40.dp), tint = ChampagneGold)
                                            if (full) {
                                                PrayerScheduleDetails(
                                                    settings, day, day, day, preview, 0f, 0,
                                                    date.format(shortDateFormat(locale)),
                                                    HijriCalendarEngine.formatHijri(date, settings.hijri, locale),
                                                    timeFormat, emptyList(),
                                                    onDaySelected = {}, onOpenHijri = {}, onOpenAlarms = {},
                                                    onTogglePrayerSound = { _, _ -> }, onTogglePrayerAlert = { _, _ -> },
                                                )
                                            } else {
                                                PrayerSummary(settings, preview, day, day, timeFormat, onExpand = {})
                                            }
                                        }
                                    }
                                }
                            }
                            // Handle preview gestures without invoking the underlying Today controls.
                            Box(Modifier.matchParentSize().pointerInput(active, seven, preview, settings.todayTheme) {
                                detectTapGestures { select() }
                            }.then(if (seven) Modifier else Modifier.pointerInput(active, preview, settings.todayTheme) {
                                var drag = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { drag = 0f },
                                    onVerticalDrag = { _, dy -> drag += dy },
                                    onDragEnd = {
                                        if (drag < -24.dp.toPx()) {
                                            if (!active) onLayout(false)
                                            sheet = sheet.up()
                                        } else if (drag > 24.dp.toPx()) sheet = sheet.down()
                                    },
                                )
                            }))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            RadioButton(selected = active, onClick = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(if (seven) R.string.seven_times else R.string.swipe_up),
                                style = MeeqatTypography.labelLarge, color = if (active) ChampagneGold else IvoryText)
                        }
                    }
                }
            }
        }
    }
    Text(stringResource(R.string.try_preview), style = MeeqatTypography.bodyMedium, color = MutedIvory)
}
