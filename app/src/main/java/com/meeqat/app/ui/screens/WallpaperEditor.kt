package com.meeqat.app.ui.screens

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.platform.PrayerSchedule
import com.meeqat.app.platform.wallpaper.Background
import com.meeqat.app.platform.wallpaper.WallpaperCountdown
import com.meeqat.app.platform.wallpaper.WallpaperLabel
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import com.meeqat.app.platform.wallpaper.drawWallpaper
import com.meeqat.app.platform.wallpaper.loadWallpaperImage
import com.meeqat.app.platform.wallpaper.saveWallpaper
import com.meeqat.app.platform.wallpaper.wallpaperPreviewIntent
import com.meeqat.app.platform.wallpaper.wallpaperStyles
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.SubtleBorder
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun WallpaperEditor(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable { mutableStateOf<WallpaperStyle?>(null) }
    var uri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (draft == null) draft = context.wallpaperStyles().first()
    }
    var schedule by remember { mutableStateOf<PrayerSchedule?>(null) }
    LaunchedEffect(settings) {
        while (true) {
            val snapshot = withContext(Dispatchers.Default) { PrayerSchedule(settings, Instant.now()) }
            schedule = snapshot
            delay((WallpaperCountdown(snapshot).refreshAt.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
        }
    }
    val style = draft
    val snapshot = schedule
    if (style == null || snapshot == null) {
        CircularProgressIndicator()
        return
    }
    val label = remember(snapshot, context) { WallpaperCountdown(snapshot).label(context) }
    val artwork = style.background.artwork(snapshot.scenePeriod)
    val photo = style.background == Background.PHOTO
    val sky = style.skyAt(snapshot.prayerSlot)
    var galleryRevision by remember { mutableStateOf(0) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    if (browsing) {
        NightSkyGallery(style.skies, onClose = { browsing = false }) { skies ->
            galleryRevision++
            draft = style.copy(
                background = Background.SKIES, skies = skies, crop = 50,
                firstSlot = if (style.skies == skies) style.firstSlot else snapshot.prayerSlot,
            )
            browsing = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selected ->
        if (selected != null) {
            uri = selected
            draft = style.copy(background = Background.PHOTO, crop = 50, fitPhoto = true, skies = emptyList())
        }
    }
    var image by remember(style.background, artwork, uri, sky) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(style.background, artwork, uri, sky, galleryRevision) {
        error = null
        try {
            image = context.loadWallpaperImage(style.background, artwork, uri, sky)
            if (photo && image == null) error = R.string.wall_image_error
            if (sky != null && image == null) error = R.string.sky_missing
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            error = R.string.wall_image_error
        }
    }

    var placing by rememberSaveable { mutableStateOf(false) }
    if (placing && style.showText) {
        PositionEditor(style, image, label, onDismiss = { placing = false }) {
            draft = it
            placing = false
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        WallpaperPreview(style, image, label, Modifier.weight(.8f, fill = false).widthIn(max = 136.dp)) {
            if (style.showText) placing = true
        }
        Column(Modifier.weight(1f).selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Background.entries.filterNot { it == Background.SKIES }.forEach { option ->
                val checked = option == style.background
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(ObsidianCard)
                        .border(1.dp, if (checked) ChampagneGold else SubtleBorder, shape)
                        .selectable(checked, enabled = !saving, role = Role.RadioButton) {
                            if (option == Background.PHOTO) {
                                runCatching { picker.launch("image/*") }.onFailure { error = R.string.wall_image_error }
                            } else {
                                draft = style.copy(background = option, crop = 50, skies = emptyList())
                            }
                        }.padding(horizontal = 10.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    RadioButton(checked, onClick = null)
                    Text(stringResource(option.label), Modifier.weight(1f), color = if (checked) ChampagneGold else IvoryText,
                        style = MeeqatTypography.bodyMedium)
                }
            }
        }
    }
    val gallerySummary = when {
        sky == null -> stringResource(R.string.sky_browse)
        style.skies.size == 1 -> stringResource(sky.label)
        else -> stringResource(sky.label) + " · " + stringResource(R.string.sky_selected, style.skies.size)
    }
    SettingLink(stringResource(R.string.wall_skies), gallerySummary, Icons.Rounded.AutoAwesome) {
        if (!saving) browsing = true
    }
    if (style.background == Background.SKIES && style.skies.size >= 2) {
        OutlinedButton(
            onClick = { draft = style.shuffledSkies(snapshot.prayerSlot) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !saving,
        ) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.sky_randomize))
        }
    }
    val ready = !saving && (!(photo || sky != null) || image != null)
    if (photo) {
        ToggleSetting(stringResource(R.string.wall_fit), style.fitPhoto) { draft = style.copy(fitPhoto = it) }
        if (!style.fitPhoto) Adjust(R.string.wall_crop, style.crop, 0..100) { draft = style.copy(crop = it) }
    }
    ToggleSetting(stringResource(R.string.wall_show_text), style.showText) { show ->
        draft = style.copy(showText = show)
        if (!show) placing = false
    }
    if (style.showText) {
        OutlinedButton({ placing = true }, Modifier.fillMaxWidth(), enabled = ready) {
            Text(stringResource(R.string.wall_position))
        }
        Adjust(R.string.wall_size, style.size, 14..30) { draft = style.copy(size = it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                ToggleSetting(stringResource(R.string.wall_serif), style.serif) { draft = style.copy(serif = it) }
            }
            Column(Modifier.weight(1f)) {
                ToggleSetting(stringResource(R.string.wall_gold), style.gold) { draft = style.copy(gold = it) }
            }
        }
    }
    error?.let { Text(stringResource(it), style = MeeqatTypography.bodyMedium, color = ChampagneGold) }
    Button(
        modifier = Modifier.fillMaxWidth(), enabled = ready,
        onClick = {
            saving = true
            scope.launch {
                try {
                    context.saveWallpaper(style, image.takeIf { photo && uri != null })
                    uri = null
                    runCatching { context.startActivity(context.wallpaperPreviewIntent()) }
                        .getOrElse { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    error = R.string.wall_error
                } finally {
                    saving = false
                }
            }
        },
    ) { Text(stringResource(R.string.wall_apply)) }
    Text(stringResource(R.string.wall_help), style = MeeqatTypography.bodyMedium, color = MutedIvory)
}

@Composable
private fun Adjust(title: Int, current: Int, range: IntRange, change: (Int) -> Unit) {
    val name = stringResource(title)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(name, color = IvoryText, style = MeeqatTypography.bodyMedium, modifier = Modifier.weight(1f))
        Slider(current.toFloat(), { change(it.roundToInt()) },
            Modifier.weight(2f).semantics { contentDescription = name },
            valueRange = range.first.toFloat()..range.last.toFloat())
    }
}

@Composable
private fun WallpaperPreview(
    style: WallpaperStyle, image: Bitmap?, label: WallpaperLabel, modifier: Modifier, open: () -> Unit,
) {
    val metrics = LocalContext.current.resources.displayMetrics
    val ratio = minOf(metrics.widthPixels, metrics.heightPixels).toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels)
    val shape = RoundedCornerShape(22.dp)
    val bgLabel = stringResource(style.background.label)
    val previewModifier = modifier.aspectRatio(ratio).clip(shape).border(1.dp, SubtleBorder, shape)
        .semantics { contentDescription = if (style.showText) label.text else bgLabel }
        .let { m ->
            if (style.showText) m.clickable(onClickLabel = stringResource(R.string.wall_position), onClick = open) else m
        }
    Canvas(previewModifier) {
        drawContext.canvas.nativeCanvas.drawWallpaper(style, image, label.takeIf { style.showText }, size.width, size.height)
    }
}
