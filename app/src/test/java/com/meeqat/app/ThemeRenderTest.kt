package com.meeqat.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.screens.TodayScreen
import com.meeqat.app.ui.screens.todayOrder
import com.meeqat.app.ui.theme.MeeqatTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeRenderTest {
    @get:Rule val compose = createComposeRule()
    @Test
    fun everyPeriodRendersAndTheArchitectureScheduleOpensOnTap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var settings by mutableStateOf(AppSettings())
        val day = PrayerCalculationEngine.calculateDay(LocalDate.of(2026, 12, 18), settings)
        var time by mutableStateOf(day.fajr)
        compose.setContent {
            MeeqatTheme {
                TodayScreen(
                    settings = settings, alarmRules = emptyList(), now = time, compassReading = CompassReading(),
                    isAthanPlaying = false, onStopAthan = {}, onOpenLocation = {}, onOpenTimetable = {},
                    onOpenAlarms = {}, onUpdateHijri = { _, _ -> }, onTogglePrayerSound = { _, _ -> },
                    onTogglePrayerAlert = { _, _ -> }, onUndoAutoMethod = {}, onAcknowledgeAutoMethod = {},
                    bottomPadding = 86.dp,
                )
            }
        }
        for (theme in TodayTheme.entries) for (seven in listOf(true, false)) {
            for (prayer in todayOrder) {
                compose.runOnIdle {
                    settings = settings.copy(todayTheme = theme, showSevenTimes = seven)
                    time = day.timeFor(prayer).plusSeconds(45L)
                }
                compose.onAllNodesWithText(context.getString(prayer.labelRes))[0].assertIsDisplayed()
            }
        }
        compose.onNodeWithText("All prayer times").performClick()
        compose.onNodeWithText("Fajr").assertIsDisplayed()
        compose.onNodeWithText("Swipe up for advanced options").assertIsDisplayed().performClick()
        compose.onAllNodesWithContentDescription("Toggle sound")[0].assertIsDisplayed()
    }

    private fun renderToday(seven: Boolean) {
        compose.setContent {
            MeeqatTheme {
                TodayScreen(
                    settings = AppSettings(showSevenTimes = seven), alarmRules = emptyList(),
                    now = Instant.parse("2026-12-18T00:00:00Z"), compassReading = CompassReading(),
                    isAthanPlaying = false, onStopAthan = {}, onOpenLocation = {}, onOpenTimetable = {},
                    onOpenAlarms = {}, onUpdateHijri = { _, _ -> }, onTogglePrayerSound = { _, _ -> },
                    onTogglePrayerAlert = { _, _ -> }, onUndoAutoMethod = {}, onAcknowledgeAutoMethod = {},
                    bottomPadding = 86.dp,
                )
            }
        }
    }

    @Test
    fun sevenTimesLayoutStillOpensDetailsDirectly() {
        renderToday(seven = true)
        compose.onNodeWithText("Dhuhr").performClick()
        compose.onNodeWithText("Swipe up for advanced options").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Toggle alert")[0].assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi")
    fun firstSwipeOnAShortScreenIncludesTheLastPrayer() {
        renderToday(seven = false)
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.1f) }
        compose.onNode(hasText("Qiyam", substring = true) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Swipe up for advanced options").assertIsDisplayed()
    }
}
