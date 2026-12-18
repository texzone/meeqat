package com.meeqat.app.platform.wallpaper

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.ui.screens.WallpaperEditor
import com.meeqat.app.ui.theme.MeeqatTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperEditorTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cancelDiscardsPrecisePlacementAndTheCleanPreviewDoesNotMoveTheText() {
        compose.setContent { MeeqatTheme { Column { WallpaperEditor(AppSettings()) } } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Position text").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Position text").performClick()
        val coords = compose.onNodeWithTag("coordinates")
        val initial = coords.fetchSemanticsNode().config[SemanticsProperties.Text]
        compose.onNodeWithContentDescription("Preview").performClick()
        coords.assertDoesNotExist()
        compose.onNodeWithTag("positionCanvas").performTouchInput { click(center) }
        assertEquals(initial, coords.fetchSemanticsNode().config[SemanticsProperties.Text])
        coords.performClick()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("82")
        fields[1].performTextReplacement("772")
        compose.onNodeWithText("Apply").performClick()
        coords.assertTextEquals("X 82   Y 772 px")
        compose.onNodeWithContentDescription("Move right").performClick()
        coords.assertTextEquals("X 83   Y 772 px")
        compose.onNodeWithContentDescription("Cancel").performClick()
        compose.onNodeWithText("Position text").performClick()
        assertEquals(initial, coords.fetchSemanticsNode().config[SemanticsProperties.Text])
    }

    @Test
    fun draggingAndStylingOnlyChangeTheSavedWallpaperOnSave() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun saved() = runBlocking { context.wallpaperStyles().first() }
        compose.setContent {
            MeeqatTheme { Column { WallpaperEditor(AppSettings()) } }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Night sky").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Night sky").assertIsSelected()
        compose.onNodeWithText("Architecture").performClick().assertIsSelected()
        compose.onNodeWithText("Serif").performClick().assertIsOn()
        compose.onNodeWithText("Gold").performClick().assertIsOn()
        compose.onNodeWithText("Position text").performClick()
        compose.onNodeWithTag("positionCanvas").performTouchInput {
            swipe(center, Offset(width * .9f, height * .84f))
        }
        compose.onNodeWithContentDescription("Move left").performClick()
        compose.onNodeWithText("Alerts").performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        assertEquals(WallpaperStyle(), saved())
        compose.onNodeWithText("Save and preview").performClick()
        compose.waitUntil(5000) { saved().background == Background.ARCHES }
        assertTrue(saved().serif && saved().gold)
        assertTrue(saved().x > .5f)
        assertTrue(saved().y in 0.65f..0.70f)
    }
}
