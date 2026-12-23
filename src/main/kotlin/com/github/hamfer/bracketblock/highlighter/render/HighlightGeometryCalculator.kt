package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.editor.ex.util.EditorUtil
import kotlin.math.max

/** Pure geometry calculator — no rendering, no Graphics2D. Returns paint lines only. */
object HighlightGeometryCalculator {

    /**
     * The visual-line metrics the calculator needs from an editor. Keeping this as
     * an interface lets tests supply deterministic fake coordinates without a real
     * editor, and lets the calculation logic stay independent from IntelliJ editor
     * rendering state.
     */
    interface EditorGeometry {
        fun visualLineOfOffset(offset: Int): Int
        fun xAtOffset(offset: Int): Int
        fun rightXOfVisualLine(visualLine: Int): Int
        val contentLeftInset: Int
    }

    /** Adapter from a real editor to [EditorGeometry]. */
    fun editorGeometry(editor: Editor): EditorGeometry = object : EditorGeometry {
        override fun visualLineOfOffset(offset: Int): Int =
            editor.offsetToVisualPosition(offset).line

        override fun xAtOffset(offset: Int): Int =
            editor.visualPositionToXY(editor.offsetToVisualPosition(offset)).x

        override fun rightXOfVisualLine(visualLine: Int): Int {
            val lastColumn = EditorUtil.getLastVisualLineColumnNumber(editor, visualLine)
            return editor.visualPositionToXY(VisualPosition(visualLine, lastColumn)).x
        }

        override val contentLeftInset: Int
            get() = editor.contentComponent.insets.left
    }

    /** Calculate paint lines for the given editor and brace pair. */
    fun calculate(editor: Editor, bracePair: BracePair, settings: PluginSettingsState): List<HighlightPaintLine> =
        calculate(editor.document, bracePair, settings, editorGeometry(editor))

    /**
     * Testable core: computes paint lines from a document, brace pair, settings and
     * abstract visual geometry. No editor instance is touched.
     */
    fun calculate(
        document: Document,
        bracePair: BracePair,
        settings: PluginSettingsState,
        geometry: EditorGeometry
    ): List<HighlightPaintLine> {
        val textLength = document.textLength
        if (textLength == 0) return emptyList()
        val start = bracePair.leftBrace.offset.coerceIn(0, textLength)
        val end = bracePair.rightBrace.offset.coerceIn(start, textLength)
        if (start >= end) return emptyList()
        return calculate(
            document, start, end, settings, geometry,
            displayLeftBrace = bracePair.leftBrace.text,
            displayRightBrace = bracePair.rightBrace.text
        )
    }

    /**
     * Calculates paint lines from a brace pair spanning [startOffset, endOffset).
     * Delimiters are detected from the document text so multi-character literal
     * delimiters (triple quotes) work without the caller passing them.
     */
    fun calculate(
        document: Document,
        startOffset: Int,
        endOffset: Int,
        settings: PluginSettingsState,
        geometry: EditorGeometry
    ): List<HighlightPaintLine> = calculate(
        document, startOffset, endOffset, settings, geometry,
        displayLeftBrace = null, displayRightBrace = null
    )

    /**
     * Core variant that accepts explicitly coloured delimiters. When [displayLeftBrace] /
     * [displayRightBrace] carry the full tag text (e.g. `<title>` / `</title>`), the
     * delimiter span is that text length even though [startOffset] points at the tag's
     * first character.
     */
    fun calculate(
        document: Document,
        startOffset: Int,
        endOffset: Int,
        settings: PluginSettingsState,
        geometry: EditorGeometry,
        displayLeftBrace: String?,
        displayRightBrace: String?
    ): List<HighlightPaintLine> {
        val textLength = document.textLength
        if (textLength == 0) return emptyList()
        val start = startOffset.coerceIn(0, textLength)
        val end = endOffset.coerceIn(start, textLength)
        if (start >= end) return emptyList()

        val extractedLeft = extractBraceText(document, start, true)
        val (extractedRight, extractedRightStart) =
            extractBraceTextWithStart(document, end - 1, false)
        // For tag pairs (<title> .. </title>) the delimiter is the whole tag, not the
        // single bracket character extracted from the range edges.
        val openingBraceText = displayLeftBrace?.takeIf { _tagLike(it) } ?: extractedLeft
        val closingBraceText: String
        val closingBraceStartOffset: Int
        if (displayRightBrace != null && _tagLike(displayRightBrace)) {
            closingBraceText = displayRightBrace
            closingBraceStartOffset = end - displayRightBrace.length
        } else {
            closingBraceText = extractedRight
            closingBraceStartOffset = extractedRightStart
        }
        val openingDelimiterEnd = start + openingBraceText.length
        val closingDelimiterEnd = closingBraceStartOffset + closingBraceText.length
        val excludeBraceChars = settings.excludeBracesFromHighlight
        val excludeIndent = settings.excludeBracesFromHighlight && settings.excludeIndentWhenBracesTrimmed

        var startDocumentLine = document.getLineNumber(start)
        var endDocumentLine = document.getLineNumber(end)
        val trimming = computeTrimming(
            document,
            startDocumentLine,
            endDocumentLine,
            openingDelimiterEnd,
            closingBraceStartOffset,
            excludeBraceChars
        )
        if (startDocumentLine != endDocumentLine) {
            if (trimming.trimStartLine) startDocumentLine++
            if (trimming.trimEndLine) endDocumentLine--
            if (startDocumentLine > endDocumentLine) return emptyList()
        }

        val adjustedStart = when {
            trimming.excludeStartDelimiter -> openingDelimiterEnd
            trimming.trimStartLine -> document.getLineStartOffset(startDocumentLine)
            else -> start
        }
        val adjustedEnd = when {
            trimming.excludeEndDelimiter -> closingBraceStartOffset
            trimming.trimEndLine -> document.getLineEndOffset(endDocumentLine)
            else -> end
        }
        val startOffsetFinal = if (excludeIndent && trimming.trimStartLine) {
            firstNonWhitespaceOffset(document, startDocumentLine) ?: adjustedStart
        } else adjustedStart

        val visualStart = geometry.visualLineOfOffset(document.getLineStartOffset(startDocumentLine))
        val visualEnd = geometry.visualLineOfOffset(document.getLineEndOffset(endDocumentLine))
        val startX = geometry.xAtOffset(startOffsetFinal)
        var endX = geometry.xAtOffset(adjustedEnd)
        endX = extendClosingLineEnd(
            document, geometry, closingBraceStartOffset,
            closingDelimiterEnd, endX, adjustedEnd
        )
        val maxRightX = rightMostX(geometry, visualStart, visualEnd, endX, startX)
        if (trimming.trimEndLine) endX = maxRightX

        // When indent exclusion is active, find the minimum first-content X across
        // the visible body lines in one pass, then emit every line's paint span.
        val contentLeft = geometry.contentLeftInset
        val startTrimmed = trimming.trimStartLine
        var minIndentX: Int? = null
        if (excludeIndent) {
            val fromLine = if (startTrimmed) startDocumentLine else startDocumentLine + 1
            for (line in fromLine..endDocumentLine) {
                val offset = firstNonWhitespaceOffset(document, line) ?: continue
                val x = geometry.xAtOffset(offset)
                if (minIndentX == null || x < minIndentX) minIndentX = x
            }
        }

        val result = ArrayList<HighlightPaintLine>(maxOf(0, visualEnd - visualStart + 1))
        for (line in visualStart..visualEnd) {
            val left = when {
                line == visualStart && startTrimmed && minIndentX != null -> minIndentX
                line == visualStart -> startX
                excludeIndent && minIndentX != null -> minIndentX
                else -> contentLeft
            }
            val right = if (line == visualEnd) endX else maxRightX
            if (right > left) result.add(HighlightPaintLine(line, left, right))
        }
        return result
    }

    // --- pure byte/text helpers (internal for direct tests) ---

    internal data class Trimming(
        val trimStartLine: Boolean = false,
        val trimEndLine: Boolean = false,
        val excludeStartDelimiter: Boolean = false,
        val excludeEndDelimiter: Boolean = false
    )

    internal fun computeTrimming(
        document: Document,
        startLine: Int,
        endLine: Int,
        openingDelimiterEnd: Int,
        closingBraceStartOffset: Int,
        excludeBraceChars: Boolean
    ): Trimming {
        val text = document.immutableCharSequence
        val textLength = document.textLength
        val mayTrim = startLine != endLine

        val openingStart = openingDelimiterEnd.coerceIn(0, textLength)
        val openingRest = if (mayTrim) {
            val lineEnd = document.getLineEndOffset(startLine).coerceIn(0, textLength)
            if (openingStart >= lineEnd) text.subSequence(0, 0)
            else text.subSequence(openingStart, lineEnd)
        } else {
            val closeStart = closingBraceStartOffset.coerceIn(openingStart, textLength)
            text.subSequence(openingStart, closeStart)
        }
        val closingRest = if (mayTrim) {
            val lineStart = document.getLineStartOffset(endLine).coerceIn(0, textLength)
            val closeStart = closingBraceStartOffset.coerceIn(lineStart, textLength)
            if (closeStart <= lineStart) text.subSequence(0, 0)
            else text.subSequence(lineStart, closeStart)
        } else {
            openingRest
        }

        val trimStart = mayTrim && excludeBraceChars && openingRest.isBlank()
        val trimEnd = mayTrim && excludeBraceChars && closingRest.isBlank()
        val excludeStartDelimiter = if (mayTrim) {
            !trimStart && excludeBraceChars && openingRest.isNotBlank()
        } else {
            excludeBraceChars
        }
        val excludeEndDelimiter = if (mayTrim) {
            !trimEnd && excludeBraceChars && closingRest.isNotBlank()
        } else {
            excludeBraceChars
        }
        return Trimming(trimStart, trimEnd, excludeStartDelimiter, excludeEndDelimiter)
    }

    private fun extendClosingLineEnd(
        document: Document,
        geometry: EditorGeometry,
        closingBraceStartOffset: Int,
        closingDelimiterEnd: Int,
        endX: Int,
        effectiveEndOffset: Int
    ): Int {
        if (effectiveEndOffset <= closingDelimiterEnd) return endX
        val line = document.getLineNumber(closingBraceStartOffset.coerceIn(0, document.textLength))
        val lineEnd = document.getLineEndOffset(line)
        val hasSuffix = closingDelimiterEnd < lineEnd &&
            document.immutableCharSequence.subSequence(closingDelimiterEnd, lineEnd).isNotBlank()
        return if (hasSuffix) geometry.xAtOffset(lineEnd) else endX
    }

    private fun rightMostX(geometry: EditorGeometry, start: Int, end: Int, endX: Int, startX: Int): Int {
        var right = endX
        if (start != end) {
            for (line in start..end) {
                val x = geometry.rightXOfVisualLine(line)
                if (x > right) right = x
            }
        }
        return max(startX + 1, right)
    }

    private fun firstNonWhitespaceOffset(
        document: Document,
        line: Int
    ): Int? {
        val start = document.getLineStartOffset(line)
        val endOffset = document.getLineEndOffset(line)
        val text = document.immutableCharSequence
        var i = start
        while (i < endOffset) {
            if (!text[i].isWhitespace()) return i
            i++
        }
        return null
    }

    /** Extract brace text from document, handling multi-char braces like triple quotes. */
    internal fun extractBraceText(
        document: Document,
        offset: Int,
        isOpening: Boolean
    ): String = extractBraceTextWithStart(document, offset, isOpening).first

    /** Extract brace text and its start offset from document, handling multi-char braces like triple quotes and heredoc markers. */
    internal fun extractBraceTextWithStart(
        document: Document,
        offset: Int,
        isOpening: Boolean
    ): Pair<String, Int> {
        val text = document.immutableCharSequence
        val len = text.length
        if (offset !in 0 until len) return "" to offset
        val firstChar = text[offset]
        heredocDelimiter(text, offset, isOpening)?.let { return it }
        if (firstChar != '"' && firstChar != '\'' && firstChar != '`') {
            return firstChar.toString() to offset
        }
        var count = 1
        var startOffset = offset
        if (isOpening) {
            while (offset + count < len && text[offset + count] == firstChar) count++
        } else {
            var backCount = 0
            while (offset - backCount >= 0 && text[offset - backCount] == firstChar) backCount++
            count = backCount
            startOffset = offset - count + 1
        }
        return text.subSequence(startOffset, startOffset + count).toString() to startOffset
    }

    /**
     * Heredoc delimiters are not repeated single characters: the opener is a
     * `<<~TAG`/`<<-TAG` token and the closer is the tag alone on its own line.
     */
    private fun heredocDelimiter(text: CharSequence, offset: Int, isOpening: Boolean): Pair<String, Int>? {
        val len = text.length
        if (isOpening) {
            if (text[offset] != '<' || offset + 1 >= len || text[offset + 1] != '<') return null
            var end = offset + 2
            if (end < len && (text[end] == '~' || text[end] == '-')) end++
            val tagStart = end
            if (end >= len || !(text[end].isLetter() || text[end] == '_')) return null
            while (end < len && (text[end].isLetterOrDigit() || text[end] == '_')) end++
            if (end == tagStart) return null
            return text.subSequence(offset, end).toString() to offset
        }
        if (!(text[offset].isLetterOrDigit() || text[offset] == '_')) return null
        var start = offset
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) start--
        val lineStart = lineStartOffset(text, start)
        for (i in lineStart until start) {
            if (!text[i].isWhitespace()) return null
        }
        val tag = text.subSequence(start, offset + 1)
        if (tag.none { it.isLetter() || it == '_' }) return null
        return tag.toString() to start
    }

    private fun lineStartOffset(text: CharSequence, offset: Int): Int {
        var i = offset
        while (i > 0 && text[i - 1] != '\n' && text[i - 1] != '\r') i--
        return i
    }

    private fun _tagLike(text: String): Boolean =
        text.length >= 2 && text.startsWith("<") && text.endsWith(">")
}
