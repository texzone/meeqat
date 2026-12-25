package com.meeqat.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.ReliabilityStatus
import com.meeqat.app.ui.UpdaterUiState
import com.meeqat.app.ui.screens.AlarmDefaultsEditor
import com.meeqat.app.ui.screens.AlarmSettings
import com.meeqat.app.ui.screens.AlarmsScreen
import com.meeqat.app.ui.screens.CalendarScreen
import com.meeqat.app.ui.screens.IntervalEditor
import com.meeqat.app.ui.screens.LocationScreen
import com.meeqat.app.ui.screens.QiblaScreen
import com.meeqat.app.ui.screens.RepeatControls
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.screens.ThemePicker
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.theme.MeeqatTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
class SettingsAndUiInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val settingsScope = CoroutineScope(Dispatchers.IO)

    @After
    fun closeTestStore() = settingsScope.cancel()

    @Test
    fun settingsScreenInteractiveControlsPersistViaRealDataStoreWithoutCrashing() {
        // Keep simulated settings edits out of the app-wide DataStore used by fresh-install tests.
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = settingsScope) {
            context.cacheDir.resolve("interaction.preferences_pb")
        })
        val pendingUpdates = ArrayDeque<(AppSettings) -> AppSettings>()
        var locationOpened = false
        var checked = false

        fun saveAfterTap(label: String) {
            tapSetting(label)
            val update = composeRule.runOnIdle { pendingUpdates.removeFirst() }
            runBlocking { withTimeout(10_000L) { repo.update(update) } }
        }

        composeRule.setContent {
            val settings by repo.settingsFlow.collectAsState(initial = AppSettings())
            MeeqatTheme {
                SettingsScreen(
                    settings = settings,
                    reliability = ReliabilityStatus(true, true, true, true, true),
                    updaterState = UpdaterUiState.Idle,
                    hasSavedToken = false,
                    focusUpdates = false,
                    onRefreshReliability = {},
                    onOpenLocation = { locationOpened = true },
                    onSelectLayout = { seven -> pendingUpdates.addLast { it.copy(showSevenTimes = seven) } },
                    onSelectTheme = { theme -> pendingUpdates.addLast { it.copy(todayTheme = theme) } },
                    onUpdateSettings = { pendingUpdates.addLast(it) },
                    onUpdatePrayerNotification = { prayer, change ->
                        pendingUpdates.addLast { current ->
                            val notification = current.prayerNotifications.getValue(prayer)
                            current.copy(prayerNotifications = current.prayerNotifications + (prayer to change(notification)))
                        }
                    },
                    onToggleSilentMode = {},
                    onImportCustomAudio = {},
                    onSetLanguage = {},
                    onTestAlarm5s = {},
                    onTestAthan5s = {},
                    onSaveGithubToken = {},
                    onCheckUpdatesNow = { checked = true },
                    onDownloadUpdate = {},
                    bottomPadding = 86.dp,
                )
            }
        }

        tapSetting("Themes")
        composeRule.onNodeWithText("Lakeside").assertIsSelected()
        composeRule.onNodeWithContentDescription("Next scene").performClick()
        composeRule.onNodeWithText("Isha").assertIsDisplayed()
        saveAfterTap("Architecture")
        composeRule.onNodeWithText("Seven times").assertIsSelected()
        saveAfterTap("Swipe up")
        composeRule.onNodeWithText("Architecture").assertIsSelected()
        composeRule.onNodeWithContentDescription("Back").performClick()
        tapSetting("App updates")
        composeRule.onNodeWithText("GitHub Repository", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("texzone/meeqat-android", substring = true).assertIsDisplayed()
        tapSetting("Check for updates")
        composeRule.runOnIdle { assertTrue(checked) }
        tapSetting("Automatic checks")
        saveAfterTap("Every 12 hours")
        composeRule.onNodeWithContentDescription("Back").performClick()
        tapSetting("Location")
        composeRule.runOnIdle { assertTrue("Location button should invoke onOpenLocation", locationOpened) }
        tapSetting("Prayer calculation")
        tapSetting("Calculation method")
        saveAfterTap("Muslim World League")
        tapSetting("Asr method")
        saveAfterTap("Hanafi (2x Shadow)")
        tapSetting("High latitude rule")
        saveAfterTap("Seventh of the Night")

        val persisted = runBlocking { withTimeout(10_000L) { repo.getCurrent() } }
        assertEquals(TodayTheme.ARCHITECTURE, persisted.todayTheme)
        assertEquals(false, persisted.showSevenTimes)
        assertEquals(UpdateCheckInterval.EVERY_12H, persisted.updateCheckInterval)
        assertEquals(CalculationMethodOption.MUSLIM_WORLD_LEAGUE, persisted.calculationMethod)
        assertEquals(MadhabOption.HANAFI, persisted.madhab)
        assertEquals(HighLatitudeOption.SEVENTH_OF_THE_NIGHT, persisted.highLatitudeRule)

        composeRule.onNodeWithContentDescription("Back").performClick()
        tapSetting("Sound & notifications")
        tapSetting("Fajr")
        saveAfterTap("Early reminder")
        saveAfterTap("30 min")
        composeRule.onNodeWithContentDescription("Increase").performClick()
        val change = composeRule.runOnIdle { pendingUpdates.removeFirst() }
        val adjusted = runBlocking { repo.update(change) }.prayerNotifications.getValue(PrayerType.FAJR)
        assertEquals(30, adjusted.reminderMinutesBefore)
        assertEquals(1, adjusted.timeAdjustmentMinutes)
        saveAfterTap("Reset offset")
        assertEquals(0, runBlocking { repo.getCurrent() }.adjustmentFor(PrayerType.FAJR))

        tapSetting("Notification sound")
        tapSetting("Android notification sound")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.runOnIdle { pendingUpdates.removeFirst() }.let { update ->
            runBlocking { withTimeout(10_000L) { repo.update(update) } }
        }
        val updated = runBlocking { repo.getCurrent() }
        assertEquals(MeeqatSound.SYSTEM_DEFAULT, updated.prayerNotifications.getValue(PrayerType.FAJR).soundOverride)
        assertTrue(updated.alarmsMasterEnabled)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun intervalEditorRejectsInvalidMinutesAndAppliesCustomValues() {
        var saved = 0
        composeRule.setContent {
            MeeqatTheme { IntervalEditor("Repeat alarm", 0, onCancel = {}) { saved = it } }
        }
        val input = composeRule.onNode(hasSetTextAction())
        input.performTextReplacement("0")
        composeRule.onNodeWithText("Apply").assertIsNotEnabled()
        input.performTextReplacement("1441")
        composeRule.onNodeWithText("Apply").assertIsNotEnabled()
        input.performTextReplacement("13")
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.runOnIdle { assertEquals(13, saved) }
    }

    @Test
    fun existingArchitectureUserKeepsSwipeLayoutAfterUpgradeAndThemeSwitch() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = settingsScope) {
            context.cacheDir.resolve("legacy-theme.preferences_pb")
        }
        store.edit { it[stringPreferencesKey("today_theme")] = "architecture" }
        val repo = SettingsRepository(store)
        assertEquals(false, repo.getCurrent().showSevenTimes)
        repo.update { it.copy(todayTheme = TodayTheme.LAKESIDE) }
        assertEquals(false, repo.getCurrent().showSevenTimes)
        repo.update { it.copy(showSevenTimes = true, todayTheme = TodayTheme.ARCHITECTURE) }
        assertEquals(true, SettingsRepository(store).getCurrent().showSevenTimes)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun swipePreviewOpensAndClosesWithoutChangingArtworkOrAlarms() {
        var settings by mutableStateOf(AppSettings(alarmsMasterEnabled = false))
        val original = settings
        composeRule.setContent {
            MeeqatTheme {
                androidx.compose.foundation.layout.Column {
                    ThemePicker(settings, { error("Unexpected artwork change") }, { settings = settings.copy(showSevenTimes = it) })
                }
            }
        }
        val preview = composeRule.onNodeWithText("Swipe up")
        preview.performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.2f) }
        preview.assertIsSelected()
        composeRule.onNode(hasStateDescription("Schedule preview")).assertExists()
        preview.performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.2f) }
        composeRule.onNode(hasStateDescription("Advanced settings")).assertExists()
        preview.performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.7f) }
        composeRule.onNode(hasStateDescription("Schedule preview")).assertExists()
        preview.performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.7f) }
        composeRule.onNode(hasStateDescription("Schedule preview")).assertDoesNotExist()
        composeRule.onNodeWithText("Seven times").performClick()
        composeRule.runOnIdle { assertEquals(original, settings) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun defaultAlarmDaysRequireASelectionAndRepeatStartsAtFiveMinutes() {
        var saved: AlarmDefaults? = null
        composeRule.setContent {
            MeeqatTheme { AlarmDefaultsEditor(AlarmDefaults()) { saved = it } }
        }
        val locale = context.resources.configuration.locales[0]
        fun tapDay(day: DayOfWeek) = composeRule.onNodeWithContentDescription(
            day.getDisplayName(TextStyle.FULL, locale),
        ).performClick()
        DayOfWeek.entries.forEach { tapDay(it) }
        composeRule.onNodeWithText("Apply to all alarms").assertIsNotEnabled()
        tapDay(DayOfWeek.FRIDAY)
        composeRule.onNodeWithText("Repeat alarm").performClick()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("1441")
        composeRule.onNodeWithText("Apply to all alarms").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("5")
        composeRule.onNodeWithText("Apply to all alarms").performClick()
        composeRule.runOnIdle { assertEquals(AlarmDefaults(32, 5), saved) }
    }

    @Test
    fun turningOffAlarmRepeatsKeepsNotificationInterval() {
        var alarm by mutableStateOf(7)
        var notification by mutableStateOf(13)
        composeRule.setContent {
            MeeqatTheme {
                androidx.compose.foundation.layout.Column {
                    RepeatControls("Repeat notification", notification) { notification = it }
                    RepeatControls("Repeat alarm", alarm) { alarm = it }
                }
            }
        }
        composeRule.onNodeWithText("Repeat alarm").performClick()
        composeRule.runOnIdle {
            assertEquals(0, alarm)
            assertEquals(13, notification)
        }
        composeRule.onNodeWithText("Every 13 minutes").assertIsDisplayed()
    }

    @Test
    fun alarmBackgroundAndSnoozeControlsAreIndependent() {
        var state by mutableStateOf(AppSettings())
        composeRule.setContent {
            MeeqatTheme {
                androidx.compose.foundation.layout.Column {
                    AlarmSettings(state, { state = it(state) }, {})
                }
            }
        }
        composeRule.onNodeWithText("Prayer theme").assertIsSelected()
        composeRule.onNodeWithText("Classic").performClick().assertIsSelected()
        composeRule.onNodeWithText("Super Snooze").assertIsOff().performClick()
        composeRule.onNodeWithText("Final reminder").assertIsOff().performClick()
        composeRule.onNodeWithText("15 min before end").assertExists()
        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle {
            assertEquals(16, state.snoozeOptions.minutesBeforeEnd)
            assertTrue(state.snoozeOptions.superEnabled && state.snoozeOptions.finalEnabled)
            assertEquals(AlarmBackground.CLASSIC, state.alarmBackground)
        }
    }

    @Test
    fun skipNextCanBeUndoneWithoutChangingTheRule() {
        val rule = PrayerAlarmRule(id = 12, prayer = PrayerType.FAJR, enabled = true)
        var state by mutableStateOf(AppSettings())
        composeRule.setContent {
            MeeqatTheme {
                AlarmsScreen(
                    settings = state, alarmRules = listOf(rule), now = Instant.parse("2026-12-17T18:00:00Z"),
                    pendingRepeats = emptyList(), onAcknowledge = {}, onUpdateNotification = { _, _ -> },
                    defaults = AlarmDefaults(), onApplyDefaults = {}, onProfileChange = {},
                    onUpdateSettings = { state = it(state) }, onMasterToggle = {}, onIshaEndChange = {},
                    onToggleRule = { _, _ -> error("Skip must not disable an alarm") }, onSaveRule = {},
                    onDeleteRule = {}, onTestAlarm5s = {}, bottomPadding = 0.dp,
                )
            }
        }
        composeRule.onNodeWithText("Skip next").performScrollTo().performClick()
        composeRule.onNodeWithText("Skipped · ", substring = true).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals("2026-12-18", state.skippedAlarmDates[rule.id].toString()) }
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.runOnIdle { assertTrue(state.skippedAlarmDates.isEmpty()) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun profileFillsEditorsAndAsksBeforeReplacingCustomTimes() {
        var rules by mutableStateOf(PrayerType.obligatoryPrayers.mapIndexed { i, prayer ->
            PrayerAlarmRule(id = i + 1L, prayer = prayer)
        })
        var previous by mutableStateOf<List<PrayerAlarmRule>?>(null)
        composeRule.setContent {
            MeeqatTheme {
                AlarmsScreen(
                    settings = AppSettings(), alarmRules = rules,
                    now = Instant.parse("2026-12-17T18:00:00Z"),
                    pendingRepeats = emptyList(), onAcknowledge = {}, onUpdateNotification = { _, _ -> },
                    defaults = AlarmDefaults(), onApplyDefaults = {},
                    onProfileChange = { profile ->
                        previous = rules
                        rules = rules.map(profile::applyTo)
                    },
                    canUndoProfile = previous != null,
                    onUndoProfile = { rules = previous!!; previous = null },
                    onUpdateSettings = {}, onMasterToggle = {}, onIshaEndChange = {}, onToggleRule = { _, _ -> },
                    onSaveRule = { saved ->
                        previous = null
                        rules = if (saved.id == 0L) rules + saved.copy(id = 6L)
                            else rules.map { if (it.id == saved.id) saved else it }
                    },
                    onDeleteRule = {}, onTestAlarm5s = {}, bottomPadding = 0.dp,
                )
            }
        }

        composeRule.onNodeWithText("Punctual").assertIsSelected().performClick()
        composeRule.runOnIdle { assertTrue(rules.all { it.enabled }) }
        composeRule.onNodeWithText("Balanced").performClick().assertIsSelected()
        composeRule.onNodeWithText("Fajr").performClick()
        composeRule.onNode(hasText("50%") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Increase").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("51%").assertIsDisplayed()
        composeRule.onNodeWithText("Save alarm").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(51, rules.first().value) }
        AlarmProfile.entries.forEach { composeRule.onNodeWithText(context.getString(it.titleRes)).assertIsNotSelected() }
        composeRule.onNodeWithText("51% elapsed", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Delayed").performClick()
        composeRule.onNodeWithText("Replace custom profile?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("51% elapsed", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Delayed").performClick()
        composeRule.onNodeWithText("Use Delayed").performClick()
        composeRule.onNodeWithText("Delayed").assertIsSelected()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.onNodeWithText("51% elapsed", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Delayed").assertIsNotSelected()

        composeRule.onNodeWithText("Fajr").performClick()
        composeRule.onNodeWithContentDescription("Decrease").performClick()
        composeRule.onNodeWithText("Save alarm").performClick()
        composeRule.onNodeWithText("Balanced").assertIsSelected()

        composeRule.onNodeWithContentDescription("Qiyam alarm").assertIsOff()
        composeRule.onNodeWithContentDescription("Add alarm").performClick()
        val order = listOf("Sunrise", "Fajr", "Dhuhr", "Asr", "Maghrib", "Isha", "Qiyam")
        val menu = order.map { composeRule.onNode(hasText(it) and hasAnyAncestor(isDialog())) }
        val positions = menu.map { it.fetchSemanticsNode().boundsInRoot.top }
        assertTrue(positions.zipWithNext().all { (a, b) -> a < b })
        menu.last().performClick()
        composeRule.onNodeWithText("Start of the last third").assertIsDisplayed()
        composeRule.onNodeWithText("Save alarm").performClick()
        composeRule.onNodeWithContentDescription("Qiyam alarm").assertIsOn()
        composeRule.onNodeWithText("Balanced").assertIsSelected()
        composeRule.onNodeWithText("Punctual").performClick().assertIsSelected()
        composeRule.runOnIdle {
            assertEquals(PrayerType.QIYAM, rules.last().prayer)
            assertEquals(0, rules.last().value)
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
                        onOpenTimetable = { activeTab = 3 },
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
                        pendingRepeats = emptyList(),
                        onAcknowledge = {},
                        onUpdateNotification = { _, _ -> },
                        defaults = AlarmDefaults(), onApplyDefaults = {},
                        onProfileChange = {},
                        onUpdateSettings = {},
                        onMasterToggle = {},
                        onIshaEndChange = {},
                        onToggleRule = { _, _ -> },
                        onSaveRule = {},
                        onDeleteRule = {},
                        onTestAlarm5s = {},
                            bottomPadding = 80.dp,
                    )
                    2 -> QiblaScreen(settings = settings, compassReading = CompassReading(), bottomPadding = 80.dp)
                    3 -> CalendarScreen(
                        settings = settings,
                        onExportCsv = { _, _ -> },
                        onExportPdf = { _, _ -> },
                        onSyncCalendar = { _, _, _, _ -> },
                        onRemoveCalendar = {},
                        onBack = { activeTab = 0 },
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
        composeRule.onNodeWithContentDescription("Settings").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Timetable").performClick()
        composeRule.onNodeWithText(context.getString(R.string.timetable_title)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Location").performClick()
        composeRule.onNodeWithText(context.getString(R.string.location)).assertIsDisplayed()
        composeRule.runOnIdle { activeTab = 1 }
        composeRule.onNodeWithText(context.getString(R.string.prayer_alarms_title)).assertIsDisplayed()
        composeRule.runOnIdle { activeTab = 2 }
        composeRule.onNodeWithText("Qibla Astrolabe").assertIsDisplayed()
    }

    private fun tapSetting(label: String) {
        composeRule.onNodeWithText(label).performScrollTo().performClick()
    }
}
