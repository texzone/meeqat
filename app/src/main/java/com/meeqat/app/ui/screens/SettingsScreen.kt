package com.meeqat.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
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
import com.meeqat.app.domain.model.TodayTheme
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

private enum class Section(val title: Int, val icon: ImageVector) {
    CALCULATION(R.string.calculation_title, Icons.Rounded.Schedule),
    ALERTS(R.string.audio_notifications_title, Icons.Rounded.Notifications),
    PERMISSIONS(R.string.reliability_title, Icons.Rounded.Alarm),
    THEMES(R.string.themes_title, Icons.Rounded.Palette),
    APPEARANCE(R.string.personalization_title, Icons.Rounded.Language),
    UPDATES(R.string.updates_title, Icons.Rounded.CloudDownload),
    ABOUT(R.string.privacy_title, Icons.Rounded.Shield),
}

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
    onSelectTheme: (TodayTheme) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpdatePrayerNotification: (PrayerType, (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
    onToggleSilentMode: (Boolean) -> Unit,
    onPreviewSound: (MeeqatSound, Boolean) -> Unit,
    onImportCustomAudio: (Uri) -> Unit,
    onSetLanguage: (String?) -> Unit,
    onTestAlarm5s: () -> Unit,
    onTestAthan5s: () -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onDownloadUpdate: (GitHubReleaseInfo) -> Unit,
    bottomPadding: Dp,
) {
    var section by rememberSaveable(focusUpdates) { mutableStateOf(if (focusUpdates) Section.UPDATES else null) }
    var prayer by rememberSaveable(focusUpdates) { mutableStateOf<PrayerType?>(null) }
    val back = {
        if (prayer != null) prayer = null else section = null
    }
    BackHandler(enabled = section != null, onBack = back)
    LaunchedEffect(Unit) { onRefreshReliability() }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshReliability()
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomAudio(uri)
    }

    var patDraft by remember { mutableStateOf("") }
    val lang = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').substringBefore('-')
    val selectedPrayer = prayer
    val title = when {
        selectedPrayer != null -> settings.customNameOrNull(selectedPrayer) ?: stringResource(selectedPrayer.labelRes)
        else -> stringResource(section?.title ?: R.string.settings)
    }
    Column(
        modifier = Modifier.fillMaxSize().background(ObsidianDeep).imePadding()
            .padding(horizontal = 18.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (section != null) {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ChampagneGold)
                }
            }
            Text(
                title, modifier = Modifier.weight(1f),
                style = if (section == null) MeeqatTypography.displaySerif else MeeqatTypography.headlineSerif,
                color = IvoryText, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        key(section, prayer) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (section) {
                    null -> {
                        SettingLink(stringResource(R.string.location), settings.location.name, Icons.Rounded.MyLocation, onOpenLocation)
                        Section.entries.forEach { page ->
                            val summary = when (page) {
                                Section.CALCULATION -> stringResource(settings.calculationMethod.labelRes)
                                Section.ALERTS -> if (settings.isSilentMode) "Silent · Reminders and offsets" else "Athan, reminders and time offsets"
                                Section.PERMISSIONS -> {
                                    val count = listOf(reliability.notificationsGranted, reliability.exactAlarmsGranted,
                                        reliability.fullScreenIntentGranted, reliability.ignoringBatteryOptimizations).count { !it }
                                    when (count) {
                                        0 -> "Ready · Test alarm and Athan"
                                        1 -> "1 permission to review"
                                        else -> "$count permissions to review"
                                    }
                                }
                                Section.THEMES -> stringResource(settings.todayTheme.labelRes)
                                Section.APPEARANCE -> "Language and prayer names"
                                Section.UPDATES -> settings.availableUpdateTag?.let { "Update available · $it" } ?: "Meeqat ${BuildConfig.VERSION_NAME}"
                                Section.ABOUT -> "Data use and credits"
                            }
                            SettingLink(stringResource(page.title), summary, page.icon) { section = page }
                        }
                    }
                    Section.CALCULATION -> {
                        ChoiceSetting("Calculation method", settings.calculationMethod, CalculationMethodOption.entries,
                            { stringResource(it.labelRes) }) { method -> onUpdateSettings { it.copy(calculationMethod = method) } }
                        ChoiceSetting("Asr method", settings.madhab, MadhabOption.entries,
                            { stringResource(it.labelRes) }) { method -> onUpdateSettings { it.copy(madhab = method) } }
                        ChoiceSetting("High latitude rule", settings.highLatitudeRule, HighLatitudeOption.entries,
                            { stringResource(it.labelRes) }) { rule -> onUpdateSettings { it.copy(highLatitudeRule = rule) } }
                        val recommended = HighLatitudeOption.recommendedFor(settings.location.latitude)
                        Text("Recommended for ${settings.location.name} · ${stringResource(recommended.labelRes)}",
                            style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    }
                    Section.ALERTS -> if (selectedPrayer != null) {
                        val cfg = settings.prayerNotifications[selectedPrayer] ?: PerPrayerNotificationConfig.defaultFor(selectedPrayer)
                        PrayerControls(settings, cfg, onPreviewSound) { change -> onUpdatePrayerNotification(selectedPrayer, change) }
                    } else {
                        Text("Default sounds", style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        DefaultSounds(settings, onUpdateSettings, onPreviewSound)
                        SettingsPanel {
                            ToggleSetting("Mute notification audio", settings.isSilentMode, "Alarm sounds stay on", onToggleSilentMode)
                            ToggleSetting("Use exact alarm timing", settings.highReliabilityAthan, "For late notifications. This does not play an alarm.") { enabled ->
                                onUpdateSettings { it.copy(highReliabilityAthan = enabled) }
                            }
                        }
                        ChoiceSetting("Playback duration", settings.playbackDuration, AudioPlaybackDuration.entries,
                            { stringResource(it.labelRes) }) { duration -> onUpdateSettings { it.copy(playbackDuration = duration) } }
                        OutlinedButton(onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import audio")
                        }
                        Text("Prayer notifications", style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        PrayerType.dailyPrayers.forEach { p ->
                            val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                            val alert = cfg.notificationSummary(settings)
                            val reminder = if (cfg.reminderEnabled) "Reminder ${cfg.reminderMinutesBefore} min early" else "No reminder"
                            val offset = if (cfg.timeAdjustmentMinutes != 0) " · ${offsetText(cfg)}" else ""
                            SettingLink(settings.customNameOrNull(p) ?: stringResource(p.labelRes), "$alert · $reminder$offset") { prayer = p }
                        }
                    }
                    Section.PERMISSIONS -> AlarmPermissions(reliability, { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        onTestAlarm5s, onTestAthan5s)
                    Section.THEMES -> {
                        ThemePicker(settings.todayTheme, onSelectTheme)
                        SettingsPanel {
                            ToggleSetting(stringResource(R.string.living_sky), settings.dynamicSkyTheme,
                                stringResource(R.string.living_sky_description)) { enabled ->
                                onUpdateSettings { it.copy(dynamicSkyTheme = enabled) }
                            }
                        }
                    }
                    Section.APPEARANCE -> {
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
                        val selected = langs.firstOrNull { it.first == lang } ?: langs.first()
                        ChoiceSetting("App language", selected, langs, { it.second }) { onSetLanguage(it.first) }
                        Text("Prayer names", style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        Text("Leave a name blank to use the default.", style = MeeqatTypography.bodyMedium, color = MutedIvory)
                        PrayerType.dailyPrayers.forEach { p ->
                            val default = stringResource(p.labelRes)
                            var editing by rememberSaveable { mutableStateOf(false) }
                            SettingLink(default, settings.customNameOrNull(p) ?: "Default") { editing = true }
                            if (editing) {
                                var name by rememberSaveable { mutableStateOf(settings.customNames[p].orEmpty()) }
                                AlertDialog(
                                    onDismissRequest = { editing = false },
                                    title = { Text(default) },
                                    text = {
                                        OutlinedTextField(
                                            value = name, onValueChange = { name = it },
                                            placeholder = { Text(default) }, singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            onUpdateSettings { current ->
                                                val names = current.customNames.toMutableMap()
                                                if (name.isBlank()) names.remove(p) else names[p] = name.trim()
                                                current.copy(customNames = names)
                                            }
                                            editing = false
                                        }) { Text(stringResource(R.string.save)) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
                                    },
                                )
                            }
                        }
                    }
                    Section.UPDATES -> {
                        Text("Meeqat ${BuildConfig.VERSION_NAME} · ${BuildConfig.DEFAULT_GITHUB_REPO}", style = MeeqatTypography.bodyMedium, color = MutedIvory)
                        Button(
                            onClick = onCheckUpdatesNow,
                            enabled = updaterState !is UpdaterUiState.Checking && updaterState !is UpdaterUiState.Downloading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Check for updates")
                        }
                        UpdateStatus(updaterState, reliability, onDownloadUpdate)
                        ChoiceSetting("Automatic checks", settings.updateCheckInterval, UpdateCheckInterval.entries, { it.label }) { interval ->
                            onUpdateSettings { it.copy(updateCheckInterval = interval) }
                        }
                        if (settings.updateCheckInterval != UpdateCheckInterval.OFF) {
                            ToggleSetting("Unmetered networks only", settings.updateWifiOnly) { enabled ->
                                onUpdateSettings { it.copy(updateWifiOnly = enabled) }
                            }
                        }
                        var advanced by rememberSaveable { mutableStateOf(false) }
                        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced settings" else "Advanced settings") }
                        if (advanced) {
                            OutlinedTextField(
                                value = patDraft,
                                onValueChange = { patDraft = it },
                                label = { Text("Optional GitHub token") },
                                visualTransformation = PasswordVisualTransformation(),
                                leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = ChampagneGold) },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = patDraft.isNotBlank(), onClick = {
                                    onSaveGithubToken(patDraft)
                                    patDraft = ""
                                }) { Text("Save token") }
                                if (hasSavedToken) {
                                    TextButton(onClick = { onSaveGithubToken("") }) { Text("Clear token") }
                                }
                            }
                        }
                    }
                    Section.ABOUT -> SettingsPanel {
                        Text("Meeqat calculates prayer times, finds cities and runs alarms on this device. It uses GitHub to check for and download updates. It does not collect analytics.",
                            style = MeeqatTypography.bodyMedium, color = IvoryText)
                        HorizontalDivider(color = SubtleBorder)
                        Text("Meeqat and Adhan Kotlin (MIT) · GeoNames (CC BY 4.0) · Athan by Aaqib Azeez and Adam-synagda (CC0) · Cormorant Garamond, Amiri and Plus Jakarta Sans (SIL OFL 1.1).",
                            style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPanel(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

private fun offsetText(cfg: PerPrayerNotificationConfig): String =
    (if (cfg.timeAdjustmentMinutes > 0) "+" else "") + "${cfg.timeAdjustmentMinutes} min"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrayerNotificationControls(
    settings: AppSettings,
    cfg: PerPrayerNotificationConfig,
    preview: (MeeqatSound, Boolean) -> Unit,
    change: ((PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
) {
    SettingsPanel {
        ToggleSetting("Prayer notification", cfg.athanAlertEnabled, "Independent of your alarms") { on ->
            change { it.copy(athanAlertEnabled = on) }
        }
        if (cfg.athanAlertEnabled) {
            SoundPicker(
                settings, alarm = false, selected = cfg.soundOverride, allowDefault = true,
                muted = !cfg.athanSoundEnabled, preview = preview,
            ) { sound, muted ->
                change { it.copy(athanSoundEnabled = !muted, soundOverride = if (muted) it.soundOverride else sound) }
            }
            RepeatControls("Repeat notification", cfg.repeatMinutes) { minutes ->
                change { it.copy(repeatMinutes = minutes) }
            }
        }
        HorizontalDivider(color = SubtleBorder)
        ToggleSetting("Early reminder", cfg.reminderEnabled, "One notification before prayer") { on -> change { it.copy(reminderEnabled = on) } }
        if (cfg.reminderEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { minutes ->
                    FilterChip(
                        selected = minutes == cfg.reminderMinutesBefore,
                        onClick = { change { it.copy(reminderMinutesBefore = minutes) } },
                        label = { Text("$minutes min", style = MeeqatTypography.labelMedium, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ChampagneGold, selectedLabelColor = ObsidianDeep),
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerControls(
    settings: AppSettings,
    cfg: PerPrayerNotificationConfig,
    preview: (MeeqatSound, Boolean) -> Unit,
    change: ((PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
) {
    PrayerNotificationControls(settings, cfg, preview, change)
    SettingsPanel {
        Text("Time offset", style = MeeqatTypography.titleMedium, color = IvoryText)
        Text("Each tap changes the time by 1 minute.", style = MeeqatTypography.bodyMedium, color = MutedIvory)
        NumberStepper(offsetText(cfg), cfg.timeAdjustmentMinutes, -190..190) { step ->
            change { it.copy(timeAdjustmentMinutes = (it.timeAdjustmentMinutes + step).coerceIn(-190, 190)) }
        }
        TextButton(onClick = { change { it.copy(timeAdjustmentMinutes = 0) } }, enabled = cfg.timeAdjustmentMinutes != 0) {
            Text("Reset offset")
        }
    }
}

@Composable
private fun UpdateStatus(updaterState: UpdaterUiState, reliability: ReliabilityStatus, onDownloadUpdate: (GitHubReleaseInfo) -> Unit) {
    val context = LocalContext.current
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
                    Text("Download update", fontWeight = FontWeight.Bold)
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
                    text = if (canInstall) "Install ${updaterState.release.tagName}" else "Allow installation",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AlarmPermissions(reliability: ReliabilityStatus, requestNotifications: () -> Unit, onTestAlarm5s: () -> Unit, onTestAthan5s: () -> Unit) {
    val context = LocalContext.current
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
                "If alarms run late, check that Android allows Meeqat to run in the background."
        }
    }
    SettingsPanel {
        HealthRow(
            label = "Notifications",
            ok = reliability.notificationsGranted,
            actionLabel = "Grant",
            onFix = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestNotifications()
                }
            },
        )
        HealthRow(
            label = "Exact alarms",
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
            label = "Lock screen alarms",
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
            label = "Battery use",
            ok = reliability.ignoringBatteryOptimizations,
            actionLabel = "Allow",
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
        Text(oemHint, style = MeeqatTypography.bodyMedium, color = MutedIvory)
        Text("Tests start after 5 seconds.", style = MeeqatTypography.bodyMedium, color = IvoryText)
        OutlinedButton(onClick = onTestAlarm5s, modifier = Modifier.fillMaxWidth()) { Text("Test alarm") }
        OutlinedButton(onClick = onTestAthan5s, modifier = Modifier.fillMaxWidth()) { Text("Test Athan") }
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
