package com.meeqat.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wallpaper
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meeqat.app.BuildConfig
import com.meeqat.app.R
import com.meeqat.app.data.updater.GitHubReleaseClient
import com.meeqat.app.data.updater.GitHubReleaseInfo
import com.meeqat.app.data.updater.ReleaseNotesMarkdown
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.locationLabel
import com.meeqat.app.platform.alarm.AlarmPermissions as AlarmPermissionHelper
import com.meeqat.app.platform.alarm.RequiredPermission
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
    ALARMS(R.string.alarm_settings, Icons.Rounded.Alarm),
    PERMISSIONS(R.string.reliability_title, Icons.Rounded.Shield),
    THEMES(R.string.themes_title, Icons.Rounded.Palette),
    WALLPAPER(R.string.wall_title, Icons.Rounded.Wallpaper),
    APPEARANCE(R.string.personalization_title, Icons.Rounded.Language),
    SHARE(R.string.share_settings_title, Icons.Rounded.Share),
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
    focusPermissions: Boolean = false,
    onPermissionsFocusConsumed: () -> Unit = {},
    onRefreshReliability: () -> Unit,
    onOpenLocation: () -> Unit,
    onSelectTheme: (TodayTheme) -> Unit,
    onSelectLayout: (Boolean) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpdatePrayerNotification: (PrayerType, (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
    onToggleSilentMode: (Boolean) -> Unit,
    onImportCustomAudio: (Uri) -> Unit,
    onSetLanguage: (String?) -> Unit,
    onTestAlarm5s: () -> Unit,
    onTestAthan5s: () -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onDownloadUpdate: (GitHubReleaseInfo) -> Unit,
    bottomPadding: Dp,
    alarmRules: List<PrayerAlarmRule> = emptyList(),
    alarmDefaults: AlarmDefaults = AlarmDefaults(),
    onImportShareCode: (String, Int) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit = {},
) {
    var section by rememberSaveable(focusUpdates) {
        mutableStateOf(
            when {
                focusPermissions -> Section.PERMISSIONS
                focusUpdates -> Section.UPDATES
                else -> null
            },
        )
    }
    var prayer by rememberSaveable(focusUpdates) { mutableStateOf<PrayerType?>(null) }
    LaunchedEffect(focusPermissions) {
        if (focusPermissions) {
            section = Section.PERMISSIONS
            prayer = null
            onPermissionsFocusConsumed()
        }
    }
    val back = {
        if (prayer != null) prayer = null else section = null
    }
    BackHandler(enabled = section != null, onBack = back)
    LaunchedEffect(Unit) { onRefreshReliability() }

    val context = LocalContext.current
    var notifRequestAt by remember { mutableStateOf(0L) }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onRefreshReliability()
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context as? android.app.Activity
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
            val quickDismiss = android.os.SystemClock.elapsedRealtime() - notifRequestAt < 350L
            if (!canAskAgain && quickDismiss) {
                AlarmPermissionHelper.launchGrant(context, RequiredPermission.NOTIFICATIONS)
            }
        }
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomAudio(uri)
    }

    var patDraft by remember { mutableStateOf("") }
    val lang = AppCompatDelegate.getApplicationLocales()[0]?.toLanguageTag()?.substringBefore('-')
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
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = ChampagneGold)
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
                        SettingLink(stringResource(R.string.location), LocalContext.current.locationLabel(settings.location), Icons.Rounded.MyLocation, onOpenLocation)
                        Section.entries.forEach { page ->
                            val summary = when (page) {
                                Section.CALCULATION -> stringResource(settings.calculationMethod.labelRes)
                                Section.ALERTS -> if (settings.isSilentMode) stringResource(R.string.summary_silent) else stringResource(R.string.summary_alerts)
                                Section.ALARMS -> stringResource(R.string.alarm_summary)
                                Section.PERMISSIONS -> {
                                    val count = listOf(reliability.notificationsGranted, reliability.exactAlarmsGranted,
                                        reliability.fullScreenIntentGranted, reliability.ignoringBatteryOptimizations).count { !it }
                                    when (count) {
                                        0 -> stringResource(R.string.summary_ready)
                                        else -> stringResource(R.string.permissions_count, count)
                                    }
                                }
                                Section.THEMES -> stringResource(settings.todayTheme.labelRes) + " · " +
                                    stringResource(if (settings.showSevenTimes) R.string.seven_times else R.string.swipe_up)
                                Section.WALLPAPER -> stringResource(R.string.wall_summary)
                                Section.APPEARANCE -> stringResource(R.string.language_names)
                                Section.SHARE -> stringResource(R.string.share_settings_summary)
                                Section.UPDATES -> {
                                    val currentVersion = BuildConfig.VERSION_NAME.removeSuffix("-debug")
                                    if (settings.hasNewerUpdate(currentVersion)) {
                                        stringResource(R.string.available) + " · ${settings.availableUpdateTag}"
                                    } else {
                                        "Meeqat ${BuildConfig.VERSION_NAME}"
                                    }
                                }
                                Section.ABOUT -> stringResource(R.string.credits)
                            }
                            SettingLink(stringResource(page.title), summary, page.icon) { section = page }
                        }
                    }
                    Section.CALCULATION -> {
                        ChoiceSetting(stringResource(R.string.calculation_method), settings.calculationMethod, CalculationMethodOption.entries,
                            { stringResource(it.labelRes) }) { method -> onUpdateSettings { it.copy(calculationMethod = method) } }
                        ChoiceSetting(stringResource(R.string.asr_method), settings.madhab, MadhabOption.entries,
                            { stringResource(it.labelRes) }) { method -> onUpdateSettings { it.copy(madhab = method) } }
                        ChoiceSetting(stringResource(R.string.high_lat_rule), settings.highLatitudeRule, HighLatitudeOption.entries,
                            { stringResource(it.labelRes) }) { rule -> onUpdateSettings { it.copy(highLatitudeRule = rule) } }
                        val recommended = HighLatitudeOption.recommendedFor(settings.location.latitude)
                        Text(stringResource(R.string.recommended_for, LocalContext.current.locationLabel(settings.location)) + " · " + stringResource(recommended.labelRes),
                            style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    }
                    Section.ALERTS -> if (selectedPrayer != null) {
                        val cfg = settings.prayerNotifications[selectedPrayer] ?: PerPrayerNotificationConfig.defaultFor(selectedPrayer)
                        PrayerControls(settings, cfg) { change -> onUpdatePrayerNotification(selectedPrayer, change) }
                    } else {
                        Text(stringResource(R.string.default_sounds), style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        DefaultSounds(settings, onUpdateSettings)
                        SettingsPanel {
                            ToggleSetting(stringResource(R.string.mute_notifications), settings.isSilentMode, stringResource(R.string.alarms_stay_on), onToggleSilentMode)
                            ToggleSetting(stringResource(R.string.exact_timing), settings.highReliabilityAthan, stringResource(R.string.late_hint)) { enabled ->
                                onUpdateSettings { it.copy(highReliabilityAthan = enabled) }
                            }
                        }
                        OutlinedButton(onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.import_audio))
                        }
                        BeforePrayerEndsCard(settings, onUpdateSettings)
                        Text(stringResource(R.string.prayer_notifications), style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        PrayerType.dailyPrayers.forEach { p ->
                            val cfg = settings.prayerNotifications[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                            val alert = cfg.notificationSummary(settings)
                            val reminder = if (cfg.reminderEnabled) stringResource(R.string.reminder_early, cfg.reminderMinutesBefore) else stringResource(R.string.no_reminder)
                            val offset = if (cfg.timeAdjustmentMinutes != 0) " · ${offsetText(cfg)}" else ""
                            SettingLink(settings.customNameOrNull(p) ?: stringResource(p.labelRes), "$alert · $reminder$offset") { prayer = p }
                        }
                    }
                    Section.ALARMS -> AlarmSettings(settings, onUpdateSettings, onTestAlarm5s)
                    Section.PERMISSIONS -> AlarmPermissions(
                        reliability,
                        {
                            notifRequestAt = android.os.SystemClock.elapsedRealtime()
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onTestAlarm5s,
                        onTestAthan5s,
                    )
                    Section.THEMES -> {
                        ThemePicker(settings, onSelectTheme, onSelectLayout)
                        SettingsPanel {
                            ToggleSetting(stringResource(R.string.living_sky), settings.dynamicSkyTheme,
                                stringResource(R.string.living_sky_description)) { enabled ->
                                onUpdateSettings { it.copy(dynamicSkyTheme = enabled) }
                            }
                        }
                    }
                    Section.WALLPAPER -> WallpaperEditor(settings)
                    Section.APPEARANCE -> {
                        val langs = listOf(
                            null to stringResource(R.string.system_language),
                            "en" to "English",
                            "ar" to "العربية",
                            "tr" to "Türkçe",
                            "id" to "Bahasa Indonesia",
                            "ms" to "Bahasa Melayu",
                            "ur" to "اردو",
                            "fr" to "Français",
                            "de" to "Deutsch",
                            "es" to "Español",
                        )
                        val selected = langs.firstOrNull { it.first == lang } ?: langs.first()
                        ChoiceSetting(stringResource(R.string.app_language), selected, langs, { it.second }) { onSetLanguage(it.first) }
                        Text(stringResource(R.string.prayer_names), style = MeeqatTypography.titleMedium, color = ChampagneGold)
                        Text(stringResource(R.string.blank_default), style = MeeqatTypography.bodyMedium, color = MutedIvory)
                        PrayerType.dailyPrayers.forEach { p ->
                            val default = stringResource(p.labelRes)
                            var editing by rememberSaveable { mutableStateOf(false) }
                            SettingLink(default, settings.customNameOrNull(p) ?: stringResource(R.string.default_label)) { editing = true }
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
                    Section.SHARE -> ShareSetupSection(
                        settings = settings,
                        alarmRules = alarmRules,
                        alarmDefaults = alarmDefaults,
                        appLanguageCode = lang,
                        onImportShareCode = onImportShareCode,
                        onShowToast = onShowToast,
                    )
                    Section.UPDATES -> {
                        Text("Meeqat ${BuildConfig.VERSION_NAME} · ${BuildConfig.DEFAULT_GITHUB_REPO}", style = MeeqatTypography.bodyMedium, color = MutedIvory)
                        Button(
                            onClick = onCheckUpdatesNow,
                            enabled = updaterState !is UpdaterUiState.Checking && updaterState !is UpdaterUiState.Downloading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.check_updates))
                        }
                        UpdateStatus(updaterState, reliability, onDownloadUpdate)
                        ChoiceSetting(stringResource(R.string.automatic_checks), settings.updateCheckInterval, UpdateCheckInterval.entries, { stringResource(it.labelRes) }) { interval ->
                            onUpdateSettings { it.copy(updateCheckInterval = interval) }
                        }
                        if (settings.updateCheckInterval != UpdateCheckInterval.OFF) {
                            ToggleSetting(stringResource(R.string.unmetered), settings.updateWifiOnly) { enabled ->
                                onUpdateSettings { it.copy(updateWifiOnly = enabled) }
                            }
                        }
                        var advanced by rememberSaveable { mutableStateOf(false) }
                        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) stringResource(R.string.hide_advanced) else stringResource(R.string.advanced)) }
                        if (advanced) {
                            OutlinedTextField(
                                value = patDraft,
                                onValueChange = { patDraft = it },
                                label = { Text(stringResource(R.string.github_token)) },
                                visualTransformation = PasswordVisualTransformation(),
                                leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = ChampagneGold) },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = patDraft.isNotBlank(), onClick = {
                                    onSaveGithubToken(patDraft)
                                    patDraft = ""
                                }) { Text(stringResource(R.string.save_token)) }
                                if (hasSavedToken) {
                                    TextButton(onClick = { onSaveGithubToken("") }) { Text(stringResource(R.string.clear_token)) }
                                }
                            }
                        }
                    }
                    Section.ABOUT -> SettingsPanel {
                        Text(stringResource(R.string.privacy_text),
                            style = MeeqatTypography.bodyMedium, color = IvoryText)
                        HorizontalDivider(color = SubtleBorder)
                        Text("Meeqat, Adhan Kotlin (MIT) · GeoNames (CC BY 4.0) · Aaqib Azeez, Adam-synagda (CC0) · Cormorant Garamond, Amiri, Plus Jakarta Sans (SIL OFL 1.1)",
                            style = MeeqatTypography.bodyMedium, color = MutedIvory)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsPanel(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(ObsidianCard, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun offsetText(cfg: PerPrayerNotificationConfig): String =
    (if (cfg.timeAdjustmentMinutes > 0) "+" else "") + stringResource(R.string.minute_count, cfg.timeAdjustmentMinutes)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrayerNotificationControls(
    settings: AppSettings,
    cfg: PerPrayerNotificationConfig,
    change: ((PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
) {
    SettingsPanel {
        ToggleSetting(stringResource(R.string.prayer_notification), cfg.athanAlertEnabled, stringResource(R.string.independent_alarm)) { on ->
            change { it.copy(athanAlertEnabled = on) }
        }
        if (cfg.athanAlertEnabled) {
            SoundPicker(
                settings, alarm = false, selected = cfg.soundOverride, allowDefault = true,
                muted = !cfg.athanSoundEnabled, playback = cfg.playbackOverride,
            ) { sound, muted, duration ->
                change { if (muted) it.copy(athanSoundEnabled = false)
                    else it.copy(athanSoundEnabled = true, soundOverride = sound, playbackOverride = duration) }
            }
            RepeatControls(stringResource(R.string.repeat_notification), cfg.repeatMinutes) { minutes ->
                change { it.copy(repeatMinutes = minutes) }
            }
        }
        HorizontalDivider(color = SubtleBorder)
        ToggleSetting(stringResource(R.string.early_reminder), cfg.reminderEnabled, stringResource(R.string.one_before)) { on -> change { it.copy(reminderEnabled = on) } }
        if (cfg.reminderEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { minutes ->
                    FilterChip(
                        selected = minutes == cfg.reminderMinutesBefore,
                        onClick = { change { it.copy(reminderMinutesBefore = minutes) } },
                        label = { Text(stringResource(R.string.minute_count, minutes), style = MeeqatTypography.labelMedium, maxLines = 1) },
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
    change: ((PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) -> Unit,
) {
    PrayerNotificationControls(settings, cfg, change)
    SettingsPanel {
        Text(stringResource(R.string.time_offset), style = MeeqatTypography.titleMedium, color = IvoryText)
        Text(stringResource(R.string.one_tap), style = MeeqatTypography.bodyMedium, color = MutedIvory)
        NumberStepper(offsetText(cfg), cfg.timeAdjustmentMinutes, -190..190) { step ->
            change { it.copy(timeAdjustmentMinutes = (it.timeAdjustmentMinutes + step).coerceIn(-190, 190)) }
        }
        TextButton(onClick = { change { it.copy(timeAdjustmentMinutes = 0) } }, enabled = cfg.timeAdjustmentMinutes != 0) {
            Text(stringResource(R.string.reset_offset))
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
            Text(stringResource(R.string.checking), style = MeeqatTypography.bodyMedium, color = MutedIvory)
        }
        is UpdaterUiState.UpToDate -> Text(
            text = stringResource(R.string.up_to_date) + " · ${updaterState.latestTag}",
            style = MeeqatTypography.bodyMedium,
            color = Color(0xFF7FD1AE),
        )
        is UpdaterUiState.Error -> Text(
            text = stringResource(updaterState.message),
            style = MeeqatTypography.labelSmall,
            color = Color(0xFFE07A5F),
        )
        is UpdaterUiState.Available -> {
            val rel = updaterState.release
            val locale = LocalConfiguration.current.locales[0]
            val meta = remember(rel.publishedAt, rel.apkAsset?.sizeBytes, locale) {
                buildList {
                    ReleaseNotesMarkdown.formatPublishedDate(rel.publishedAt, locale)?.let(::add)
                    rel.apkAsset?.sizeBytes?.takeIf { it > 0L }?.let { bytes ->
                        add(Formatter.formatShortFileSize(context, bytes))
                    }
                }.joinToString(" · ")
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianElevated)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.available) + " · ${rel.tagName}",
                        style = MeeqatTypography.titleMedium,
                        color = ChampagneGold,
                    )
                    if (meta.isNotEmpty()) {
                        Text(meta, style = MeeqatTypography.labelSmall, color = MutedIvory)
                    }
                }
                if (rel.body.isNotBlank()) {
                    ReleaseNotesView(markdown = rel.body)
                }
                Button(
                    onClick = { onDownloadUpdate(rel) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.download_update), fontWeight = FontWeight.Bold)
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
                text = stringResource(R.string.downloading) + " ${updaterState.release.tagName}… ${(pct * 100).toInt()}%",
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
                    stringResource(R.string.checksum_ok)
                } else {
                    stringResource(R.string.checksum_missing)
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
                    text = if (canInstall) stringResource(R.string.install) + " ${updaterState.release.tagName}" else stringResource(R.string.allow_install),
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
    val oemHint = if (LocalConfiguration.current.locales[0].language != "en") stringResource(R.string.battery_hint) else remember(oemManufacturer) {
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
                context.getString(R.string.battery_hint)
        }
    }
    SettingsPanel {
        HealthRow(
            label = stringResource(R.string.notifications),
            ok = reliability.notificationsGranted,
            actionLabel = stringResource(R.string.grant),
            onFix = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestNotifications()
                }
            },
        )
        HealthRow(
            label = stringResource(R.string.exact_alarms),
            ok = reliability.exactAlarmsGranted,
            actionLabel = stringResource(R.string.enable),
            onFix = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AlarmPermissionHelper.launchGrant(context, RequiredPermission.EXACT_ALARMS)
                }
            },
        )
        HealthRow(
            label = stringResource(R.string.lock_alarms),
            ok = reliability.fullScreenIntentGranted,
            actionLabel = stringResource(R.string.allow),
            onFix = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    AlarmPermissionHelper.launchGrant(context, RequiredPermission.FULL_SCREEN_INTENT)
                }
            },
        )
        HealthRow(
            label = stringResource(R.string.battery),
            ok = reliability.ignoringBatteryOptimizations,
            actionLabel = stringResource(R.string.allow),
            onFix = {
                AlarmPermissionHelper.launchGrant(context, RequiredPermission.BATTERY_OPTIMIZATION)
            },
        )
        Text(oemHint, style = MeeqatTypography.bodyMedium, color = MutedIvory)
        Text(stringResource(R.string.test_delay), style = MeeqatTypography.bodyMedium, color = IvoryText)
        OutlinedButton(onClick = onTestAlarm5s, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.test_alarm)) }
        OutlinedButton(onClick = onTestAthan5s, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.test_athan)) }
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
            Text(stringResource(R.string.ready), style = MeeqatTypography.labelSmall, color = Color(0xFF7FD1AE))
        }
    }
}
