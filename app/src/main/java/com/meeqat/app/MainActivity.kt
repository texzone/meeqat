package com.meeqat.app

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.domain.model.TravelerAlarms
import com.meeqat.app.domain.model.suggestTravelerMode
import com.meeqat.app.platform.alarm.AlarmPermissions
import com.meeqat.app.platform.alarm.RequiredPermission
import com.meeqat.app.ui.MeeqatViewModel
import com.meeqat.app.ui.LocalSoundPreview
import com.meeqat.app.ui.screens.travelerPulse
import com.meeqat.app.ui.screens.AlarmsScreen
import com.meeqat.app.ui.screens.CalendarScreen
import com.meeqat.app.ui.screens.LocationScreen
import com.meeqat.app.ui.screens.QiblaScreen
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.GlassSurface
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTheme
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.SubtleBorder
import kotlinx.coroutines.flow.MutableStateFlow

private enum class MeeqatTab(val labelRes: Int, val icon: ImageVector) {
    TODAY(R.string.tab_today, Icons.Rounded.WbTwilight),
    ALARMS(R.string.tab_alarms, Icons.Rounded.Alarm),
    QIBLA(R.string.tab_qibla, Icons.Rounded.Explore),
    SETTINGS(R.string.settings, Icons.Rounded.Settings),
}

private enum class DeepLinkTarget { NONE, OPEN_UPDATES, OPEN_ALARMS, OPEN_PERMISSIONS }

class MainActivity : AppCompatActivity() {

    private val viewModel: MeeqatViewModel by viewModels()
    private val deepLinkFlow = MutableStateFlow(DeepLinkTarget.NONE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Explicit dark system bar style so icons stay bright white on Meeqat's Obsidian background even on light-theme phones
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        if (savedInstanceState == null) handleIncomingIntent(intent)

        setContent {
            MeeqatTheme {
                CompositionLocalProvider(LocalSoundPreview provides viewModel.soundPreview) {
                    MeeqatRootApp(viewModel = viewModel, deepLinkFlow = deepLinkFlow)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val grantPerm = RequiredPermission.fromName(intent.getStringExtra(EXTRA_GRANT_PERMISSION))
        if (grantPerm != null) {
            intent.removeExtra(EXTRA_GRANT_PERMISSION)
            AlarmPermissions.clearNotification(this)
            deepLinkFlow.value = DeepLinkTarget.OPEN_PERMISSIONS
            AlarmPermissions.launchGrant(this, grantPerm)
            return
        }
        when {
            intent.getBooleanExtra(EXTRA_OPEN_PERMISSIONS, false) -> {
                intent.removeExtra(EXTRA_OPEN_PERMISSIONS)
                deepLinkFlow.value = DeepLinkTarget.OPEN_PERMISSIONS
            }
            intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false) -> {
                intent.removeExtra(EXTRA_OPEN_UPDATES)
                deepLinkFlow.value = DeepLinkTarget.OPEN_UPDATES
            }
            intent.getBooleanExtra(EXTRA_OPEN_ALARMS, false) -> {
                intent.removeExtra(EXTRA_OPEN_ALARMS)
                deepLinkFlow.value = DeepLinkTarget.OPEN_ALARMS
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshLanguage(resources.configuration.locales[0].toLanguageTag())
        viewModel.refreshReliability()
        viewModel.refreshGpsIfTrackingEnabled()
        viewModel.compassManager.start()
    }

    override fun onPause() {
        viewModel.soundPreview.stop()
        viewModel.compassManager.stop()
        super.onPause()
    }

    companion object {
        const val EXTRA_OPEN_UPDATES = "extra_open_updates"
        const val EXTRA_OPEN_ALARMS = "extra_open_alarms"
        const val EXTRA_OPEN_PERMISSIONS = "extra_open_permissions"
        const val EXTRA_GRANT_PERMISSION = "extra_grant_permission"
    }
}

@Composable
private fun MeeqatRootApp(
    viewModel: MeeqatViewModel,
    deepLinkFlow: MutableStateFlow<DeepLinkTarget>,
) {
    val settings by viewModel.settings.collectAsState()
    val alarmRules by viewModel.alarmRules.collectAsState()
    val defaults by viewModel.alarmDefaults.collectAsState()
    val effectiveRules = remember(settings.travelerMode, alarmRules, defaults) {
        TravelerAlarms.effective(alarmRules, defaults, settings.travelerMode)
    }
    val now by viewModel.now.collectAsState()
    val compassReading by viewModel.compassReading.collectAsState()
    val isAthanPlaying by viewModel.isAthanPlaying.collectAsState()
    val cityResults by viewModel.cityResults.collectAsState()
    val isLocating by viewModel.isLocating.collectAsState()
    val reliability by viewModel.reliability.collectAsState()
    val showPermissionBanner by viewModel.showPermissionBanner.collectAsState()
    val updatedPermissionReminder by viewModel.updatedPermissionReminder.collectAsState()
    val updaterState by viewModel.updaterState.collectAsState()
    val hasSavedToken by viewModel.hasSavedToken.collectAsState()
    val statusToast by viewModel.statusToast.collectAsState()
    val deepLink by deepLinkFlow.collectAsState()
    val context = LocalContext.current
    var notifRequestAt by remember { mutableStateOf(0L) }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshReliability()
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context as? android.app.Activity
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
            val quickDismiss = android.os.SystemClock.elapsedRealtime() - notifRequestAt < 350L
            if (!canAskAgain && quickDismiss) {
                AlarmPermissions.launchGrant(context, RequiredPermission.NOTIFICATIONS)
            }
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(MeeqatTab.TODAY) }
    var showTimetable by rememberSaveable { mutableStateOf(false) }
    var focusUpdates by rememberSaveable { mutableStateOf(false) }
    var focusPermissions by rememberSaveable { mutableStateOf(false) }
    var showLocation by rememberSaveable { mutableStateOf(false) }
    var choosingHome by rememberSaveable { mutableStateOf(false) }
    val setup = settings.needsLocationSetup && currentTab == MeeqatTab.TODAY && !showTimetable
    val updateAvailable = settings.hasNewerUpdate(BuildConfig.VERSION_NAME.removeSuffix("-debug"))
    val closeLocation = {
        if (setup) viewModel.dismissLocationSetup()
        showLocation = false
    }

    LaunchedEffect(deepLink) {
        if (deepLink == DeepLinkTarget.NONE) return@LaunchedEffect
        showLocation = false
        choosingHome = false
        showTimetable = false
        focusUpdates = deepLink == DeepLinkTarget.OPEN_UPDATES
        focusPermissions = deepLink == DeepLinkTarget.OPEN_PERMISSIONS
        currentTab = if (focusUpdates || focusPermissions) MeeqatTab.SETTINGS else MeeqatTab.ALARMS
        deepLinkFlow.value = DeepLinkTarget.NONE
    }

    BackHandler(enabled = showLocation || setup, onBack = closeLocation)
    BackHandler(enabled = choosingHome) { choosingHome = false }
    BackHandler(enabled = showTimetable) { showTimetable = false }
    BackHandler(enabled = !showLocation && currentTab == MeeqatTab.SETTINGS) {
        currentTab = MeeqatTab.TODAY
        focusUpdates = false
        focusPermissions = false
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeToast()
        }
    }

    DisposableEffect(currentTab) {
        onDispose { viewModel.soundPreview.stop() }
    }

    val sysNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomNavClearance = 86.dp + sysNavBottom
    val onToday = currentTab == MeeqatTab.TODAY && !showLocation && !setup && !showTimetable

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .then(if (onToday) Modifier else Modifier.statusBarsPadding()),
    ) {
        when {
            choosingHome -> LocationScreen(
                currentLocation = settings.location,
                homePicker = true,
                homeBase = settings.homeBase,
                cityResults = cityResults,
                isLocating = false,
                onSearchQuery = viewModel::searchCities,
                onSelectCity = { viewModel.setHomeBase(it.toLocationConfig(useCurrentLocation = false)) },
                onSubmitCoordinates = viewModel::setHomeCoordinates,
                onUseCurrentGps = {},
                onUsePrayerLocation = {
                    viewModel.setHomeBase(settings.location)
                    choosingHome = false
                },
                onClose = { choosingHome = false },
            )
            showLocation || setup -> LocationScreen(
                isSetup = setup,
                currentLocation = settings.location,
                cityResults = cityResults,
                isLocating = isLocating,
                onSearchQuery = viewModel::searchCities,
                onSelectCity = viewModel::selectOfflineCity,
                onSubmitCoordinates = viewModel::selectManualCoordinates,
                onUseCurrentGps = viewModel::detectCurrentLocation,
                onClose = closeLocation,
            )

            showTimetable -> CalendarScreen(
                settings = settings,
                onExportCsv = viewModel::exportCsv,
                onExportPdf = viewModel::exportPdf,
                onSyncCalendar = viewModel::syncCalendar,
                onRemoveCalendar = viewModel::removeSyncedCalendar,
                onBack = { showTimetable = false },
            )

            else -> {
                when (currentTab) {
                    MeeqatTab.TODAY -> TodayScreen(
                        settings = settings,
                        alarmRules = effectiveRules,
                        now = now,
                        compassReading = compassReading,
                        isAthanPlaying = isAthanPlaying,
                        onStopAthan = viewModel::stopPlayingAthan,
                        onOpenLocation = { showLocation = true },
                        onOpenTimetable = { showTimetable = true },
                        onOpenAlarms = { currentTab = MeeqatTab.ALARMS },
                        onUpdateHijri = viewModel::updateHijri,
                        onTogglePrayerSound = { p, on ->
                            viewModel.updatePrayerNotification(p) {
                                it.copy(athanSoundEnabled = on, athanAlertEnabled = if (on) true else it.athanAlertEnabled)
                            }
                        },
                        onTogglePrayerAlert = { p, on ->
                            viewModel.updatePrayerNotification(p) {
                                it.copy(athanAlertEnabled = on)
                            }
                        },
                        onUndoAutoMethod = viewModel::undoMethodUpdate,
                        onAcknowledgeAutoMethod = viewModel::acknowledgeMethodUpdate,
                        reliability = reliability,
                        showPermissionBanner = showPermissionBanner,
                        updatedPermissionReminder = updatedPermissionReminder,
                        onGrantPermission = { perm ->
                            if (perm == RequiredPermission.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifRequestAt = android.os.SystemClock.elapsedRealtime()
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AlarmPermissions.launchGrant(context, perm)
                            }
                        },
                        onOpenPermissions = {
                            focusUpdates = false
                            focusPermissions = true
                            currentTab = MeeqatTab.SETTINGS
                        },
                        onDismissPermissionBanner = viewModel::dismissPermissionBanner,
                        bottomPadding = bottomNavClearance,
                    )

                    MeeqatTab.ALARMS -> AlarmsScreen(
                        settings = settings,
                        alarmRules = alarmRules,
                        now = now,
                        pendingRepeats = viewModel.pendingRepeats.collectAsState().value,
                        onAcknowledge = viewModel::acknowledgeRepeat,
                        onUpdateNotification = viewModel::updatePrayerNotification,
                        onProfileChange = viewModel::applyAlarmProfile,
                        defaults = defaults,
                        onTravelerToggle = viewModel::setTravelerMode,
                        onTravelerPromptSeen = viewModel::markTravelerPromptSeen,
                        onEditHome = { choosingHome = true },
                        onApplyDefaults = viewModel::applyAlarmDefaults,
                        canUndoProfile = viewModel.canUndoProfile.collectAsState().value,
                        onUndoProfile = viewModel::undoAlarmProfile,
                        onUpdateSettings = viewModel::updateSettingsAndReschedule,
                        onMasterToggle = viewModel::setAlarmsMasterEnabled,
                        onIshaEndChange = viewModel::setIshaWindowEndMode,
                        onToggleRule = viewModel::toggleAlarmRule,
                        onSaveRule = viewModel::saveAlarmRule,
                        onDeleteRule = viewModel::deleteAlarmRule,
                        onTestAlarm5s = viewModel::scheduleTestAlarm5s,
                        bottomPadding = bottomNavClearance,
                    )

                    MeeqatTab.QIBLA -> QiblaScreen(
                        settings = settings,
                        compassReading = compassReading,
                        bottomPadding = bottomNavClearance,
                    )

                    MeeqatTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        reliability = reliability,
                        updaterState = updaterState,
                        hasSavedToken = hasSavedToken,
                        focusUpdates = focusUpdates,
                        focusPermissions = focusPermissions,
                        onPermissionsFocusConsumed = { focusPermissions = false },
                        onRefreshReliability = viewModel::refreshReliability,
                        onOpenLocation = { showLocation = true },
                        onSelectTheme = viewModel::selectTodayTheme,
                        onSelectLayout = viewModel::selectTodayLayout,
                        onUpdateSettings = viewModel::updateSettingsAndReschedule,
                        onUpdatePrayerNotification = viewModel::updatePrayerNotification,
                        onToggleSilentMode = viewModel::toggleGlobalSilentMode,
                        onImportCustomAudio = viewModel::importCustomAudio,
                        onSetLanguage = viewModel::setAppLanguage,
                        onTestAlarm5s = viewModel::scheduleTestAlarm5s,
                        onTestAthan5s = viewModel::scheduleTestAthan5s,
                        onSaveGithubToken = viewModel::saveGithubToken,
                        onCheckUpdatesNow = viewModel::checkForUpdatesNow,
                        onDownloadUpdate = viewModel::downloadUpdate,
                        bottomPadding = bottomNavClearance,
                        alarmRules = alarmRules,
                        alarmDefaults = defaults,
                        onImportShareCode = viewModel::importShareCode,
                        onShowToast = viewModel::showToast,
                    )
                }

                MeeqatNavBar(
                    selected = currentTab,
                    suggestTravel = settings.suggestTravelerMode,
                    updateAvailable = updateAvailable,
                    onSelect = { tab ->
                        if (tab != currentTab) {
                            focusUpdates = tab == MeeqatTab.SETTINGS && updateAvailable
                            focusPermissions = false
                            currentTab = tab
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = if (onToday) 8.dp else 20.dp, vertical = 14.dp),
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 92.dp),
        )
    }
}

@Composable
private fun MeeqatNavBar(
    selected: MeeqatTab,
    suggestTravel: Boolean,
    updateAvailable: Boolean,
    onSelect: (MeeqatTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onToday = selected == MeeqatTab.TODAY
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup().then(
            if (onToday) Modifier else Modifier.clip(CircleShape).background(GlassSurface.copy(alpha = 0.97f))
                .border(1.dp, SubtleBorder, CircleShape).padding(8.dp),
        ),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MeeqatTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val label = stringResource(tab.labelRes)
            val suggesting = tab == MeeqatTab.ALARMS && suggestTravel && !isSelected
            val pulse = travelerPulse(suggesting)
            val tint = when {
                suggesting -> lerp(IvoryText, ChampagneGold, pulse)
                onToday && isSelected -> ChampagneGold
                onToday -> IvoryText
                isSelected -> ObsidianDeep
                else -> MutedIvory
            }
            val hint = stringResource(R.string.traveler_suggestion)
            val button = Modifier.then(if (suggesting) {
                Modifier.background(ChampagneGold.copy(alpha = .32f * pulse), CircleShape)
                    .semantics { stateDescription = hint }
            } else Modifier).selectable(selected = isSelected, role = Role.Tab) { onSelect(tab) }
            val icon: @Composable () -> Unit = {
                Box {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(if (onToday) 25.dp else 20.dp),
                    )
                    if (suggesting || (tab == MeeqatTab.SETTINGS && updateAvailable)) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(8.dp)
                                .background(if (isSelected) ObsidianDeep else ChampagneGold, CircleShape),
                        )
                    }
                }
            }
            if (onToday) {
                Column(
                    Modifier.weight(1f).then(button).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    icon()
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint,
                        style = MeeqatTypography.labelLarge, fontSize = 12.sp)
                }
            } else {
                Row(
                    modifier = Modifier
                        .then(if (isSelected) Modifier.weight(1f, fill = false) else Modifier)
                        .clip(CircleShape)
                        .background(if (isSelected) ChampagneGold else Color.Transparent)
                        .then(button)
                        .padding(horizontal = if (isSelected) 16.dp else 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icon()
                    if (isSelected) {
                        Spacer(Modifier.width(6.dp))
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MeeqatTypography.labelLarge, color = tint)
                    }
                }
            }
        }
    }
}
