package com.meeqat.app.data.updater

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal data class MarkdownRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strikethrough: Boolean = false,
    val code: Boolean = false,
    val linkUrl: String? = null,
)

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val runs: List<MarkdownRun>) : MarkdownBlock
    data class Paragraph(val runs: List<MarkdownRun>) : MarkdownBlock
    data class BulletItem(val depth: Int, val runs: List<MarkdownRun>) : MarkdownBlock
    data class NumberedItem(val number: String, val depth: Int, val runs: List<MarkdownRun>) : MarkdownBlock
    data class Blockquote(val runs: List<MarkdownRun>) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Lightweight, dependency-free GitHub Releases Markdown parser mirrored with macOS `ReleaseNotesMarkdown.swift`.
 */
internal object ReleaseNotesMarkdown {
    private val htmlCommentRegex = Regex("""<!--[\s\S]*?-->""")

    fun parse(raw: String): List<MarkdownBlock> {
        val normalized = htmlCommentRegex.replace(raw, "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val lines = normalized.split('\n')

        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fence = trimmed.substring(0, 3)
                val lang = trimmed.substring(3).trim().ifEmpty { null }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    if (lines[i].trim().startsWith(fence)) {
                        i++
                        break
                    }
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            if (isHorizontalRule(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            val heading = parseHeading(trimmed)
            if (heading != null) {
                blocks.add(MarkdownBlock.Heading(heading.first, parseInline(heading.second)))
                i++
                continue
            }

            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size) {
                    val qTrim = lines[i].trim()
                    if (!qTrim.startsWith(">")) break
                    var content = qTrim.drop(1)
                    if (content.startsWith(" ")) content = content.drop(1)
                    quoteLines.add(content)
                    i++
                }
                val joined = quoteLines.joinToString("\n").trim()
                if (joined.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Blockquote(parseInline(joined)))
                }
                continue
            }

            val bullet = parseBulletLine(line)
            if (bullet != null) {
                val itemLines = mutableListOf(bullet.second)
                i++
                while (i < lines.size) {
                    val next = lines[i]
                    val nextTrim = next.trim()
                    if (nextTrim.isEmpty() || isBlockBoundary(next, nextTrim)) break
                    itemLines.add(nextTrim)
                    i++
                }
                blocks.add(MarkdownBlock.BulletItem(bullet.first, parseInline(itemLines.joinToString(" "))))
                continue
            }

            val numbered = parseNumberedLine(line)
            if (numbered != null) {
                val itemLines = mutableListOf(numbered.third)
                i++
                while (i < lines.size) {
                    val next = lines[i]
                    val nextTrim = next.trim()
                    if (nextTrim.isEmpty() || isBlockBoundary(next, nextTrim)) break
                    itemLines.add(nextTrim)
                    i++
                }
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numbered.second,
                        depth = numbered.first,
                        runs = parseInline(itemLines.joinToString(" ")),
                    ),
                )
                continue
            }

            val paraLines = mutableListOf(trimmed)
            i++
            while (i < lines.size) {
                val next = lines[i]
                val nextTrim = next.trim()
                if (nextTrim.isEmpty() || isBlockBoundary(next, nextTrim)) break
                paraLines.add(nextTrim)
                i++
            }
            blocks.add(MarkdownBlock.Paragraph(parseInline(paraLines.joinToString(" "))))
        }

        return blocks
    }

    fun parseInline(input: String): List<MarkdownRun> {
        val out = mutableListOf<MarkdownRun>()
        parseInlineRecursive(
            text = input,
            start = 0,
            end = input.length,
            bold = false,
            italic = false,
            strikethrough = false,
            linkUrl = null,
            out = out,
        )
        return coalesce(out)
    }

    fun formatPublishedDate(isoString: String, locale: Locale = Locale.getDefault()): String? {
        val trimmed = isoString.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val instant = Instant.parse(trimmed)
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale)
                .format(instant.atZone(ZoneId.systemDefault()).toLocalDate())
        }.getOrNull()
    }

    private fun isBlockBoundary(line: String, trimmed: String): Boolean {
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) return true
        if (isHorizontalRule(trimmed)) return true
        if (parseHeading(trimmed) != null) return true
        if (trimmed.startsWith(">")) return true
        if (parseBulletLine(line) != null) return true
        if (parseNumberedLine(line) != null) return true
        return false
    }

    private fun isHorizontalRule(trimmed: String): Boolean {
        val stripped = trimmed.filterNot { it == ' ' || it == '\t' }
        if (stripped.length < 3) return false
        val first = stripped[0]
        if (first != '-' && first != '*' && first != '_') return false
        return stripped.all { it == first }
    }

    private fun parseHeading(trimmed: String): Pair<Int, String>? {
        var count = 0
        while (count < trimmed.length && trimmed[count] == '#') count++
        if (count !in 1..6 || count >= trimmed.length) return null
        if (trimmed[count] != ' ' && trimmed[count] != '\t') return null
        var content = trimmed.substring(count).trim()
        while (content.endsWith('#')) {
            val withoutHash = content.dropLast(1)
            if (withoutHash.isEmpty() || withoutHash.last() == ' ' || withoutHash.last() == '\t') {
                content = withoutHash.trim()
            } else {
                break
            }
        }
        return count to content
    }

    private fun leadingIndentDepth(line: String): Pair<Int, String> {
        var spaces = 0
        var idx = 0
        while (idx < line.length) {
            when (line[idx]) {
                ' ' -> spaces++
                '\t' -> spaces += 2
                else -> break
            }
            idx++
        }
        return (spaces / 2).coerceAtMost(2) to line.substring(idx)
    }

    private fun parseBulletLine(line: String): Pair<Int, String>? {
        val (depth, rest) = leadingIndentDepth(line)
        if (rest.length < 2) return null
        val marker = rest[0]
        if (marker != '-' && marker != '*' && marker != '+') return null
        if (rest[1] != ' ' && rest[1] != '\t') return null
        val content = rest.substring(2).trim()
        return if (content.isEmpty()) null else depth to content
    }

    private fun parseNumberedLine(line: String): Triple<Int, String, String>? {
        val (depth, rest) = leadingIndentDepth(line)
        var idx = 0
        while (idx < rest.length && rest[idx] in '0'..'9') idx++
        if (idx == 0 || idx > 3 || idx + 1 >= rest.length) return null
        val sep = rest[idx]
        if (sep != '.' && sep != ')') return null
        if (rest[idx + 1] != ' ' && rest[idx + 1] != '\t') return null
        val number = rest.substring(0, idx)
        val content = rest.substring(idx + 2).trim()
        return if (content.isEmpty()) null else Triple(depth, number, content)
    }

    private fun parseInlineRecursive(
        text: String,
        start: Int,
        end: Int,
        bold: Boolean,
        italic: Boolean,
        strikethrough: Boolean,
        linkUrl: String?,
        out: MutableList<MarkdownRun>,
    ) {
        val buf = StringBuilder()
        fun flush() {
            if (buf.isNotEmpty()) {
                out.add(MarkdownRun(buf.toString(), bold, italic, strikethrough, false, linkUrl))
                buf.setLength(0)
            }
        }

        var i = start
        while (i < end) {
            val ch = text[i]

            if (ch == '\\' && i + 1 < end && isEscapable(text[i + 1])) {
                buf.append(text[i + 1])
                i += 2
                continue
            }

            if (ch == '`') {
                var tickCount = 0
                while (i + tickCount < end && text[i + tickCount] == '`') tickCount++
                val codeStart = i + tickCount
                val closeIdx = findClosingTicks(text, codeStart, end, tickCount)
                if (closeIdx != null) {
                    flush()
                    val rawCode = text.substring(codeStart, closeIdx).trim()
                    if (rawCode.isNotEmpty()) {
                        out.add(MarkdownRun(rawCode, bold, italic, strikethrough, true, linkUrl))
                    }
                    i = closeIdx + tickCount
                    continue
                }
            }

            if (ch == '[' && linkUrl == null) {
                val parsedLink = parseLink(text, i, end)
                if (parsedLink != null) {
                    flush()
                    val safeUrl = parsedLink.second.takeIf(::isSafeWebUrl)
                    parseInlineRecursive(text, i + 1, parsedLink.first, bold, italic, strikethrough, safeUrl, out)
                    i = parsedLink.third
                    continue
                }
            }

            if (ch == 'h' && linkUrl == null) {
                val bare = parseBareUrl(text, i, end)
                if (bare != null) {
                    flush()
                    out.add(MarkdownRun(friendlyUrlLabel(bare.first), bold, italic, strikethrough, false, bare.first))
                    i = bare.second
                    continue
                }
            }

            if ((ch == '*' || ch == '_') && i + 2 < end && text[i + 1] == ch && text[i + 2] == ch &&
                canOpenEmphasis(text, i, ch, start)
            ) {
                val close = findClosingDelimiter(text, i + 3, end, ch, 3)
                if (close != null) {
                    flush()
                    parseInlineRecursive(text, i + 3, close, true, true, strikethrough, linkUrl, out)
                    i = close + 3
                    continue
                }
            }

            if ((ch == '*' || ch == '_') && i + 1 < end && text[i + 1] == ch &&
                canOpenEmphasis(text, i, ch, start)
            ) {
                val close = findClosingDelimiter(text, i + 2, end, ch, 2)
                if (close != null) {
                    flush()
                    parseInlineRecursive(text, i + 2, close, true, italic, strikethrough, linkUrl, out)
                    i = close + 2
                    continue
                }
            }

            if (ch == '~' && i + 1 < end && text[i + 1] == '~') {
                val close = findClosingDelimiter(text, i + 2, end, '~', 2)
                if (close != null) {
                    flush()
                    parseInlineRecursive(text, i + 2, close, bold, italic, true, linkUrl, out)
                    i = close + 2
                    continue
                }
            }

            if ((ch == '*' || ch == '_') && canOpenEmphasis(text, i, ch, start) &&
                i + 1 < end && !text[i + 1].isWhitespace()
            ) {
                val close = findClosingDelimiter(text, i + 1, end, ch, 1)
                if (close != null) {
                    flush()
                    parseInlineRecursive(text, i + 1, close, bold, true, strikethrough, linkUrl, out)
                    i = close + 1
                    continue
                }
            }

            buf.append(ch)
            i++
        }
        flush()
    }

    private fun isEscapable(ch: Char): Boolean = ch in "\\`*_{}[]()#+-.!~>"

    private fun canOpenEmphasis(text: String, index: Int, delim: Char, start: Int): Boolean {
        if (delim == '_' && index > start && text[index - 1].isLetterOrDigit()) return false
        return true
    }

    private fun findClosingTicks(text: String, start: Int, end: Int, count: Int): Int? {
        var i = start
        while (i + count <= end) {
            if (text[i] == '`') {
                var n = 0
                while (i + n < end && text[i + n] == '`') n++
                if (n == count) return i
                i += n
                continue
            }
            i++
        }
        return null
    }

    private fun findClosingDelimiter(text: String, start: Int, end: Int, delim: Char, count: Int): Int? {
        var i = start
        while (i + count <= end) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == '`') {
                var n = 0
                while (i + n < end && text[i + n] == '`') n++
                val close = findClosingTicks(text, i + n, end, n)
                if (close != null) {
                    i = close + n
                    continue
                }
            }
            var matches = true
            for (k in 0 until count) {
                if (text[i + k] != delim) {
                    matches = false
                    break
                }
            }
            if (matches && i > start && !text[i - 1].isWhitespace()) {
                if (delim == '_' && i + count < end && text[i + count].isLetterOrDigit()) {
                    i++
                    continue
                }
                return i
            }
            i++
        }
        return null
    }

    private fun parseLink(text: String, start: Int, end: Int): Triple<Int, String, Int>? {
        var depth = 0
        var i = start
        var labelEnd = -1
        while (i < end) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == '[') depth++
            else if (text[i] == ']') {
                depth--
                if (depth == 0) {
                    labelEnd = i
                    break
                }
            }
            i++
        }
        if (labelEnd <= start + 1 || labelEnd + 1 >= end || text[labelEnd + 1] != '(') return null
        var pDepth = 0
        var j = labelEnd + 2
        while (j < end) {
            when {
                text[j] == '(' -> pDepth++
                text[j] == ')' -> {
                    if (pDepth == 0) {
                        val url = text.substring(labelEnd + 2, j).trim()
                        return if (url.isEmpty()) null else Triple(labelEnd, url, j + 1)
                    }
                    pDepth--
                }
                text[j].isWhitespace() -> return null
            }
            j++
        }
        return null
    }

    private fun parseBareUrl(text: String, start: Int, end: Int): Pair<String, Int>? {
        val prefix = "https://"
        if (start + prefix.length >= end || !text.regionMatches(start, prefix, 0, prefix.length)) return null
        var j = start + prefix.length
        while (j < end && !text[j].isWhitespace() && text[j] != ')' && text[j] != ']' && text[j] != '>') j++
        while (j > start + prefix.length && text[j - 1] in ".,;:!?") j--
        val url = text.substring(start, j)
        return if (url.length > prefix.length) url to j else null
    }

    private fun isSafeWebUrl(raw: String): Boolean {
        val lower = raw.lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    private fun friendlyUrlLabel(url: String): String {
        val marker = "/compare/"
        val idx = url.indexOf(marker)
        return if (idx >= 0) url.substring(idx + marker.length) else url
    }

    private fun coalesce(runs: List<MarkdownRun>): List<MarkdownRun> {
        val merged = mutableListOf<MarkdownRun>()
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null &&
                last.bold == run.bold &&
                last.italic == run.italic &&
                last.strikethrough == run.strikethrough &&
                last.code == run.code &&
                last.linkUrl == run.linkUrl
            ) {
                merged[merged.lastIndex] = last.copy(text = last.text + run.text)
            } else {
                merged.add(run)
            }
        }
        return merged
    }
}
