package com.meeqat.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meeqat.app.ui.MeeqatViewModel
import com.meeqat.app.ui.screens.AlarmsScreen
import com.meeqat.app.ui.screens.CalendarScreen
import com.meeqat.app.ui.screens.LocationScreen
import com.meeqat.app.ui.screens.QiblaScreen
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.GlassSurface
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
    CALENDAR(R.string.tab_calendar, Icons.Rounded.CalendarMonth),
}

private enum class DeepLinkTarget { NONE, OPEN_UPDATES, OPEN_ALARMS }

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
        handleIncomingIntent(intent)

        setContent {
            MeeqatTheme {
                MeeqatRootApp(
                    viewModel = viewModel,
                    deepLinkFlow = deepLinkFlow,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when {
            intent?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true -> deepLinkFlow.value = DeepLinkTarget.OPEN_UPDATES
            intent?.getBooleanExtra(EXTRA_OPEN_ALARMS, false) == true -> deepLinkFlow.value = DeepLinkTarget.OPEN_ALARMS
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshReliability()
        viewModel.refreshGpsIfTrackingEnabled()
        viewModel.compassManager.start()
    }

    override fun onPause() {
        viewModel.compassManager.stop()
        super.onPause()
    }

    companion object {
        const val EXTRA_OPEN_UPDATES = "extra_open_updates"
        const val EXTRA_OPEN_ALARMS = "extra_open_alarms"
    }
}

@Composable
private fun MeeqatRootApp(
    viewModel: MeeqatViewModel,
    deepLinkFlow: MutableStateFlow<DeepLinkTarget>,
) {
    val settings by viewModel.settings.collectAsState()
    val alarmRules by viewModel.alarmRules.collectAsState()
    val now by viewModel.now.collectAsState()
    val compassReading by viewModel.compassReading.collectAsState()
    val isAthanPlaying by viewModel.isAthanPlaying.collectAsState()
    val cityResults by viewModel.cityResults.collectAsState()
    val isLocating by viewModel.isLocating.collectAsState()
    val reliability by viewModel.reliability.collectAsState()
    val updaterState by viewModel.updaterState.collectAsState()
    val hasSavedToken by viewModel.hasSavedToken.collectAsState()
    val statusToast by viewModel.statusToast.collectAsState()
    val deepLink by deepLinkFlow.collectAsState()

    var currentTab by rememberSaveable { mutableStateOf(MeeqatTab.TODAY) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var focusUpdates by rememberSaveable { mutableStateOf(false) }
    var showLocation by rememberSaveable { mutableStateOf(false) }
    val setup = settings.needsLocationSetup && !showSettings && currentTab == MeeqatTab.TODAY
    val closeLocation = {
        if (setup) viewModel.dismissLocationSetup()
        showLocation = false
    }

    LaunchedEffect(deepLink) {
        when (deepLink) {
            DeepLinkTarget.OPEN_UPDATES -> {
                showLocation = false
                focusUpdates = true
                showSettings = true
                deepLinkFlow.value = DeepLinkTarget.NONE
            }
            DeepLinkTarget.OPEN_ALARMS -> {
                showLocation = false
                showSettings = false
                currentTab = MeeqatTab.ALARMS
                deepLinkFlow.value = DeepLinkTarget.NONE
            }
            DeepLinkTarget.NONE -> Unit
        }
    }

    // Native Back navigation from Settings & Location modals back to main tabs
    BackHandler(enabled = showLocation || setup, onBack = closeLocation)
    BackHandler(enabled = !showLocation && showSettings) {
        viewModel.stopPreviewAudio()
        showSettings = false
        focusUpdates = false
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeToast()
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPreviewAudio() }
    }

    val sysNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomNavClearance = 86.dp + sysNavBottom

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .statusBarsPadding(),
    ) {
        when {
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

            showSettings -> SettingsScreen(
                settings = settings,
                reliability = reliability,
                updaterState = updaterState,
                hasSavedToken = hasSavedToken,
                focusUpdates = focusUpdates,
                onRefreshReliability = viewModel::refreshReliability,
                onOpenLocation = { showLocation = true },
                onUpdateSettings = viewModel::updateSettingsAndReschedule,
                onUpdatePrayerNotification = viewModel::updatePrayerNotification,
                onToggleSilentMode = viewModel::toggleGlobalSilentMode,
                onPreviewSound = viewModel::previewSound,
                onImportCustomAudio = viewModel::importCustomAudio,
                onSetLanguage = viewModel::setAppLanguage,
                onTestAlarm5s = viewModel::scheduleTestAlarm5s,
                onTestAthan5s = viewModel::scheduleTestAthan5s,
                onSaveGithubToken = viewModel::saveGithubToken,
                onCheckUpdatesNow = viewModel::checkForUpdatesNow,
                onDownloadUpdate = viewModel::downloadUpdate,
                onClose = {
                    viewModel.stopPreviewAudio()
                    showSettings = false
                    focusUpdates = false
                },
            )

            else -> {
                when (currentTab) {
                    MeeqatTab.TODAY -> TodayScreen(
                        settings = settings,
                        alarmRules = alarmRules,
                        now = now,
                        compassReading = compassReading,
                        isAthanPlaying = isAthanPlaying,
                        onStopAthan = viewModel::stopPlayingAthan,
                        onOpenLocation = { showLocation = true },
                        onOpenSettings = {
                            focusUpdates = !settings.availableUpdateTag.isNullOrBlank()
                            showSettings = true
                        },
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
                        canUndoProfile = viewModel.canUndoProfile.collectAsState().value,
                        onUndoProfile = viewModel::undoAlarmProfile,
                        onUpdateSettings = viewModel::updateSettingsAndReschedule,
                        onMasterToggle = viewModel::setAlarmsMasterEnabled,
                        onIshaEndChange = viewModel::setIshaWindowEndMode,
                        onToggleRule = viewModel::toggleAlarmRule,
                        onSaveRule = viewModel::saveAlarmRule,
                        onDeleteRule = viewModel::deleteAlarmRule,
                        onTestAlarm5s = viewModel::scheduleTestAlarm5s,
                        onPreviewSound = viewModel::previewSound,
                        bottomPadding = bottomNavClearance,
                    )

                    MeeqatTab.QIBLA -> QiblaScreen(
                        settings = settings,
                        compassReading = compassReading,
                        bottomPadding = bottomNavClearance,
                    )

                    MeeqatTab.CALENDAR -> CalendarScreen(
                        settings = settings,
                        onExportCsv = viewModel::exportCsv,
                        onExportPdf = viewModel::exportPdf,
                        onSyncCalendar = viewModel::syncCalendar,
                        onRemoveCalendar = viewModel::removeSyncedCalendar,
                        bottomPadding = bottomNavClearance,
                    )
                }

                FloatingGlassNavBar(
                    selected = currentTab,
                    onSelect = { currentTab = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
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
private fun FloatingGlassNavBar(
    selected: MeeqatTab,
    onSelect: (MeeqatTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(GlassSurface)
            .border(1.dp, SubtleBorder, CircleShape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MeeqatTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Row(
                modifier = Modifier
                    .then(if (isSelected) Modifier.weight(1f, fill = false) else Modifier)
                    .clip(CircleShape)
                    .background(if (isSelected) ChampagneGold else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = if (isSelected) 16.dp else 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = stringResource(tab.labelRes),
                    tint = if (isSelected) ObsidianDeep else MutedIvory,
                    modifier = Modifier.size(20.dp),
                )
                if (isSelected) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MeeqatTypography.labelLarge,
                        color = ObsidianDeep,
                    )
                }
            }
        }
    }
}
