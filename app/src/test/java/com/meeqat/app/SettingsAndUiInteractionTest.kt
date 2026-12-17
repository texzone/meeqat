package com.meeqat.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.ReliabilityStatus
import com.meeqat.app.ui.UpdaterUiState
import com.meeqat.app.ui.screens.AlarmsScreen
import com.meeqat.app.ui.screens.CalendarScreen
import com.meeqat.app.ui.screens.LocationScreen
import com.meeqat.app.ui.screens.QiblaScreen
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.theme.MeeqatTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
class SettingsAndUiInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun settingsScreenInteractiveControlsPersistViaRealDataStoreWithoutCrashing() {
        val repo = SettingsRepository(context)
        var locationOpened = false

        composeRule.setContent {
            val settings by repo.settingsFlow.collectAsState(initial = AppSettings())
            val scope = rememberCoroutineScope()
            MeeqatTheme {
                SettingsScreen(
                    settings = settings,
                    reliability = ReliabilityStatus(true, true, true, true, true),
                    updaterState = UpdaterUiState.Idle,
                    hasSavedToken = false,
                    focusUpdates = false,
                    onRefreshReliability = {},
                    onOpenLocation = { locationOpened = true },
                    onUpdateSettings = { transform ->
                        scope.launch { repo.update(transform) }
                    },
                    onUpdatePrayerNotification = { _, _ -> },
                    onToggleSilentMode = {},
                    onPreviewSound = {},
                    onImportCustomAudio = {},
                    onSetLanguage = {},
                    onTestAlarm5s = {},
                    onTestAthan5s = {},
                    onSaveGithubToken = {},
                    onCheckUpdatesNow = {},
                    onDownloadUpdate = {},
                    onClose = {},
                )
            }
        }

        tapSetting("Every 12 hours")
        tapSetting("Location: Makkah, SA")
        composeRule.runOnIdle { assertTrue("Location button should invoke onOpenLocation", locationOpened) }
        tapSetting("Muslim World League")
        tapSetting("Hanafi (2x Shadow)")
        tapSetting("Seventh of the Night")

        runBlocking {
            withTimeout(10_000L) {
                repo.settingsFlow.first {
                    it.updateCheckInterval == UpdateCheckInterval.EVERY_12H &&
                        it.calculationMethod == CalculationMethodOption.MUSLIM_WORLD_LEAGUE &&
                        it.madhab == MadhabOption.HANAFI &&
                        it.highLatitudeRule == HighLatitudeOption.SEVENTH_OF_THE_NIGHT
                }
            }
        }
    }

    @Test
    fun primaryScreensRenderAndTodayOpensLocation() {
        val settings = AppSettings()
        val now = Instant.parse("2026-12-17T18:00:00Z")
        var activeTab by mutableStateOf(0)

        composeRule.setContent {
            MeeqatTheme {
                when (activeTab) {
                    0 -> TodayScreen(
                        settings = settings,
                        alarmRules = emptyList(),
                        now = now,
                        compassReading = CompassReading(),
                        isAthanPlaying = false,
                        onStopAthan = {},
                        onOpenLocation = { activeTab = 4 },
                        onOpenSettings = {},
                        onOpenAlarms = { activeTab = 1 },
                        onUpdateHijri = { _, _ -> },
                        onTogglePrayerSound = { _, _ -> },
                        onTogglePrayerAlert = { _, _ -> },
                        onUndoAutoMethod = {},
                        onAcknowledgeAutoMethod = {},
                        bottomPadding = 80.dp,
                    )
                    1 -> AlarmsScreen(
                        settings = settings,
                        alarmRules = emptyList(),
                        now = now,
                        onMasterToggle = {},
                        onIshaEndChange = {},
                        onToggleRule = { _, _ -> },
                        onSaveRule = {},
                        onDeleteRule = {},
                        onTestAlarm5s = {},
                        onPreviewSound = {},
                        bottomPadding = 80.dp,
                    )
                    2 -> QiblaScreen(settings = settings, compassReading = CompassReading(), bottomPadding = 80.dp)
                    3 -> CalendarScreen(
                        settings = settings,
                        onExportCsv = { _, _ -> },
                        onExportPdf = { _, _ -> },
                        onSyncCalendar = { _, _, _, _ -> },
                        onRemoveCalendar = {},
                        bottomPadding = 80.dp,
                    )
                    else -> LocationScreen(
                        currentLocation = settings.location,
                        cityResults = emptyList(),
                        isLocating = false,
                        onSearchQuery = {},
                        onSelectCity = {},
                        onSubmitCoordinates = { false },
                        onUseCurrentGps = {},
                        onClose = { activeTab = 0 },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Meeqat").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Location").performClick()
        composeRule.onNodeWithText(context.getString(R.string.location)).assertIsDisplayed()
        composeRule.runOnIdle { activeTab = 1 }
        composeRule.onNodeWithText(context.getString(R.string.prayer_alarms_title)).assertIsDisplayed()
        composeRule.runOnIdle { activeTab = 2 }
        composeRule.onNodeWithText("Qibla Astrolabe").assertIsDisplayed()
        composeRule.runOnIdle { activeTab = 3 }
        composeRule.onNodeWithText(context.getString(R.string.timetable_title)).assertIsDisplayed()
    }

    private fun tapSetting(label: String) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
        composeRule.onNodeWithText(label).performClick()
    }
}
