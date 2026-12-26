package com.meeqat.app.data.updater

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.meeqat.app.ui.screens.ReleaseNotesView
import com.meeqat.app.ui.theme.MeeqatTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ReleaseNotesMarkdownTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun parsesFullGitHubReleaseNotesWithAllBlocksAndInlineFormatting() {
        val md = """
            <!-- hidden comment -->
            ## Randomize Night Skies wallpaper order

            Shuffle your rotating Night Skies lineup with *one* tap (`meeqat_state_v1` preserved).

            - **Randomize order (Settings → Live wallpaper)** — Tap **Randomize order** right next to `Change at each prayer` to shuffle immediately.
              - Sub-detail with ~~old~~ new behavior and [Release page](https://github.com/texzone/meeqat-android) plus [unsafe](javascript:alert(1)).
            1. First numbered step
            2. Second numbered step

            > Note: works offline once skies are downloaded.

            ---

            ```sh
            sha256sum meeqat-1.0.24.apk
            ```

            **Full Changelog**: https://github.com/texzone/meeqat-android/compare/v1.0.23...v1.0.24
        """.trimIndent()

        val blocks = ReleaseNotesMarkdown.parse(md)
        assertEquals(10, blocks.size)
        assertEquals(
            MarkdownBlock.Heading(2, listOf(MarkdownRun("Randomize Night Skies wallpaper order"))),
            blocks[0],
        )

        val intro = blocks[1] as MarkdownBlock.Paragraph
        assertTrue(intro.runs.any { it.text == "one" && it.italic })
        assertTrue(intro.runs.any { it.text == "meeqat_state_v1" && it.code && !it.italic })

        val bullet = blocks[2] as MarkdownBlock.BulletItem
        assertEquals(0, bullet.depth)
        assertEquals(MarkdownRun("Randomize order (Settings → Live wallpaper)", bold = true), bullet.runs.first())
        assertTrue(bullet.runs.any { it.text == "Change at each prayer" && it.code })

        val subBullet = blocks[3] as MarkdownBlock.BulletItem
        assertEquals(1, subBullet.depth)
        assertTrue(subBullet.runs.any { it.text == "old" && it.strikethrough })
        assertTrue(subBullet.runs.any { it.text == "Release page" && it.linkUrl == "https://github.com/texzone/meeqat-android" })
        assertTrue(subBullet.runs.any { it.text.contains("unsafe") && it.linkUrl == null })
        assertTrue(subBullet.runs.none { it.linkUrl?.contains("javascript") == true })

        assertEquals(MarkdownBlock.NumberedItem("1", 0, listOf(MarkdownRun("First numbered step"))), blocks[4])
        assertEquals(MarkdownBlock.NumberedItem("2", 0, listOf(MarkdownRun("Second numbered step"))), blocks[5])
        assertEquals(MarkdownBlock.Blockquote(listOf(MarkdownRun("Note: works offline once skies are downloaded."))), blocks[6])
        assertEquals(MarkdownBlock.Divider, blocks[7])
        assertEquals(MarkdownBlock.CodeBlock("sh", "sha256sum meeqat-1.0.24.apk"), blocks[8])

        val footer = blocks[9] as MarkdownBlock.Paragraph
        assertTrue(
            footer.runs.any {
                it.text == "v1.0.23...v1.0.24" &&
                    it.linkUrl == "https://github.com/texzone/meeqat-android/compare/v1.0.23...v1.0.24"
            },
        )

        assertEquals(
            listOf(MarkdownRun("Keep meeqat_state_v1 intact.")),
            ReleaseNotesMarkdown.parseInline("Keep meeqat_state_v1 intact."),
        )

        val date = ReleaseNotesMarkdown.formatPublishedDate("2026-12-25T19:35:00Z", Locale.US)
        assertTrue(date != null && date.contains("2026") && date.contains("25"))
        assertNull(ReleaseNotesMarkdown.formatPublishedDate("not-a-date", Locale.US))
    }

    @Test
    fun releaseNotesViewRendersFullFormattedContentWithoutRawMarkdownOrTruncation() {
        val longNotes = """
            ## Major Update Heading

            This release includes several detailed improvements across both live wallpapers and prayer notifications so you never miss a detail.

            - **First highlight** — Detailed explanation of the first change spanning plenty of characters to verify nothing gets cut off early.
            - **Second highlight** — Another complete bullet with `MQ1-` setup code support and additional details well past 400 characters.
            - **Final highlight** — Completely visible closing line at the very end of the changelog.
        """.trimIndent()
        assertTrue(longNotes.length > 420)

        composeRule.setContent {
            MeeqatTheme {
                ReleaseNotesView(markdown = longNotes)
            }
        }

        composeRule.onNodeWithText("Major Update Heading").assertIsDisplayed()
        composeRule.onNodeWithText("## Major Update Heading").assertDoesNotExist()
        composeRule.onNodeWithText("Completely visible closing line at the very end of the changelog.", substring = true)
            .assertIsDisplayed()
    }
}
