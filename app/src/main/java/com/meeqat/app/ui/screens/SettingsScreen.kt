package com.meeqat.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.BuildConfig
import com.meeqat.app.R
import com.meeqat.app.data.updater.GitHubReleaseClient
import com.meeqat.app.data.updater.GitHubReleaseInfo
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.ui.ReliabilityStatus
import com.meeqat.app.ui.UpdaterUiState
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    reliability: ReliabilityStatus,
    updaterState: UpdaterUiState,
    hasSavedToken: Boolean,
    focusUpdates: Boolean,
    onRefreshReliability: () -> Unit,
    onOpenLocation: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpdatePrayerNotification: (PrayerType, (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
    onToggleSilentMode: (Boolean) -> Unit,
    onPreviewSound: (MeeqatSound) -> Unit,
    onImportCustomAudio: (Uri) -> Unit,
    onSetLanguage: (String?) -> Unit,
    onTestAlarm5s: () -> Unit,
    onTestAthan5s: () -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onCheckUpdatesNow: (String?) -> Unit,
    onDownloadUpdate: (GitHubReleaseInfo) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { onRefreshReliability() }
    LaunchedEffect(focusUpdates) {
        if (focusUpdates) listState.animateScrollToItem(2)
    }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshReliability()
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomAudio(uri)
    }

    var repoDraft by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var patDraft by remember { mutableStateOf("") }
    var expandedPrayer by remember { mutableStateOf<PrayerType?>(null) }

    // Debounced local map for custom prayer names so fast typing never jumps the cursor or storms ScheduleCoordinator
    val customNameDrafts = remember {
        mutableStateMapOf<PrayerType, String>().apply {
            PrayerType.entries.forEach { p -> put(p, settings.customNames[p].orEmpty()) }
        }
    }
    val draftSnapshot = customNameDrafts.toMap()
    LaunchedEffect(draftSnapshot) {
        val currentStored = PrayerType.entries.associateWith { settings.customNames[it].orEmpty() }
        if (draftSnapshot != currentStored) {
            delay(550L)
            onUpdateSettings { curr ->
                val cleaned = buildMap {
                    draftSnapshot.forEach { (p, v) -> if (v.isNotBlank()) put(p, v.trim()) }
                }
                curr.copy(customNames = cleaned)
            }
        }
    }

    val activeLanguageTag = remember(AppCompatDelegate.getApplicationLocales()) {
        AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').ifBlank { null }
    }

    val oemManufacturer = remember { Build.MANUFACTURER.orEmpty() }
    val oemHint = remember(oemManufacturer) {
        when {
            oemManufacturer.contains("samsung", true) ->
                "Samsung: Settings → Battery → Background usage limits → Never sleeping apps → add Meeqat."
            oemManufacturer.contains("xiaomi", true) || oemManufacturer.contains("redmi", true) || oemManufacturer.contains("poco", true) ->
                "Xiaomi/HyperOS: App info → Autostart ON + Battery saver → No restrictions."
            oemManufacturer.contains("oneplus", true) || oemManufacturer.contains("oppo", true) || oemManufacturer.contains("realme", true) ->
                "OnePlus/OPPO: App info → Battery usage → Allow background activity & Allow auto-launch."
            oemManufacturer.contains("huawei", true) || oemManufacturer.contains("honor", true) ->
                "Huawei/Honor: Settings → Battery → App launch → Manage manually (all 3 toggles ON)."
            oemManufacturer.contains("vivo", true) ->
                "Vivo: Battery → High background power consumption → enable Meeqat."
            else ->
                "Pixel / AOSP: Disabling Battery Optimization above ensures reliable Doze delivery."
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .navigationBarsPadding()
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(stringResource(R.string.settings), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
                    Text("Meeqat v${BuildConfig.VERSION_NAME}", style = MeeqatTypography.labelSmall, color = ChampagneGold)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = IvoryText)
                }
            }
        }

        // 1. Reliability Health Check
        item {
            SettingsCard(
                title = stringResource(R.string.reliability_title),
                subtitle = "Guarantee alarms & Athan survive Doze, reboots & OEM battery managers",
            ) {
                HealthRow(
                    label = "Notifications Permission",
                    ok = reliability.notificationsGranted,
                    actionLabel = "Grant",
                    onFix = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                HealthRow(
                    label = "Exact Alarms Permission",
                    ok = reliability.exactAlarmsGranted,
                    actionLabel = "Enable",
                    onFix = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }
                        }
                    },
                )
                HealthRow(
                    label = "Lock-Screen Full-Screen Alarm UI",
                    ok = reliability.fullScreenIntentGranted,
                    actionLabel = "Allow",
                    onFix = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }
                        }
                    },
                )
                HealthRow(
                    label = "Unrestricted Battery (Doze Exemption)",
                    ok = reliability.ignoringBatteryOptimizations,
                    actionLabel = "Exempt",
                    onFix = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        }
                    },
                )
                Text(oemHint, style = MeeqatTypography.labelSmall, color = MutedIvory)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onTestAlarm5s,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
                    ) {
                        Text("Test Alarm (5s)", color = ChampagneGold, style = MeeqatTypography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onTestAthan5s,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                    ) {
                        Text("Test Athan (5s)", color = IvoryText, style = MeeqatTypography.labelSmall)
                    }
                }
            }
        }

        // 2. GitHub Releases Self-Updater
        item {
            SettingsCard(
                title = stringResource(R.string.updates_title),
                subtitle = "HTTPS-only allowlist (api.github.com). Supports public & private repos.",
                highlight = focusUpdates || !settings.availableUpdateTag.isNullOrBlank(),
            ) {
                OutlinedTextField(
                    value = repoDraft,
                    onValueChange = { repoDraft = it },
                    label = { Text("GitHub Repository (owner/repo)") },
                    placeholder = { Text("username/meeqat-android") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onCheckUpdatesNow(repoDraft.trim()) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check Releases", fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = patDraft,
                    onValueChange = { patDraft = it },
                    label = { Text(if (hasSavedToken) "Private Repo Token (Encrypted & Saved)" else "Optional Fine-Grained GitHub PAT (Private Repo)") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onSaveGithubToken(patDraft)
                        patDraft = ""
                    }) {
                        Text("Save Encrypted Token", color = ChampagneGold)
                    }
                    if (hasSavedToken) {
                        TextButton(onClick = { onSaveGithubToken("") }) {
                            Text("Clear Token", color = Color(0xFFE07A5F))
                        }
                    }
                }

                Text("Background Release Check", style = MeeqatTypography.labelMedium, color = IvoryText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UpdateCheckInterval.entries.forEach { interval ->
                        FilterChip(
                            selected = settings.updateCheckInterval == interval,
                            onClick = { onUpdateSettings { it.copy(updateCheckInterval = interval) } },
                            label = { Text(interval.label, style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Check on unmetered Wi-Fi only", style = MeeqatTypography.bodyMedium, color = IvoryText)
                    Switch(
                        checked = settings.updateWifiOnly,
                        onCheckedChange = { wifi -> onUpdateSettings { it.copy(updateWifiOnly = wifi) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold),
                    )
                }

                when (updaterState) {
                    UpdaterUiState.Idle -> Unit
                    UpdaterUiState.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ChampagneGold, strokeWidth = 2.dp)
                        Text("Checking GitHub Releases…", style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    }
                    is UpdaterUiState.UpToDate -> Text(
                        text = "Up to date (latest release: ${updaterState.latestTag})",
                        style = MeeqatTypography.bodyMedium,
                        color = Color(0xFF7FD1AE),
                    )
                    is UpdaterUiState.Error -> Text(
                        text = updaterState.message,
                        style = MeeqatTypography.labelSmall,
                        color = Color(0xFFE07A5F),
                    )
                    is UpdaterUiState.Available -> {
                        val rel = updaterState.release
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianElevated)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Update Available: ${rel.tagName}", style = MeeqatTypography.titleMedium, color = ChampagneGold)
                            if (rel.body.isNotBlank()) {
                                Text(rel.body.take(360), style = MeeqatTypography.labelSmall, color = MutedIvory)
                            }
                            Button(
                                onClick = { onDownloadUpdate(rel) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download & Verify APK", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    is UpdaterUiState.Downloading -> {
                        val pct = if (updaterState.totalBytes > 0L) {
                            (updaterState.downloadedBytes.toFloat() / updaterState.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Text(
                            text = "Downloading ${updaterState.release.tagName}… ${(pct * 100).toInt()}%",
                            style = MeeqatTypography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = ChampagneGold,
                        )
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = ChampagneGold,
                        )
                    }
                    is UpdaterUiState.ReadyToInstall -> {
                        val canInstall = reliability.canInstallUnknownApps
                        Text(
                            text = if (updaterState.sha256Verified) {
                                "SHA-256 checksum & APK package verified."
                            } else {
                                "APK package verified (no .sha256 asset was attached to this release)."
                            },
                            style = MeeqatTypography.labelSmall,
                            color = if (updaterState.sha256Verified) Color(0xFF7FD1AE) else Color(0xFFF0B45B),
                        )
                        Button(
                            onClick = {
                                if (!canInstall) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            },
                                        )
                                    }
                                } else {
                                    val installIntent = GitHubReleaseClient.buildInstallIntent(context, updaterState.apkFile)
                                    runCatching { context.startActivity(installIntent) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (canInstall) "Install ${updaterState.release.tagName}" else "Allow Install Unknown Apps",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // 3. Prayer Calculation
        item {
            SettingsCard(title = stringResource(R.string.calculation_title), subtitle = "On-device Adhan astronomical engine") {
                OutlinedButton(
                    onClick = onOpenLocation,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                ) {
                    Text("${stringResource(R.string.location)}: ${settings.location.name}", color = IvoryText)
                }

                Text("Calculation Method", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CalculationMethodOption.entries.forEach { method ->
                        FilterChip(
                            selected = settings.calculationMethod == method,
                            onClick = { onUpdateSettings { it.copy(calculationMethod = method) } },
                            label = { Text(stringResource(method.labelRes), style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }

                Text("Asr Juristic Method (Madhab)", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MadhabOption.entries.forEach { m ->
                        FilterChip(
                            selected = settings.madhab == m,
                            onClick = { onUpdateSettings { it.copy(madhab = m) } },
                            label = { Text(stringResource(m.labelRes), style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }

                val recommendedLat = HighLatitudeOption.recommendedFor(settings.location.latitude)
                Text(
                    text = "High-Latitude Rule (Recommended: ${stringResource(recommendedLat.labelRes)})",
                    style = MeeqatTypography.labelMedium,
                    color = ChampagneGold,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HighLatitudeOption.entries.forEach { rule ->
                        FilterChip(
                            selected = settings.highLatitudeRule == rule,
                            onClick = { onUpdateSettings { it.copy(highLatitudeRule = rule) } },
                            label = { Text(stringResource(rule.labelRes), style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }
            }
        }

        // 4. Audio & Per-Prayer Notifications
        item {
            SettingsCard(
                title = stringResource(R.string.audio_notifications_title),
                subtitle = "Verified CC0 human Athan recitations, clean-room chimes, or import from device",
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Silent Mode (Notify without Audio)", style = MeeqatTypography.bodyMedium, color = IvoryText)
                    Switch(
                        checked = settings.isSilentMode,
                        onCheckedChange = onToggleSilentMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("High-Reliability Athan Timing", style = MeeqatTypography.bodyMedium, color = IvoryText)
                        Text("Uses AlarmClock priority for Athan notifications on aggressive OEMs", style = MeeqatTypography.labelSmall, color = MutedIvory)
                    }
                    Switch(
                        checked = settings.highReliabilityAthan,
                        onCheckedChange = { on -> onUpdateSettings { it.copy(highReliabilityAthan = on) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold),
                    )
                }

                Text("Alert Sound (tap to preview)", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MeeqatSound.entries.forEach { s ->
                        val title = if (s == MeeqatSound.CUSTOM_IMPORTED && !settings.customAudioDisplayName.isNullOrBlank()) {
                            "Custom: ${settings.customAudioDisplayName}"
                        } else {
                            stringResource(s.labelRes)
                        }
                        FilterChip(
                            selected = settings.selectedSound == s,
                            onClick = {
                                onUpdateSettings { it.copy(selectedSound = s) }
                                onPreviewSound(s)
                            },
                            label = { Text(title, style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }

                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Custom Athan Audio from Device", color = IvoryText, style = MeeqatTypography.labelLarge)
                }

                Text("Playback Duration", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioPlaybackDuration.entries.forEach { dur ->
                        FilterChip(
                            selected = settings.playbackDuration == dur,
                            onClick = { onUpdateSettings { it.copy(playbackDuration = dur) } },
                            label = { Text(stringResource(dur.labelRes), style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }

                HorizontalDivider(color = SubtleBorder)
                Text("Per-Prayer Alerts, Reminders & Minute Adjustments", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                PrayerType.entries.forEach { p ->
                    val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                    val expanded = expandedPrayer == p
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianElevated)
                            .clickable { expandedPrayer = if (expanded) null else p }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(settings.customNameOrNull(p) ?: stringResource(p.labelRes), style = MeeqatTypography.titleMedium, color = IvoryText)
                            Text(
                                text = "Adj ${if (cfg.timeAdjustmentMinutes >= 0) "+" else ""}${cfg.timeAdjustmentMinutes}m · Rem ${if (cfg.reminderEnabled) "${cfg.reminderMinutesBefore}m" else "Off"}",
                                style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = ChampagneGold,
                            )
                        }
                        if (expanded) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Prayer Notification", style = MeeqatTypography.bodyMedium, color = IvoryText)
                                Switch(checked = cfg.athanAlertEnabled, onCheckedChange = { on -> onUpdatePrayerNotification(p) { it.copy(athanAlertEnabled = on) } })
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Pre-Prayer Reminder (${cfg.reminderMinutesBefore}m early)", style = MeeqatTypography.bodyMedium, color = IvoryText)
                                Switch(checked = cfg.reminderEnabled, onCheckedChange = { on -> onUpdatePrayerNotification(p) { it.copy(reminderEnabled = on) } })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Reminder:", style = MeeqatTypography.labelSmall, color = MutedIvory)
                                listOf(5, 10, 15, 30).forEach { m ->
                                    FilterChip(
                                        selected = cfg.reminderMinutesBefore == m,
                                        onClick = { onUpdatePrayerNotification(p) { it.copy(reminderMinutesBefore = m, reminderEnabled = true) } },
                                        label = { Text("${m}m") },
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Time Offset:", style = MeeqatTypography.labelSmall, color = MutedIvory)
                                TextButton(onClick = { onUpdatePrayerNotification(p) { it.copy(timeAdjustmentMinutes = (it.timeAdjustmentMinutes - 1).coerceAtLeast(-190)) } }) { Text("−1m", color = ChampagneGold) }
                                Text("${cfg.timeAdjustmentMinutes}m", style = MeeqatTypography.tabularTime, color = IvoryText)
                                TextButton(onClick = { onUpdatePrayerNotification(p) { it.copy(timeAdjustmentMinutes = (it.timeAdjustmentMinutes + 1).coerceAtMost(190)) } }) { Text("+1m", color = ChampagneGold) }
                                if (cfg.timeAdjustmentMinutes != 0) {
                                    TextButton(onClick = { onUpdatePrayerNotification(p) { it.copy(timeAdjustmentMinutes = 0) } }) { Text("Reset", color = MutedIvory) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Personalization, Language & Debounced Custom Prayer Names
        item {
            SettingsCard(
                title = stringResource(R.string.personalization_title),
                subtitle = "Celestial sky theme, custom prayer spellings & RTL locales",
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dynamic Living Sky by Prayer", style = MeeqatTypography.bodyMedium, color = IvoryText)
                        Text("Shifts sky palette across all 6 prayer periods (Off = Obsidian & Gold)", style = MeeqatTypography.labelSmall, color = MutedIvory)
                    }
                    Switch(
                        checked = settings.dynamicSkyTheme,
                        onCheckedChange = { dyn -> onUpdateSettings { it.copy(dynamicSkyTheme = dyn) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianDeep, checkedTrackColor = ChampagneGold),
                    )
                }

                Text("App Language", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                val langs = listOf(
                    null to stringResource(R.string.system_language),
                    "en" to "English",
                    "ar" to "العربية",
                    "tr" to "Türkçe",
                    "id" to "Indonesia",
                    "ms" to "Melayu",
                    "ur" to "اردو",
                    "fr" to "Français",
                    "de" to "Deutsch",
                    "es" to "Español",
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.forEach { (tag, label) ->
                        val isSelected = if (tag == null) {
                            activeLanguageTag == null
                        } else {
                            activeLanguageTag?.startsWith(tag, ignoreCase = true) == true
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSetLanguage(tag) },
                            label = { Text(label, style = MeeqatTypography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                        )
                    }
                }

                HorizontalDivider(color = SubtleBorder)
                Text("Custom Prayer Names (auto-saved)", style = MeeqatTypography.labelMedium, color = ChampagneGold)
                PrayerType.entries.forEach { p ->
                    OutlinedTextField(
                        value = customNameDrafts[p].orEmpty(),
                        onValueChange = { v -> customNameDrafts[p] = v },
                        label = { Text(stringResource(p.labelRes)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // 6. Privacy & Open Source
        item {
            SettingsCard(title = stringResource(R.string.privacy_title), subtitle = "Verifiable offline-first design") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "All prayer calculations, city search (34,295 GeoNames cities), GPS reverse-geocoding, Hijri calendars, alarms, and notifications execute 100% on-device. Cloud Auto Backup is disabled (allowBackup=false). Zero Google Play Services, zero Firebase, zero analytics. Network access is HTTPS-only (cleartext disabled) and strictly allowlisted to GitHub Releases inside data/updater/ solely for optional APK updates.",
                        style = MeeqatTypography.labelSmall,
                        color = MutedIvory,
                    )
                }
                Text(
                    text = "MIT Licensed · Adhan Kotlin (MIT) · GeoNames (CC BY 4.0) · Athan recitations by Aaqib Azeez & Adam-synagda (CC0 1.0) · Cormorant Garamond, Amiri & Plus Jakarta Sans (SIL OFL 1.1).",
                    style = MeeqatTypography.labelSmall,
                    color = ChampagneGold.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    highlight: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(ObsidianCard)
            .border(if (highlight) 1.4.dp else 1.dp, if (highlight) ChampagneGold else SubtleBorder, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(title, style = MeeqatTypography.headlineSerif, fontSize = 23.sp, color = IvoryText)
            Text(subtitle, style = MeeqatTypography.labelSmall, color = MutedIvory)
        }
        content()
    }
}

@Composable
private fun HealthRow(
    label: String,
    ok: Boolean,
    actionLabel: String,
    onFix: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianElevated)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) Color(0xFF7FD1AE) else Color(0xFFF0B45B),
                modifier = Modifier.size(18.dp),
            )
            Text(label, style = MeeqatTypography.bodyMedium, color = IvoryText)
        }
        if (!ok) {
            TextButton(onClick = onFix) {
                Text(actionLabel, color = ChampagneGold, fontWeight = FontWeight.Bold)
            }
        } else {
            Text("Ready", style = MeeqatTypography.labelSmall, color = Color(0xFF7FD1AE))
        }
    }
}
