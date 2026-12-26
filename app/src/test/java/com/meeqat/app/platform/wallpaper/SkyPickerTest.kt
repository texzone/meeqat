package com.meeqat.app.platform.wallpaper

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.data.updater.SkyAlbum
import com.meeqat.app.ui.screens.SkyPicker
import com.meeqat.app.ui.theme.MeeqatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
class SkyPickerTest {
    @get:Rule val compose = createComposeRule()
    private var result: List<NightSky>? = null

    private fun show(draft: List<NightSky> = emptyList(), installed: List<NightSky> = NightSky.entries) {
        compose.setContent {
            MeeqatTheme {
                SkyPicker(draft, installed, draft, false, false, null,
                    onClose = {}, retry = {}, choose = { result = it }, preview = { null }, remove = {})
            }
        }
    }

    private fun filter(from: String, to: String) {
        compose.onNodeWithText(from).performClick()
        compose.onNodeWithText(to).performClick()
    }

    @Test
    fun selectionsSurviveAlbumSwitchesAndClearOnlyAffectsCurrentAlbum() {
        show()
        compose.onNodeWithText("Change at each prayer").performClick()
        compose.onNodeWithText("Forest Canopy").performClick()
        filter("All · 60", "Dreamscapes")
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("Use selection (11)").assertExists()
        filter("Dreamscapes · 10", "Cosmos")
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Use selection (11)").performClick()
        assertEquals(listOf(NightSky.FOREST_CANOPY) + SkyAlbum.DREAMS.skies, result)
    }

    @Test
    fun onlyCheckedSkiesRotateInTapOrder() {
        show()
        compose.onNodeWithText("Change at each prayer").performClick()
        filter("All · 60", "Originals")
        compose.onNodeWithText("Total Eclipse").performClick()
        compose.onNodeWithText("Use selection (1)").assertIsNotEnabled()
        compose.onNodeWithText("Aurora Vale").performClick()
        compose.onNodeWithText("Moonlit Dunes").performClick().performClick()
        assertNull(result)
        compose.onNodeWithText("Use selection (2)").performClick()
        assertEquals(listOf(NightSky.ECLIPSE, NightSky.AURORA), result)
    }

    @Test
    fun savedRotationCanBeEditedOrSwitchedBackToOneSky() {
        show(listOf(NightSky.ECLIPSE, NightSky.AURORA))
        compose.onNodeWithText("Change at each prayer").assertIsOn()
        filter("All · 60", "Originals")
        compose.onNodeWithText("Aurora Vale").assertIsOn()
        compose.onNodeWithText("Change at each prayer").performClick()
        compose.onNodeWithText("Aurora Vale").performClick()
        compose.onNodeWithText("Use this sky").performClick()
        assertEquals(listOf(NightSky.AURORA), result)
    }

    @Test
    fun filteringAndSelectingAllOnlySelectsVisibleImages() {
        val local = listOf(NightSky.AURORA, NightSky.TIDE)
        show(installed = local)
        compose.onNodeWithText("Change at each prayer").performClick()
        filter("All · 60", "Downloaded · 2")
        compose.onNodeWithText("Total Eclipse").assertDoesNotExist()
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Use selection (0)").assertIsNotEnabled()
        compose.onNodeWithText("Select all").performClick()
        filter("Downloaded · 2", "All")
        compose.onNodeWithText("Use selection (2)").performClick()
        assertEquals(local, result)
    }

    @Test
    fun randomizeOrderShufflesSelectedSkiesWithoutDisablingRotation() {
        val initial = listOf(NightSky.FOREST_CANOPY, NightSky.PERSEIDS, NightSky.STAR_TRAILS, NightSky.POLAR_NIGHT, NightSky.AURORA)
        show(initial)
        compose.onNodeWithText("Change at each prayer").assertIsOn()
        compose.onNodeWithText("Randomize order").performClick()
        compose.onNodeWithText("Change at each prayer").assertIsOn()
        compose.onNodeWithText("Use selection (5)").performClick()
        assertEquals(initial.toSet(), result?.toSet())
        assertEquals(initial.size, result?.size)
        assertNotEquals(initial, result)
    }
}
