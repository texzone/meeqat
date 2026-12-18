package com.meeqat.app.platform.wallpaper

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.ui.screens.SkyPicker
import com.meeqat.app.ui.theme.MeeqatTheme
import org.junit.Assert.assertEquals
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
                SkyPicker(draft, installed, draft, null, false, false, null,
                    onClose = {}, retry = {}, choose = { result = it }, remove = {})
            }
        }
    }

    @Test
    fun onlyCheckedSkiesRotateInTapOrder() {
        show()
        compose.onNodeWithText("Change at each prayer").performClick()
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
        compose.onNodeWithText("Downloaded · 2").performClick()
        compose.onNodeWithText("Total Eclipse").assertDoesNotExist()
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Use selection (0)").assertIsNotEnabled()
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("All").performClick()
        compose.onNodeWithText("Use selection (2)").performClick()
        assertEquals(local, result)
    }
}
