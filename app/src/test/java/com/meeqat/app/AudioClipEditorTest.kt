package com.meeqat.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.ui.screens.ClipControls
import com.meeqat.app.ui.screens.SoundPicker
import com.meeqat.app.ui.theme.MeeqatTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AudioClipEditorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectingPreviewingTrimmingAndSavingAreOneTransaction() {
        var saved: Pair<MeeqatSound?, AudioPlaybackDuration?>? = null
        compose.setContent {
            MeeqatTheme {
                SoundPicker(AppSettings(), alarm = false, selected = MeeqatSound.ATHAN_CLASSIC) { sound, _, duration ->
                    saved = sound to duration
                }
            }
        }
        fun inDialog(label: String) = compose.onNode(hasText(label) and hasAnyAncestor(isDialog()))
        compose.onNodeWithText("Playback duration").assertDoesNotExist()
        compose.onNodeWithText("Notification sound").performClick()
        inDialog("Playback duration").assertIsDisplayed()
        inDialog("Athan — Aaqib Azeez").performClick()
        inDialog("30 s").performClick()
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertNull(saved)
        compose.onNodeWithText("Notification sound").performClick()
        inDialog("Hijaz Dawn").performClick()
        inDialog("Custom").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithTag("clipWaveform").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Start +0.1").performClick()
        compose.onNodeWithContentDescription("End −0.1").performClick()
        compose.onNodeWithTag("clip-START").assertTextEquals("0:00.1")
        compose.onNodeWithTag("clip-END").assertTextEquals("0:08.9")
        compose.onNodeWithText("Use clip · 0:08.8").performClick()
        assertNull(saved)
        compose.onNodeWithText("Save").performClick()
        assertEquals(MeeqatSound.HIJAZ_DAWN, saved?.first)
        assertEquals(AudioPlaybackDuration.Custom(MeeqatSound.HIJAZ_DAWN, ClipRange(100, 8900)), saved?.second)
    }

    @Test fun dragBothEdgesThenZoomResetAndPreventCrossing() {
        var saved: ClipRange? = null
        compose.setContent {
            MeeqatTheme {
                ClipControls("Example", MeeqatSound.HIJAZ_DAWN, null, 9000, FloatArray(200), null, { saved = it })
            }
        }
        val waveform = compose.onNodeWithTag("clipWaveform")
        waveform.performTouchInput {
            swipe(Offset(width * .075f, centerY), Offset(width * .25f, centerY))
            swipe(Offset(width * .925f, centerY), Offset(width * .7f, centerY))
        }
        compose.onNodeWithContentDescription("Zoom to selection").performClick()
        compose.onNodeWithContentDescription("Show full recording").performClick()
        compose.onNodeWithText("Reset").performClick()
        compose.onNodeWithTag("clip-START").assertTextEquals("0:00.0")
        compose.onNodeWithTag("clip-END").assertTextEquals("0:09.0")
        waveform.performTouchInput { swipe(Offset(width * .925f, centerY), Offset(0f, centerY)) }
        compose.onNodeWithText("Use clip · 0:00.1").performClick()
        assertEquals(ClipRange(0, 100), saved)
    }
}
