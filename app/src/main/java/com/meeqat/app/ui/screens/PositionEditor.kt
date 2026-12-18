package com.meeqat.app.ui.screens

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meeqat.app.R
import com.meeqat.app.platform.wallpaper.LabelPlacement
import com.meeqat.app.platform.wallpaper.PositionTrial
import com.meeqat.app.platform.wallpaper.WallpaperLabel
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import com.meeqat.app.platform.wallpaper.WallpaperLine
import com.meeqat.app.platform.wallpaper.drawBackground
import com.meeqat.app.platform.wallpaper.hasMeeqatLockWallpaper
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.SubtleBorder
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun PositionEditor(
    initial: WallpaperStyle,
    image: Bitmap?,
    label: WallpaperLabel,
    onDismiss: () -> Unit,
    onDone: (WallpaperStyle) -> Unit,
) {
    var style by rememberSaveable { mutableStateOf(initial) }
    var clock by rememberSaveable { mutableStateOf(PreviewClock.SMALL) }
    var alerts by rememberSaveable { mutableStateOf(PreviewAlerts.ICONS) }
    var exact by remember { mutableStateOf<LabelPlacement?>(null) }
    var trial by remember { mutableStateOf(false) }
    var clean by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val exit = {
        when {
            exact != null -> exact = null
            trial -> trial = false
            clean -> clean = false
            else -> onDismiss()
        }
    }
    Dialog(onDismissRequest = exit, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false,
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val width = constraints.maxWidth.toFloat()
            val height = constraints.maxHeight.toFloat()
            val line = remember(width, height, initial, label) { WallpaperLine(initial, label, width, height) }
            val frame = line.frame
            // A minute rollover can change the label width in the middle of a drag.
            val currentFrame by rememberUpdatedState(frame)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                drawContext.canvas.nativeCanvas.drawBackground(initial, image, size.width, size.height)
            }
            Canvas(Modifier.fillMaxSize().testTag("positionCanvas")
                .semantics { contentDescription = label.text }
                .pointerInput(clean) {
                    detectTapGestures { tap ->
                        if (clean) {
                            clean = false
                        } else if (!currentFrame.bounds(style).contains(tap.x, tap.y)) {
                            style = currentFrame.place(style, tap.x, tap.y)
                        }
                    }
                }
                .pointerInput(clean) {
                    if (!clean) detectDragGestures(
                        onDragStart = { dragging = true },
                        onDragCancel = { dragging = false },
                        onDragEnd = { dragging = false },
                    ) { change, delta ->
                        change.consume()
                        // Relative movement works even when the label is underneath a system overlay.
                        style = currentFrame.move(style, delta.x, delta.y)
                    }
                }) {
                line.draw(drawContext.canvas.nativeCanvas, style)
            }
            LockScreenGuide(clock, alerts)
            if (!clean) {
                val bounds = frame.bounds(style)
                Canvas(Modifier.fillMaxSize()) {
                    val pad = 4.dp.toPx()
                    if (dragging) {
                        val guide = ChampagneGold.copy(alpha = .6f)
                        drawLine(guide, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
                        drawLine(guide, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
                    }
                    drawRoundRect(ChampagneGold, Offset(bounds.left - pad, bounds.top - pad),
                        Size(bounds.width() + 2 * pad, bounds.height() + 2 * pad),
                        androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()), style = Stroke(1.dp.toPx()))
                }
                if (!dragging && !trial && exact == null) {
                    val dock = if (style.y > .57f) Alignment.TopCenter else Alignment.BottomCenter
                    PositionTools(
                        modifier = Modifier.align(dock).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp),
                        edit = { exact = frame },
                        coordinates = "X ${bounds.left.roundToInt()}   Y ${bounds.top.roundToInt()} px",
                        clock = clock, alerts = alerts,
                        changeClock = { clock = PreviewClock.entries[(clock.ordinal + 1) % PreviewClock.entries.size] },
                        changeAlerts = { alerts = PreviewAlerts.entries[(alerts.ordinal + 1) % PreviewAlerts.entries.size] },
                        move = { dx, dy -> style = frame.move(style, dx, dy) },
                        center = { style = style.copy(x = .5f) },
                        preview = { clean = true },
                        test = { trial = true },
                        cancel = onDismiss, done = { onDone(style) },
                    )
                }
            }
            exact?.let { original ->
                PixelPosition(original, style, { exact = null }) {
                    style = it
                    exact = null
                }
            }
            if (trial) LockScreenTest(style) { trial = false }
        }
    }
}

@Composable
private fun PositionTools(
    modifier: Modifier, edit: () -> Unit, coordinates: String, clock: PreviewClock, alerts: PreviewAlerts,
    changeClock: () -> Unit, changeAlerts: () -> Unit, move: (Float, Float) -> Unit,
    center: () -> Unit, preview: () -> Unit, test: () -> Unit, cancel: () -> Unit, done: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth()
        .background(ObsidianCard.copy(alpha = .97f), shape).border(1.dp, SubtleBorder, shape)
        .padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(cancel) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = IvoryText) }
            Row(Modifier.weight(1f).clickable(onClick = edit).heightIn(min = 48.dp).testTag("coordinates"),
                verticalAlignment = Alignment.CenterVertically) {
                Text(coordinates, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = IvoryText)
                Icon(Icons.Rounded.Edit, null, Modifier.padding(start = 6.dp).size(14.dp), tint = ChampagneGold)
            }
            IconButton(preview) { Icon(Icons.Rounded.Visibility, stringResource(R.string.preview_scene), tint = IvoryText) }
            FilledIconButton(done) { Icon(Icons.Rounded.Check, stringResource(R.string.done)) }
        }
        Text(stringResource(R.string.wall_drag), Modifier.padding(horizontal = 10.dp),
            style = MeeqatTypography.labelMedium, color = MutedIvory)
        // The arrows refer to physical screen coordinates, including in RTL languages.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton({ move(-1f, 0f) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.wall_left), tint = IvoryText) }
                IconButton({ move(0f, -1f) }) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.wall_up), tint = IvoryText) }
                IconButton(center) { Icon(Icons.Rounded.AlignHorizontalCenter, stringResource(R.string.wall_center), tint = ChampagneGold) }
                IconButton({ move(0f, 1f) }) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.wall_down), tint = IvoryText) }
                IconButton({ move(1f, 0f) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.wall_right), tint = IvoryText) }
            }
        }
        HorizontalDivider(color = SubtleBorder)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ModeButton(when (clock) {
                PreviewClock.SMALL -> Icons.Rounded.Schedule
                PreviewClock.LARGE -> Icons.Rounded.AccessTimeFilled
                PreviewClock.HIDDEN -> Icons.Rounded.VisibilityOff
            }, R.string.wall_clock, changeClock)
            ModeButton(when (alerts) {
                PreviewAlerts.ICONS -> Icons.Rounded.Notifications
                PreviewAlerts.CARDS -> Icons.Rounded.ViewAgenda
                PreviewAlerts.HIDDEN -> Icons.Rounded.NotificationsOff
            }, R.string.wall_alerts, changeAlerts)
            ModeButton(Icons.Rounded.ScreenLockPortrait, R.string.wall_test, test)
        }
    }
}

@Composable
private fun RowScope.ModeButton(icon: ImageVector, title: Int, action: () -> Unit) {
    TextButton(action, Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(stringResource(title), style = MeeqatTypography.labelMedium)
    }
}

@Composable
private fun PixelPosition(
    frame: LabelPlacement, style: WallpaperStyle, cancel: () -> Unit, apply: (WallpaperStyle) -> Unit,
) {
    val bounds = frame.bounds(style)
    var x by rememberSaveable { mutableStateOf(bounds.left.roundToInt().toString()) }
    var y by rememberSaveable { mutableStateOf(bounds.top.roundToInt().toString()) }
    val left = x.toIntOrNull()
    val top = y.toIntOrNull()
    PositionPrompt(R.string.wall_position, cancel) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (axis in listOf("X", "Y")) {
                OutlinedTextField(
                    value = if (axis == "X") x else y,
                    onValueChange = { value ->
                        if (value.length <= 5 && value.all(Char::isDigit)) {
                            if (axis == "X") x = value else y = value
                        }
                    },
                    label = { Text("$axis (px)") }, modifier = Modifier.weight(1f),
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(cancel) { Text(stringResource(R.string.cancel)) }
            TextButton(enabled = left != null && top != null, onClick = {
                if (left != null && top != null) {
                    apply(frame.place(style, left + bounds.width() / 2, top + bounds.height() / 2))
                }
            }) { Text(stringResource(R.string.apply)) }
        }
    }
}

@Composable
private fun LockScreenTest(style: WallpaperStyle, close: () -> Unit) {
    val context = LocalContext.current
    val active = remember { context.hasMeeqatLockWallpaper() }
    if (active) {
        LaunchedEffect(Unit) {
            val test = PositionTrial(style, SystemClock.elapsedRealtime() + 120_000)
            PositionTrial.current.value = test
            try {
                delay(120_000)
                close()
            } finally {
                PositionTrial.current.compareAndSet(test, null)
            }
        }
    }
    PositionPrompt(R.string.wall_test_title, close) {
        Text(stringResource(if (active) R.string.wall_testing else R.string.wall_test_setup))
        TextButton(close, Modifier.align(Alignment.End)) { Text(stringResource(R.string.close)) }
    }
}

@Composable
private fun PositionPrompt(title: Int, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f))
        .pointerInput(Unit) { detectTapGestures { close() } }
        .imePadding().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(24.dp), color = ObsidianCard, modifier = Modifier.widthIn(max = 380.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(title), style = MeeqatTypography.headlineSerif)
                content()
            }
        }
    }
}
