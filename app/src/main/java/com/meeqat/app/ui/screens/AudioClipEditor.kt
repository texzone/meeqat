package com.meeqat.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.ClipEdge
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.platform.audio.AudioWaveform
import com.meeqat.app.ui.Audition
import com.meeqat.app.ui.LocalSoundPreview
import com.meeqat.app.ui.theme.*
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun clipTime(ms: Long): String {
    val tenths = (ms + 50) / 100
    return "${tenths / 600}:${(tenths / 10 % 60).toString().padStart(2, '0')}.${tenths % 10}"
}

@Composable
internal fun AudioClipEditor(
    settings: AppSettings, sound: MeeqatSound, initial: ClipRange?,
    onClose: () -> Unit, onSave: (ClipRange) -> Unit, alarm: Boolean = false,
) {
    val context = LocalContext.current
    var total by remember { mutableLongStateOf(0L) }
    var peaks by remember { mutableStateOf<FloatArray?>(null) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(sound, settings.customAudioFilePath) {
        try {
            peaks = AudioWaveform.read(context, sound, settings.customAudioFilePath) { total = it }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            error = true
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        Column(Modifier.fillMaxSize().background(ObsidianDeep).safeDrawingPadding()
            .padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = ChampagneGold) }
                Text(stringResource(if (alarm) R.string.edit_alarm_clip else R.string.edit_clip), style = MeeqatTypography.headlineSerif, color = IvoryText)
            }
            if (total > 0L) {
                ClipControls(soundName(settings, sound, alarm), sound, settings.customAudioFilePath, total,
                    peaks, initial, onSave, loading = peaks == null && !error)
            } else if (error) {
                Text(stringResource(R.string.clip_error), color = IvoryText)
            } else CircularProgressIndicator()
        }
    }
}

@Composable
internal fun ClipControls(
    name: String, sound: MeeqatSound, path: String?, total: Long,
    peaks: FloatArray?, initial: ClipRange?, onSave: (ClipRange) -> Unit, loading: Boolean = false,
) {
    val player = LocalSoundPreview.current
    val scope = rememberCoroutineScope()
    val full = ClipRange(0, total)
    val original = initial?.takeIf { it.endMs <= total } ?: full
    var start by rememberSaveable { mutableLongStateOf(original.startMs) }
    var end by rememberSaveable { mutableLongStateOf(original.endMs) }
    val selection = ClipRange(start, end)
    var automatic by rememberSaveable { mutableStateOf(true) }
    var loop by rememberSaveable { mutableStateOf(false) }
    var zoomStart by rememberSaveable { mutableLongStateOf(0L) }
    var zoomEnd by rememberSaveable { mutableLongStateOf(total) }
    val window = ClipRange(minOf(zoomStart, start), maxOf(zoomEnd, end))
    val zoomed = window != full
    var pending by remember { mutableStateOf<Job?>(null) }
    var auditioned by remember { mutableStateOf<Pair<ClipEdge, ClipRange>?>(null) }
    var position by remember { mutableLongStateOf(start) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val playing = player?.playing == true
    val selectionPlaying = playing && player?.purpose == Audition.SELECTION

    fun stop() {
        pending?.cancel()
        auditioned = null
        player?.stop()
    }
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) stop() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }
    LaunchedEffect(playing, player?.range, player?.purpose) {
        if (player != null && playing) {
            while (player.playing) {
                position = player.positionMs.coerceIn(start, end)
                delay(33L)
            }
        }
    }

    fun listen(edge: ClipEdge, range: ClipRange) {
        val clip = range.audition(edge)
        position = clip.startMs
        player?.play(sound, path, clip = clip, kind = if (edge == ClipEdge.START) Audition.START else Audition.END)
    }
    fun adjust(edge: ClipEdge, ms: Long, released: Boolean) {
        val next = ClipRange(start, end).adjust(edge, ms, total)
        if (released && auditioned == (edge to next)) {
            auditioned = null
            return
        }
        auditioned = null
        start = next.startMs
        end = next.endMs
        pending?.cancel()
        player?.pause()
        position = if (edge == ClipEdge.START) start else end
        if (automatic) pending = scope.launch {
            // Coalesce successive moves. An explicit release plays the final boundary immediately.
            if (!released) {
                delay(180)
                auditioned = edge to next
            }
            listen(edge, next)
        }
    }
    fun playFrom(ms: Long) {
        pending?.cancel()
        position = ms.coerceIn(start, end - 1)
        player?.play(sound, path, clip = selection, kind = Audition.SELECTION, loop = loop,
            offsetMs = position - start)
    }
    Column(Modifier.widthIn(max = 580.dp).fillMaxWidth().fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MeeqatTypography.titleMedium, color = IvoryText,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.duration) + " · " + clipTime(selection.lengthMs),
                        style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                }
                IconButton(onClick = {
                    val bounds = if (zoomed) full else selection.zoomWindow(total)
                    zoomStart = bounds.startMs
                    zoomEnd = bounds.endMs
                }, enabled = zoomed || selection.zoomWindow(total) != full) {
                    Icon(if (zoomed) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                        stringResource(if (zoomed) R.string.clip_zoom_out else R.string.clip_zoom_in),
                        tint = if (zoomed || selection.zoomWindow(total) != full) ChampagneGold else MutedIvory.copy(alpha = .45f))
                }
                TextButton(onClick = {
                    stop()
                    zoomStart = 0
                    zoomEnd = total
                    start = 0
                    end = total
                    position = 0
                }, enabled = selection != full) { Text(stringResource(R.string.clip_reset)) }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                ClipWaveform(total, window, selection, position, peaks, ::adjust, ::playFrom)
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.clip_drag), color = MutedIvory, style = MeeqatTypography.bodyMedium)
            // Start and end controls follow the physical positions on the timeline.
            val edges = if (LocalLayoutDirection.current == LayoutDirection.Rtl)
                ClipEdge.entries.reversed() else ClipEdge.entries
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (edge in edges) {
                    val first = edge == ClipEdge.START
                    val current = if (first) start else end
                    val purpose = if (first) Audition.START else Audition.END
                    val active = playing && player?.purpose == purpose
                    val left = if (first) 0L else start + minOf(ClipRange.MIN_CLIP_MS, total)
                    val right = if (first) end - minOf(ClipRange.MIN_CLIP_MS, total) else total
                    EdgePanel(edge, current, left, right, active,
                        move = { adjust(edge, it, true) },
                        audition = {
                            pending?.cancel()
                            if (active) stop() else listen(edge, selection)
                        })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton({ stop(); position = start }) {
                    Icon(Icons.Rounded.Replay, stringResource(R.string.clip_rewind), tint = IvoryText)
                }
                FilledTonalButton(modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                    onClick = {
                        pending?.cancel()
                        when {
                            selectionPlaying -> player?.pause()
                            player?.purpose == Audition.SELECTION && player.range == selection -> player.resume()
                            else -> playFrom(start)
                        }
                    }) {
                    Icon(if (selectionPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (selectionPlaying) R.string.clip_pause else R.string.clip_play))
                }
                IconToggleButton(checked = loop, modifier = Modifier.background(
                    if (loop) ObsidianElevated else Color.Transparent, RoundedCornerShape(18.dp)),
                    onCheckedChange = {
                    loop = it
                    if (player?.purpose == Audition.SELECTION) player.setLoop(it)
                }) { Icon(Icons.Rounded.Repeat, stringResource(R.string.clip_loop),
                    tint = if (loop) ChampagneGold else MutedIvory) }
            }
            if (player?.failed == true) Text(stringResource(R.string.clip_error), color = ChampagneGold)
            ToggleSetting(stringResource(R.string.clip_auto), automatic, stringResource(R.string.clip_auto_hint)) {
                automatic = it
                if (!it && player?.purpose != Audition.SELECTION) stop()
                pending?.cancel()
            }
        }
        Button(onClick = { stop(); onSave(selection) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 50.dp)) {
            Text(stringResource(R.string.clip_save) + " · " + clipTime(selection.lengthMs))
        }
    }
}

@Composable
private fun RowScope.EdgePanel(
    edge: ClipEdge, current: Long, min: Long, max: Long, active: Boolean,
    move: (Long) -> Unit, audition: () -> Unit,
) {
    val first = edge == ClipEdge.START
    val label = stringResource(if (first) R.string.start else R.string.end)
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.weight(1f).background(ObsidianCard, shape)
        .border(1.dp, if (active) ChampagneGold else SubtleBorder, shape).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MeeqatTypography.labelMedium, color = MutedIvory)
        Text(clipTime(current), style = MeeqatTypography.tabularTime, fontSize = 24.sp,
            color = ChampagneGold, modifier = Modifier.testTag("clip-${edge.name}"))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                val colors = IconButtonDefaults.iconButtonColors(contentColor = IvoryText, disabledContentColor = MutedIvory.copy(alpha = .3f))
                IconButton({ move(current - ClipRange.STEP_MS) }, enabled = current > min, colors = colors) {
                    Icon(Icons.Rounded.Remove, "$label −0.1")
                }
                Text("0.1 s", color = MutedIvory, style = MeeqatTypography.labelMedium)
                IconButton({ move(current + ClipRange.STEP_MS) }, enabled = current < max, colors = colors) {
                    Icon(Icons.Rounded.Add, "$label +0.1")
                }
            }
        }
        OutlinedButton(onClick = audition, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp)) {
            Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(when {
                active -> R.string.stop_audio
                first -> R.string.clip_start
                else -> R.string.clip_end
            }))
        }
    }
}

@Composable
private fun ClipWaveform(
    total: Long, window: ClipRange, range: ClipRange, position: Long, peaks: FloatArray?,
    adjust: (ClipEdge, Long, Boolean) -> Unit, playFrom: (Long) -> Unit,
) {
    val latest by rememberUpdatedState(range)
    val update by rememberUpdatedState(adjust)
    val jump by rememberUpdatedState(playFrom)
    val description = stringResource(R.string.clip_drag)
    Column(Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(20.dp)).padding(vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clipTime(window.startMs), color = MutedIvory, style = MeeqatTypography.labelMedium)
            Text(clipTime(position), color = IvoryText, style = MeeqatTypography.tabularTime, fontSize = 17.sp)
            Text(clipTime(window.endMs), color = MutedIvory, style = MeeqatTypography.labelMedium)
        }
        Canvas(Modifier.fillMaxWidth().height(132.dp).systemGestureExclusion().testTag("clipWaveform")
            .semantics { contentDescription = description }
            .pointerInput(total, window) {
                val margin = 30.dp.toPx()
                val hit = 26.dp.toPx()
                val width = (size.width - 2 * margin).coerceAtLeast(1f)
                fun time(x: Float) = (window.startMs + ((x - margin) / width * window.lengthMs).roundToLong())
                    .coerceIn(window.startMs, window.endMs)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val x = down.position.x
                    val a = margin + width * (latest.startMs - window.startMs) / window.lengthMs
                    val b = margin + width * (latest.endMs - window.startMs) / window.lengthMs
                    val inside = minOf((b - a) / 4, 10.dp.toPx())
                    val edge = when {
                        x <= a + inside -> ClipEdge.START
                        x >= b - inside -> ClipEdge.END
                        else -> null
                    }
                    down.consume()
                    val handle = if (edge == ClipEdge.START) a else b
                    val offset = if (edge != null && abs(x - handle) < hit) x - handle else 0f
                    var target = time(x - offset)
                    val finished = drag(down.id) { change ->
                        change.consume()
                        target = time(change.position.x - offset)
                        if (edge != null) update(edge, target, false)
                    }
                    if (finished) {
                        if (edge == null) jump(target) else update(edge, target, true)
                    }
                }
            }) {
            val margin = 30.dp.toPx()
            val width = size.width - margin * 2
            fun x(ms: Long) = margin + width * (ms - window.startMs) / window.lengthMs
            val left = x(range.startMs)
            val right = x(range.endMs)
            val height = size.height
            val inset = 8.dp.toPx()
            val accent = ChampagneGold
            drawRect(accent.copy(alpha = .10f), Offset(left, inset), Size(right - left, height - 2 * inset))
            val bars = (width / 3.dp.toPx()).toInt().coerceAtLeast(1)
            for (i in 0 until bars) {
                val px = margin + width * (i + .5f) / bars
                var amplitude = 0f
                if (peaks != null) {
                    fun bin(bar: Int) = ((window.startMs + window.lengthMs * bar.toDouble() / bars) * peaks.size / total)
                        .roundToInt().coerceIn(0, peaks.lastIndex)
                    val from = bin(i)
                    val to = maxOf(from + 1, bin(i + 1))
                    for (j in from until to) amplitude += peaks[j]
                    amplitude = (1.2f * amplitude / (to - from)).coerceAtMost(1f)
                }
                val half = maxOf(1.dp.toPx(), amplitude * height * .37f)
                drawLine(if (px in left..right) accent else Color(0xff444d68),
                    Offset(px, center.y - half), Offset(px, center.y + half), 1.8.dp.toPx(), StrokeCap.Round)
            }
            for (px in listOf(left, right)) {
                val grip = 17.dp.toPx()
                val start = if (px == left) px - grip else px
                drawRoundRect(accent, Offset(start, inset), Size(grip, height - 2 * inset), CornerRadius(5.dp.toPx()))
                drawLine(ObsidianDeep, Offset(start + grip / 2, center.y - 10.dp.toPx()),
                    Offset(start + grip / 2, center.y + 10.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
            val cursor = x(position.coerceIn(range.startMs, range.endMs))
            drawLine(IvoryText, Offset(cursor, inset), Offset(cursor, height - inset), 2.dp.toPx())
            drawCircle(IvoryText, 4.dp.toPx(), Offset(cursor, inset))
        }
    }
}
