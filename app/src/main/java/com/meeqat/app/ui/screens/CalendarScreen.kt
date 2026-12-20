package com.meeqat.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.meeqat.app.R
import com.meeqat.app.data.export.CalendarExporter
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.TIMETABLE_MONTHS
import com.meeqat.app.domain.prayer.TimetableDay
import com.meeqat.app.domain.prayer.timetableDays
import com.meeqat.app.locationLabel
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class MonthScheduleBlock(
    val ym: YearMonth,
    val title: String,
    val hasRamadan: Boolean,
    val rows: List<TimetableDay>,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(
    settings: AppSettings,
    onExportCsv: ((PrayerType) -> String, (File) -> Unit) -> Unit,
    onExportPdf: ((PrayerType) -> String, (File) -> Unit) -> Unit,
    onSyncCalendar: (Set<PrayerType>, Int, Int?, (PrayerType) -> String) -> Unit,
    onRemoveCalendar: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val zone = settings.location.zoneId
    val today = remember(zone) { LocalDate.now(zone) }
    val startMonth = remember(today) { YearMonth.from(today) }
    val locale = LocalConfiguration.current.locales[0]
    val is24h = DateFormat.is24HourFormat(context)
    val shortFmt = remember(zone, is24h, locale) {
        DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm", locale).withZone(zone)
    }

    val prayerNameResolver: (PrayerType) -> String = { p ->
        settings.customNameOrNull(p) ?: context.getString(p.labelRes)
    }

    // Compute 13 months off the main thread on Dispatchers.Default for zero frame drops
    var monthBlocks by remember(startMonth, settings, locale) { mutableStateOf<List<MonthScheduleBlock>?>(null) }
    LaunchedEffect(startMonth, settings, locale) {
        monthBlocks = withContext(Dispatchers.Default) {
            val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
            List(TIMETABLE_MONTHS) { mOffset ->
                val ym = startMonth.plusMonths(mOffset.toLong())
                val rows = timetableDays(ym, settings, locale)
                MonthScheduleBlock(
                    ym = ym,
                    title = ym.atDay(1).format(monthFmt),
                    hasRamadan = rows.any { it.isRamadan },
                    rows = rows,
                )
            }
        }
    }

    var showSyncSheet by remember { mutableStateOf(false) }

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_times)))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        stickyHeader {
            Row(
                modifier = Modifier.fillMaxWidth().background(ObsidianDeep).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = ChampagneGold)
                }
                Text(stringResource(R.string.timetable_title), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.months_13) + " · ${LocalContext.current.locationLabel(settings.location)}",
                    style = MeeqatTypography.labelSmall,
                    color = ChampagneGold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onExportCsv(prayerNameResolver) { shareFile(it, "text/csv") } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", color = IvoryText, style = MeeqatTypography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onExportPdf(prayerNameResolver) { shareFile(it, "application/pdf") } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", color = IvoryText, style = MeeqatTypography.labelSmall)
                    }
                    Button(
                        onClick = { showSyncSheet = true },
                        modifier = Modifier.weight(1.3f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sync), style = MeeqatTypography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        val readyBlocks = monthBlocks
        if (readyBlocks == null) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = ChampagneGold)
                }
            }
        } else {
            items(readyBlocks, key = { it.ym.toString() }) { block ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(ObsidianCard)
                        .border(1.dp, if (block.hasRamadan) ChampagneGold.copy(alpha = 0.5f) else SubtleBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(block.title, Modifier.weight(1f), style = MeeqatTypography.headlineSerif,
                            fontSize = 22.sp, color = IvoryText)
                        if (block.hasRamadan) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(ChampagneGold.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(stringResource(R.string.ramadan), style = MeeqatTypography.labelSmall, color = ChampagneGold)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                        val dayWidth = 29.dp * scale
                        val hijriWidth = 39.dp * scale
                        val tableWidth = maxOf(maxWidth, 298.dp * scale)
                        val numberStyle = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum", letterSpacing = 0.sp)
                        Column(Modifier.horizontalScroll(rememberScrollState()).width(tableWidth)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianElevated)
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                            ) {
                                Text(stringResource(R.string.day), style = numberStyle, color = MutedIvory,
                                    modifier = Modifier.width(dayWidth), textAlign = TextAlign.Center)
                                Text(stringResource(R.string.hijri_day), style = numberStyle, color = ChampagneGold,
                                    modifier = Modifier.width(hijriWidth), textAlign = TextAlign.Center)
                                PrayerType.dailyPrayers.forEach { p ->
                                    Text(
                                        text = prayerNameResolver(p).take(4),
                                        style = numberStyle,
                                        color = MutedIvory,
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            block.rows.forEach { day ->
                                day.hijriHeading?.let { heading ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(heading, style = MeeqatTypography.labelSmall, color = ChampagneGold)
                                        HorizontalDivider(Modifier.weight(1f), color = ChampagneGold.copy(alpha = 0.3f))
                                    }
                                }
                                val isToday = day.date == today
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                isToday -> ChampagneGold.copy(alpha = 0.18f)
                                                day.isRamadan -> Color(0x12DFC086)
                                                else -> Color.Transparent
                                            },
                                        )
                                        .padding(vertical = 5.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = day.date.dayOfMonth.toString(),
                                        style = numberStyle,
                                        color = if (isToday) ChampagneGold else MutedIvory,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.width(dayWidth),
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = day.hijri.day.toString(),
                                        style = numberStyle,
                                        color = ChampagneGold,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.width(hijriWidth),
                                        textAlign = TextAlign.Center,
                                    )
                                    PrayerType.dailyPrayers.forEach { p ->
                                        Text(
                                            text = shortFmt.format(day.times.timeFor(p)),
                                            style = numberStyle,
                                            color = if (isToday) ChampagneGold else IvoryText.copy(alpha = 0.88f),
                                            modifier = Modifier.weight(1f),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSyncSheet) {
        CalendarSyncSheet(
            prayerNameResolver = prayerNameResolver,
            onSync = { prayers, monthsCount, alertMin ->
                onSyncCalendar(prayers, monthsCount, alertMin, prayerNameResolver)
                showSyncSheet = false
            },
            onRemove = {
                onRemoveCalendar()
                showSyncSheet = false
            },
            onDismiss = { showSyncSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CalendarSyncSheet(
    prayerNameResolver: (PrayerType) -> String,
    onSync: (Set<PrayerType>, Int, Int?) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedPrayers by remember { mutableStateOf(PrayerType.obligatoryPrayers.toSet()) }
    var monthsAhead by remember { mutableIntStateOf(3) }
    var addAlert by remember { mutableStateOf(false) }
    var alertMin by remember { mutableIntStateOf(10) }

    val hasCalPerms = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) {
            onSync(selectedPrayers, monthsAhead, if (addAlert) alertMin else null)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ObsidianCard) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.calendar_sync), style = MeeqatTypography.headlineSerif, color = IvoryText)
            Text(
                text = stringResource(R.string.calendar_info),
                style = MeeqatTypography.labelSmall,
                color = MutedIvory,
            )

            PrayerType.dailyPrayers.forEach { p ->
                val checked = p in selectedPrayers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selectedPrayers = if (checked) selectedPrayers - p else selectedPrayers + p
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(prayerNameResolver(p), modifier = Modifier.weight(1f), style = MeeqatTypography.bodyMedium, color = IvoryText)
                    Icon(
                        imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (checked) ChampagneGold else MutedIvory,
                    )
                }
            }

            HorizontalDivider(color = SubtleBorder)
            Text(stringResource(R.string.duration), style = MeeqatTypography.labelMedium, color = IvoryText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 6, 12).forEach { m ->
                    FilterChip(
                        selected = monthsAhead == m,
                        onClick = { monthsAhead = m },
                        label = { Text(stringResource(R.string.months, m)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                    )
                }
            }

            ToggleSetting(stringResource(R.string.calendar_reminder), addAlert, stringResource(R.string.reminder_early, alertMin)) { addAlert = it }

            Button(
                onClick = {
                    if (hasCalPerms()) {
                        onSync(selectedPrayers, monthsAhead, if (addAlert) alertMin else null)
                    } else {
                        permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                    }
                },
                enabled = selectedPrayers.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
            ) {
                Text(stringResource(R.string.add_calendar), fontWeight = FontWeight.Bold)
            }

            if (hasCalPerms() && CalendarExporter.hasDedicatedCalendar(context)) {
                OutlinedButton(
                    onClick = onRemove,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE07A5F)),
                ) {
                    Text(stringResource(R.string.remove_calendar), color = Color(0xFFE07A5F))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
