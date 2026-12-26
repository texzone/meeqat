package com.meeqat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.data.updater.MarkdownBlock
import com.meeqat.app.data.updater.MarkdownRun
import com.meeqat.app.data.updater.ReleaseNotesMarkdown
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder

private val ReadableBodyIvory = IvoryText.copy(alpha = 0.86f)
private val InlineCodeBg = ChampagneGold.copy(alpha = 0.14f)

/**
 * Renders full GitHub release notes Markdown cleanly in Meeqat's nocturnal gold palette without truncation.
 */
@Composable
internal fun ReleaseNotesView(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { ReleaseNotesMarkdown.parse(markdown) }
    if (blocks.isEmpty()) return

    val containerShape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(ObsidianDeep.copy(alpha = 0.65f))
            .border(1.dp, SubtleBorder, containerShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            MarkdownBlockItem(block = block, isFirst = index == 0)
        }
    }
}

@Composable
private fun MarkdownBlockItem(block: MarkdownBlock, isFirst: Boolean) {
    val bodyStyle = MeeqatTypography.bodyMedium.copy(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = ReadableBodyIvory,
    )
    when (block) {
        is MarkdownBlock.Heading -> {
            val isMajor = block.level <= 2
            val headingStyle = if (isMajor) {
                MeeqatTypography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp, color = IvoryText)
            } else {
                MeeqatTypography.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, color = ChampagneGold)
            }
            Text(
                text = buildRunsAnnotatedString(
                    runs = block.runs,
                    baseColor = headingStyle.color,
                    defaultBold = true,
                    codeSizeSp = if (isMajor) 14f else 12.5f,
                ),
                style = headingStyle,
                modifier = Modifier.padding(top = if (isFirst) 0.dp else 4.dp),
            )
        }

        is MarkdownBlock.Paragraph -> {
            Text(
                text = buildRunsAnnotatedString(block.runs, ReadableBodyIvory, defaultBold = false),
                style = bodyStyle,
            )
        }

        is MarkdownBlock.BulletItem -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (block.depth * 14).dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(if (block.depth == 0) 5.5.dp else 4.5.dp)
                        .clip(CircleShape)
                        .background(if (block.depth == 0) ChampagneGold else ChampagneGold.copy(alpha = 0.65f)),
                )
                Text(
                    text = buildRunsAnnotatedString(block.runs, ReadableBodyIvory, defaultBold = false),
                    style = bodyStyle,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is MarkdownBlock.NumberedItem -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (block.depth * 14).dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "${block.number}.",
                    style = MeeqatTypography.labelMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = ChampagneGold,
                    ),
                    modifier = Modifier.widthIn(min = 20.dp),
                )
                Text(
                    text = buildRunsAnnotatedString(block.runs, ReadableBodyIvory, defaultBold = false),
                    style = bodyStyle,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is MarkdownBlock.Blockquote -> {
            val quoteShape = RoundedCornerShape(8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(quoteShape)
                    .background(ObsidianElevated.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(ChampagneGold.copy(alpha = 0.75f)),
                )
                Text(
                    text = buildRunsAnnotatedString(block.runs, MutedIvory, defaultBold = false),
                    style = bodyStyle.copy(color = MutedIvory),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is MarkdownBlock.CodeBlock -> {
            val codeShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(codeShape)
                    .background(ObsidianDeep)
                    .border(1.dp, SubtleBorder, codeShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = block.code,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = ChampagneGold,
                    ),
                )
            }
        }

        MarkdownBlock.Divider -> {
            HorizontalDivider(color = SubtleBorder, modifier = Modifier.padding(vertical = 2.dp))
        }
    }
}

private fun buildRunsAnnotatedString(
    runs: List<MarkdownRun>,
    baseColor: Color,
    defaultBold: Boolean,
    codeSizeSp: Float = 12.5f,
): AnnotatedString = buildAnnotatedString {
    for (run in runs) {
        val isBold = run.bold || defaultBold
        val decoration = when {
            run.strikethrough && run.linkUrl != null ->
                TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
            run.strikethrough -> TextDecoration.LineThrough
            run.linkUrl != null -> TextDecoration.Underline
            else -> null
        }
        val spanStyle = if (run.code) {
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = codeSizeSp.sp,
                fontWeight = FontWeight.Medium,
                color = ChampagneGold,
                background = InlineCodeBg,
                textDecoration = decoration,
            )
        } else {
            SpanStyle(
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
                fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                color = when {
                    run.linkUrl != null -> ChampagneGold
                    isBold -> IvoryText
                    else -> baseColor
                },
                textDecoration = decoration,
            )
        }

        if (run.linkUrl != null) {
            val link = LinkAnnotation.Url(
                url = run.linkUrl,
                styles = TextLinkStyles(style = spanStyle),
            )
            pushLink(link)
            append(run.text)
            pop()
        } else {
            pushStyle(spanStyle)
            append(run.text)
            pop()
        }
    }
}
