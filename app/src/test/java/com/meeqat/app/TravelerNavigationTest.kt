package com.meeqat.app

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.withPrayerLocation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TravelerNavigationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repo = SettingsRepository(context)
    private val home = LocationConfig("Test home", 40.71, -74.01, "America/New_York", false, "US")
    private val original = runBlocking { repo.getCurrent() }

    init {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        // Start at home even if another activity test has already completed setup.
        runBlocking {
            repo.update { it.copy(homeBase = home, travelerMode = false).withPrayerLocation(home) }
        }
    }

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @After fun restoreSettings() = runBlocking { repo.save(original) }

    @Test fun suggestionLeadsToAManualToggleAndInfoClosesWhenLeavingAlarms() {
        val away = home.copy(name = "Test destination", latitude = 42.36, longitude = -71.06)
        val suggestion = context.getString(R.string.traveler_suggestion)
        fun tab(label: String) = compose.onNodeWithContentDescription(label)
        fun settings() = runBlocking { repo.getCurrent() }
        fun travel() = compose.onNodeWithContentDescription("Traveler mode")
        compose.onNode(hasStateDescription(suggestion)).assertDoesNotExist()
        runBlocking { repo.update { it.withPrayerLocation(away) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasStateDescription(suggestion)).fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(settings().travelerMode)
        tab("Alarms").performClick()
        compose.onNodeWithText(suggestion).assertIsDisplayed()
        travel().assertIsOff()
        tab("About Traveler mode").performClick()
        compose.onNodeWithText(context.getString(R.string.traveler_explanation)).assertIsDisplayed()
        tab("Today").performClick()
        compose.onNode(hasStateDescription(suggestion)).assertDoesNotExist()
        tab("Alarms").performClick()
        compose.onNodeWithText(context.getString(R.string.traveler_explanation)).assertDoesNotExist()
        assertTrue(settings().travelPromptSeen)
        travel().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Traveler mode") and isOn()).fetchSemanticsNodes().isNotEmpty()
        }
        travel().assertIsOn()
        tab("Dhuhr alarm").assertIsOff().assertIsNotEnabled()
        tab("Maghrib alarm").assertIsOff().assertIsNotEnabled()
        tab("Asr alarm").assertIsOn().assertIsNotEnabled()
        tab("Isha alarm").assertIsOn().assertIsNotEnabled()
        tab("Fajr alarm").assertIsOff().assertIsEnabled()
        compose.onNodeWithText("Home base").performClick()
        compose.onNodeWithText("Use Test destination as home").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Test destination")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(away, settings().homeBase)
        assertEquals(away, settings().location)
        travel().assertIsOn().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Traveler mode") and isOff()).fetchSemanticsNodes().isNotEmpty()
        }
        tab("Asr alarm").assertIsOff().assertIsEnabled()
        tab("Isha alarm").assertIsOff().assertIsEnabled()
    }
}
