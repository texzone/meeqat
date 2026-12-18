package com.meeqat.app.ui.screens

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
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
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import com.meeqat.app.platform.wallpaper.drawWallpaper
import com.meeqat.app.platform.wallpaper.loadWallpaperImage
import com.meeqat.app.platform.wallpaper.place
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
    val artwork = style.background.artwork(snapshot.active.currentPrayer)
    val photo = style.background == Background.PHOTO
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selected ->
        if (selected != null) {
            uri = selected
            draft = style.copy(background = Background.PHOTO, crop = 50)
        }
    }
    var image by remember(style.background, artwork, uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(style.background, artwork, uri) {
        error = null
        try {
            image = context.loadWallpaperImage(style.background, artwork, uri)
            if (photo && image == null) error = R.string.wall_image_error
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            error = R.string.wall_image_error
        }
    }

    Text(stringResource(R.string.wall_drag), style = MeeqatTypography.bodyMedium, color = MutedIvory)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        WallpaperPreview(style, image, label, Modifier.weight(1f).widthIn(max = 200.dp)) { draft = it }
        Column(Modifier.weight(1f).selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Background.entries.forEach { option ->
                val checked = option == style.background
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(ObsidianCard)
                        .border(1.dp, if (checked) ChampagneGold else SubtleBorder, shape)
                        .selectable(checked, enabled = !saving, role = Role.RadioButton) {
                            if (option == Background.PHOTO) {
                                runCatching { picker.launch("image/*") }.onFailure { error = R.string.wall_image_error }
                            } else {
                                draft = style.copy(background = option, crop = 50)
                            }
                        }.padding(horizontal = 10.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    RadioButton(checked, onClick = null)
                    Text(stringResource(option.label), color = if (checked) ChampagneGold else IvoryText,
                        style = MeeqatTypography.bodyMedium)
                }
            }
        }
    }
    if (photo) Adjust(R.string.wall_crop, style.crop, 0..100) { draft = style.copy(crop = it) }
    Adjust(R.string.wall_size, style.size, 14..30) { draft = style.copy(size = it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            ToggleSetting(stringResource(R.string.wall_serif), style.serif) { draft = style.copy(serif = it) }
        }
        Column(Modifier.weight(1f)) {
            ToggleSetting(stringResource(R.string.wall_gold), style.gold) { draft = style.copy(gold = it) }
        }
    }
    Text(stringResource(R.string.wall_help), style = MeeqatTypography.bodyMedium, color = MutedIvory)
    error?.let { Text(stringResource(it), style = MeeqatTypography.bodyMedium, color = ChampagneGold) }
    Button(
        modifier = Modifier.fillMaxWidth(), enabled = !saving && (!photo || image != null),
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
    style: WallpaperStyle, image: Bitmap?, label: String, modifier: Modifier, move: (WallpaperStyle) -> Unit,
) {
    val current by rememberUpdatedState(style)
    val bounds = remember { RectF() }
    val metrics = LocalContext.current.resources.displayMetrics
    val ratio = minOf(metrics.widthPixels, metrics.heightPixels).toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels)
    val shape = RoundedCornerShape(22.dp)
    Canvas(modifier.aspectRatio(ratio).clip(shape).border(1.dp, SubtleBorder, shape)
        .semantics { contentDescription = label }
        .pointerInput(Unit) {
            detectTapGestures {
                move(current.place(it.x, it.y, size.width.toFloat(), size.height.toFloat(), bounds.width()))
            }
        }
        .pointerInput(Unit) {
            detectDragGestures { change, _ ->
                change.consume()
                move(current.place(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat(), bounds.width()))
            }
        }) {
        bounds.set(drawContext.canvas.nativeCanvas.drawWallpaper(style, image, label, size.width, size.height))
    }
}
