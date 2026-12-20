package com.meeqat.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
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
    init {
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }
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
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Hijri")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(hasText("Day"))[0].assertIsDisplayed()
        compose.onAllNodes(hasText("Hijri"))[0].assertIsDisplayed()
        settings.assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settings.performClick().assertIsSelected()
        compose.onNodeWithText("Prayer calculation").assertIsDisplayed().performClick()
        compose.onNodeWithText("Calculation method").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("App updates").assertIsDisplayed()
        today.performClick().assertIsSelected()
        timetable.assertIsDisplayed()

        fun selectTheme(name: String, layout: String) {
            settings.performClick()
            compose.onNodeWithText("Themes").performClick()
            compose.onNodeWithText(name).performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(name) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(layout).performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(layout) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
            today.performClick()
        }
        selectTheme("Architecture", "Seven times")
        compose.onNodeWithText("Meeqat").assertIsDisplayed()
        selectTheme("Lakeside", "Swipe up")
        compose.onNodeWithText("All prayer times").assertIsDisplayed()
        selectTheme("Lakeside", "Seven times")
        compose.onNodeWithText("Meeqat").assertIsDisplayed()
        compose.onNodeWithText("All prayer times").assertDoesNotExist()
        selectTheme("Architecture", "Swipe up")
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.67f, endY = height * 0.3f) }
        for (name in listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha", "Qiyam")) {
            compose.onNode(hasText(name) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        }
        val hint = compose.onNodeWithText("Swipe up for advanced options")
        hint.assertIsDisplayed()
        compose.onNodeWithContentDescription("Toggle alert").assertDoesNotExist()
        compose.onNode(isDialog()).performTouchInput { swipeUp(startY = height * 0.86f, endY = height * 0.25f) }
        hint.assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Toggle alert")[0].assertIsDisplayed()
        compose.onNode(isDialog()).performTouchInput { swipeDown(startY = height * 0.23f, endY = height * 0.66f) }
        hint.assertIsDisplayed()
        compose.onNodeWithContentDescription("Toggle alert").assertDoesNotExist()
    }
}
