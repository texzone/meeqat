package com.meeqat.app.ui.screens

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meeqat.app.R
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.data.updater.NightSkyStore
import com.meeqat.app.data.updater.SkyAlbum
import com.meeqat.app.platform.wallpaper.wallpaperStyles
import com.meeqat.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun NightSkyGallery(
    draft: List<NightSky>,
    onClose: () -> Unit,
    allowRotation: Boolean = true,
    onChoose: (List<NightSky>) -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { NightSkyStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<List<NightSky>>(emptyList()) }
    var inUse by remember { mutableStateOf(draft) }
    val failedAlbums = remember { mutableStateListOf<SkyAlbum>() }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(attempt) {
        failed = false
        loading = true
        try {
            val alarmSky = SettingsRepository(context.applicationContext).getCurrent().alarmSky
            inUse = draft + context.wallpaperStyles().first().skies + NightSky.entries.filter { it.asset.name == alarmSky }
            installed = store.installed()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    fun choose(skies: List<NightSky>) {
        if (loading || progress != null || skies.isEmpty()) return
        val missing = skies.filterNot { it in installed }
        if (missing.isEmpty()) {
            onChoose(skies)
            return
        }
        val total = missing.sumOf { it.asset.bytes }
        scope.launch {
            failed = false
            progress = 0f
            var completed = 0L
            try {
                for (sky in missing) {
                    store.download(sky) { fraction ->
                        progress = (completed + fraction * sky.asset.bytes) / total
                    }
                    completed += sky.asset.bytes
                    installed = installed + sky
                }
                onChoose(skies)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            } finally {
                progress = null
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        SkyPicker(draft, installed, inUse, loading, failed || failedAlbums.isNotEmpty(), progress,
            onClose, { failedAlbums.clear(); attempt++ }, ::choose, allowRotation = allowRotation, preview = { sky ->
                var bitmap by remember(sky) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(sky, attempt) {
                    if (bitmap == null && sky.album !in failedAlbums) {
                        try {
                            bitmap = store.preview(sky)
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            if (sky.album !in failedAlbums) failedAlbums.add(sky.album)
                        }
                    }
                }
                bitmap
            }) { sky ->
            scope.launch {
                loading = true
                try {
                    store.remove(sky)
                    installed = installed - sky
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                } finally {
                    loading = false
                }
            }
        }
    }
}

@Composable
internal fun SkyPicker(
    draft: List<NightSky>, installed: List<NightSky>, inUse: List<NightSky>,
    loading: Boolean, failed: Boolean, progress: Float?, onClose: () -> Unit, retry: () -> Unit,
    choose: (List<NightSky>) -> Unit, preview: @Composable (NightSky) -> Bitmap?,
    allowRotation: Boolean = true, remove: (NightSky) -> Unit,
) {
    val context = LocalContext.current
    var rotating by rememberSaveable { mutableStateOf(draft.size > 1) }
    var choices by rememberSaveable { mutableStateOf<List<NightSky>>(draft.toList()) }
    var album by rememberSaveable { mutableStateOf<SkyAlbum?>(null) }
    var localOnly by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    LaunchedEffect(album, localOnly) { grid.scrollToItem(0) }
    val selected = if (rotating) choices.toList() else choices.take(1)
    val visible = if (localOnly) installed else album?.skies ?: NightSky.entries
    val missingBytes = selected.filterNot { it in installed }.sumOf { it.asset.bytes }
    val idle = !loading && progress == null
    val valid = if (rotating) selected.size >= 2 else selected.isNotEmpty()
    val allChecked = visible.isNotEmpty() && selected.containsAll(visible)
    val hint = stringResource(if (rotating) R.string.sky_choose_many else R.string.sky_choose_one)

    Column(Modifier.fillMaxSize().background(ObsidianDeep).safeDrawingPadding()
        .padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.wall_skies), Modifier.weight(1f),
                style = MeeqatTypography.headlineSerif, color = IvoryText)
            IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = ChampagneGold) }
        }
        if (!allowRotation) {
            Text(hint, style = MeeqatTypography.bodyMedium, color = MutedIvory)
        } else Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ObsidianCard)
            .toggleable(rotating, enabled = idle, role = Role.Checkbox) { rotating = it }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Checkbox(rotating, onCheckedChange = null, enabled = idle)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.sky_rotation), style = MeeqatTypography.titleMedium, color = IvoryText)
                Text(hint, style = MeeqatTypography.labelMedium, color = MutedIvory)
            }
            if (rotating && choices.size >= 2) {
                OutlinedButton(
                    onClick = {
                        val next = choices.shuffled().toMutableList()
                        if (next == choices) {
                            val tmp = next[0]
                            next[0] = next[1]
                            next[1] = tmp
                        }
                        choices = next
                    },
                    enabled = idle,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.sky_randomize), style = MeeqatTypography.labelMedium)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                val name = when {
                    localOnly -> R.string.sky_local
                    else -> album?.label ?: R.string.sky_all
                }
                OutlinedButton({ menuOpen = true }, Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Rounded.Collections, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(name) + " · " + visible.size, Modifier.weight(1f))
                    Icon(Icons.Rounded.ArrowDropDown, null)
                }
                DropdownMenu(menuOpen, { menuOpen = false }) {
                    fun filter(group: SkyAlbum? = null, local: Boolean = false) {
                        album = group
                        localOnly = local
                        menuOpen = false
                    }
                    DropdownMenuItem({ Text(stringResource(R.string.sky_all)) }, { filter() })
                    DropdownMenuItem({ Text(stringResource(R.string.sky_local) + " · " + installed.size) },
                        { filter(local = true) }, enabled = installed.isNotEmpty())
                    HorizontalDivider()
                    SkyAlbum.entries.forEach { group ->
                        DropdownMenuItem({ Text(stringResource(group.label)) }, { filter(group) },
                            trailingIcon = {
                                if (album == group) Icon(Icons.Rounded.Check, null)
                            })
                    }
                }
            }
            if (rotating && visible.isNotEmpty()) {
                TextButton({
                    choices = if (allChecked) choices - visible.toSet() else (choices + visible).distinct()
                }, enabled = idle, contentPadding = PaddingValues(horizontal = 5.dp)) {
                    Text(stringResource(if (allChecked) R.string.sky_clear else R.string.sky_select_all))
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.download_error), Modifier.weight(1f), color = ChampagneGold)
                TextButton(retry, enabled = idle) { Text(stringResource(R.string.sky_retry)) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(138.dp), state = grid, modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.sky_empty), color = MutedIvory)
            }
            items(visible, key = { it.asset.name }) { sky ->
                val local = sky in installed
                val index = selected.indexOf(sky)
                SkyCard(sky, preview(sky), failed, local, index, rotating, idle, local && sky !in inUse && index < 0,
                    onClick = {
                        choices = when {
                            !rotating -> listOf(sky)
                            index >= 0 -> choices - sky
                            else -> choices + sky
                        }
                    },
                    remove = {
                        if (installed.size == 1) localOnly = false
                        remove(sky)
                    })
            }
        }
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        val action = when {
            progress != null -> stringResource(R.string.downloading) + " " + (progress * 100).toInt() + "%"
            rotating -> stringResource(R.string.sky_use_selected, selected.size)
            else -> stringResource(R.string.sky_use)
        }
        Button({ choose(selected) }, Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 50.dp),
            enabled = idle && valid) {
            if (progress == null && missingBytes > 0) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(if (progress == null && missingBytes > 0) {
                action + " · " + Formatter.formatShortFileSize(context, missingBytes)
            } else action)
        }
    }
}

@Composable
private fun SkyCard(
    sky: NightSky, bitmap: Bitmap?, failed: Boolean, local: Boolean, index: Int, rotating: Boolean, enabled: Boolean,
    removable: Boolean, onClick: () -> Unit, remove: () -> Unit,
) {
    val preview = remember(bitmap) { bitmap?.asImageBitmap() }
    val selected = index >= 0
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(.65f).clip(shape).background(ObsidianCard)
        .border(if (selected) 2.dp else 1.dp, if (selected) ChampagneGold else SubtleBorder, shape)
        .toggleable(selected, enabled = enabled, role = if (rotating) Role.Checkbox else Role.RadioButton) { onClick() }) {
        if (preview != null) Image(preview, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High)
        if (preview == null && !failed) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0.52f to Color.Transparent, 1f to Color.Black.copy(alpha = .97f),
        )))
        Row(Modifier.align(Alignment.TopStart).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (rotating) {
                Checkbox(selected, onCheckedChange = null, modifier = Modifier.background(GlassSurface, RoundedCornerShape(5.dp)))
                if (selected) Text((index + 1).toString(), color = ChampagneGold, style = MeeqatTypography.titleMedium)
            } else if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = ChampagneGold)
        }
        if (removable) {
            IconButton(remove, Modifier.align(Alignment.TopEnd), enabled = enabled) {
                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete) + " " + stringResource(sky.label),
                    tint = IvoryText, modifier = Modifier.background(GlassSurface, CircleShape).padding(7.dp).size(19.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(stringResource(sky.label), color = IvoryText, style = MeeqatTypography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(if (local) Icons.Rounded.OfflinePin else Icons.Rounded.Download, null,
                    Modifier.size(16.dp), tint = ChampagneGold)
                Text(if (local) stringResource(R.string.sky_local)
                    else Formatter.formatShortFileSize(LocalContext.current, sky.asset.bytes),
                    color = ChampagneGold, style = MeeqatTypography.labelMedium)
            }
        }
    }
}
