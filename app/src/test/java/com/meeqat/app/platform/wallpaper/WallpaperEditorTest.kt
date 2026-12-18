package com.meeqat.app.platform.wallpaper

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        compose.onNode(hasContentDescription(" in ", substring = true)).performTouchInput {
            swipe(center, Offset(width * .75f, height * .68f))
        }
        assertEquals(WallpaperStyle(), saved())
        compose.onNodeWithText("Save and preview").performClick()
        compose.waitUntil(5000) { saved().background == Background.ARCHES }
        assertTrue(saved().serif && saved().gold)
        assertTrue(saved().x > 50)
        assertTrue(saved().y in 67..69)
    }
}
