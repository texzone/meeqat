package com.meeqat.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class NavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun timetableOpensFromTodayAndSettingsStaysInTheBottomBar() {
        // Skip the first-launch location prompt.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Close")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("Today")).fetchSemanticsNodes().isNotEmpty()
        }
        val timetable = compose.onNodeWithContentDescription("Timetable")
        val settings = compose.onNodeWithContentDescription("Settings")
        val today = compose.onNodeWithContentDescription("Today")
        val bottom = today.fetchSemanticsNode().boundsInRoot.center.y
        assertTrue(timetable.fetchSemanticsNode().boundsInRoot.bottom < bottom)
        assertEquals(bottom, settings.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        timetable.performClick()
        compose.onNodeWithText("Timetable").assertIsDisplayed()
        settings.assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settings.performClick().assertIsSelected()
        compose.onNodeWithText("Prayer calculation").assertIsDisplayed().performClick()
        compose.onNodeWithText("Calculation method").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("App updates").assertIsDisplayed()
        today.performClick().assertIsSelected()
        timetable.assertIsDisplayed()
    }
}
