package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.editor.ex.util.EditorUtil
import kotlin.math.max

/** Pure geometry calculator — no rendering, no Graphics2D. Returns paint lines only.
 *  Singleton instance for performance. */
object HighlightGeometryCalculator {

    /** Calculate paint lines for the given editor and brace pair. */
    fun calculate(editor: Editor, bracePair: BracePair, settings: PluginSettingsState): List<HighlightPaintLine> {
        val document = editor.document
        if (document.textLength == 0) return emptyList()

        // bracePair.leftBrace.offset is inclusive start, rightBrace.offset is exclusive end
        val start = bracePair.leftBrace.offset.coerceIn(0, document.textLength)
        val end = bracePair.rightBrace.offset.coerceIn(start, document.textLength)
        if (start >= end) return emptyList()

        // Extract brace texts from document at the given offsets
        // Handle multi-character braces like triple quotes (""") by detecting quote sequences
        val openingBraceText = extractBraceText(document, start, true)
        val (closingBraceText, closingBraceStartOffset) = extractBraceTextWithStart(document, bracePair.rightBrace.offset - 1, false)

        val excludeBraceChars = settings.excludeBracesFromHighlight
        val trimBraceOnlyLines = settings.excludeBracesFromHighlight
        val excludeIndentWhenBracesTrimmed = settings.excludeIndentWhenBracesTrimmed

        var startDocumentLine = document.getLineNumber(start)
        var endDocumentLine = document.getLineNumber(end)

        // Delimiters: endOffset is exclusive end of brace text
        val openingDelimiterEnd = start + openingBraceText.length
        val closingDelimiterEnd = closingBraceStartOffset + closingBraceText.length

        val trimming = computeTrimming(document, startDocumentLine, endDocumentLine, openingDelimiterEnd, closingBraceStartOffset, closingBraceText, excludeBraceChars, trimBraceOnlyLines)
        if (startDocumentLine != endDocumentLine) {
            if (trimming.trimStartLine) startDocumentLine++
            if (trimming.trimEndLine) endDocumentLine--
            if (startDocumentLine > endDocumentLine) return emptyList()
        }

        val offsets = computeAdjustedOffsets(document, startDocumentLine, endDocumentLine, start, end, openingDelimiterEnd, closingBraceStartOffset, closingBraceText, trimming, excludeBraceChars, excludeIndentWhenBracesTrimmed)
        val visualStart = editor.offsetToVisualPosition(document.getLineStartOffset(startDocumentLine)).line
        val visualEnd = editor.offsetToVisualPosition(document.getLineEndOffset(endDocumentLine)).line
        val startX = xAt(editor, offsets.start)
        var endX = xAt(editor, offsets.end)
        endX = extendClosingLineEnd(editor, document, closingBraceStartOffset, closingBraceText, closingDelimiterEnd, endX, offsets.end)
        val maxRightX = rightMostX(editor, visualStart, visualEnd, endX, startX)
        if (trimming.trimEndLine) endX = maxRightX

        val contentLeft = editor.contentComponent.insets.left
        val indentByLine = firstContentXByVisualLine(editor, document, excludeIndentWhenBracesTrimmed, startDocumentLine, endDocumentLine)
        val minIndentX = minimumIndent(excludeIndentWhenBracesTrimmed, visualStart, visualEnd, indentByLine, trimming.wasStartLineTrimmed)
        val lineLeftEdges = backgroundLeftEdges(excludeIndentWhenBracesTrimmed, visualStart, visualEnd, startX, contentLeft, minIndentX, trimming.wasStartLineTrimmed)
        val paintLines = paintLines(excludeIndentWhenBracesTrimmed, visualStart, visualEnd, lineLeftEdges, minIndentX, maxRightX, endX, trimming.wasStartLineTrimmed)

        return paintLines
    }

    // --- private helpers ---

    private data class Trimming(
        val trimStartLine: Boolean = false,
        val trimEndLine: Boolean = false,
        val excludeStartDelimiter: Boolean = false,
        val excludeEndDelimiter: Boolean = false
    ) {
        val wasStartLineTrimmed get() = trimStartLine
        val wasEndLineTrimmed get() = trimEndLine
    }

    private data class Offsets(val start: Int, val end: Int)

    private fun computeTrimming(
        document: Document,
        startLine: Int,
        endLine: Int,
        openingDelimiterEnd: Int,
        closingBraceStartOffset: Int,
        closingBraceText: String,
        excludeBraceChars: Boolean,
        trimBraceOnlyLines: Boolean
    ): Trimming {
        val text = document.immutableCharSequence
        val mayTrim = startLine != endLine

        val openingRest = if (mayTrim) {
            text.subSequence(openingDelimiterEnd.coerceIn(0, document.textLength), document.getLineEndOffset(startLine))
        } else {
            // Single-line: content between opening and closing brace
            text.subSequence(openingDelimiterEnd.coerceIn(0, document.textLength), closingBraceStartOffset.coerceIn(openingDelimiterEnd, document.textLength))
        }

        val closingRest = if (mayTrim) {
            val lineStart = document.getLineStartOffset(endLine)
            text.subSequence(lineStart, closingBraceStartOffset.coerceIn(lineStart, document.textLength))
        } else {
            // Single-line: content before closing brace (same as openingRest for single-line)
            openingRest
        }

        val trimStart = mayTrim && trimBraceOnlyLines && openingRest?.isBlank() == true
        val trimEnd = mayTrim && trimBraceOnlyLines && closingRest?.isBlank() == true

        // For single-line, always exclude both delimiters when excludeBraceChars is enabled
        // For multi-line, only exclude delimiters on lines that aren't trimmed and have content
        val excludeStartDelimiter = if (mayTrim) {
            !trimStart && excludeBraceChars && openingRest?.isNotBlank() == true
        } else {
            excludeBraceChars
        }
        val excludeEndDelimiter = if (mayTrim) {
            !trimEnd && excludeBraceChars && closingRest?.isNotBlank() == true
        } else {
            excludeBraceChars
        }

        return Trimming(
            trimStartLine = trimStart,
            trimEndLine = trimEnd,
            excludeStartDelimiter = excludeStartDelimiter,
            excludeEndDelimiter = excludeEndDelimiter
        )
    }

    private fun computeAdjustedOffsets(
        document: Document,
        startLine: Int,
        endLine: Int,
        start: Int,
        end: Int,
        openingDelimiterEnd: Int,
        closingBraceStartOffset: Int,
        closingBraceText: String,
        trimming: Trimming,
        excludeBraceChars: Boolean,
        excludeIndentWhenBracesTrimmed: Boolean
    ): Offsets {
        var adjustedStart = when {
            trimming.excludeStartDelimiter -> openingDelimiterEnd
            trimming.trimStartLine -> document.getLineStartOffset(startLine)
            else -> start
        }
        var adjustedEnd = when {
            trimming.excludeEndDelimiter -> closingBraceStartOffset
            trimming.trimEndLine -> document.getLineEndOffset(endLine)
            else -> end
        }
        if (excludeIndentWhenBracesTrimmed && trimming.wasStartLineTrimmed) {
            adjustedStart = firstNonWhitespaceOffset(document, startLine) ?: adjustedStart
        }
        return Offsets(adjustedStart, adjustedEnd)
    }

    private fun extendClosingLineEnd(
        editor: Editor,
        document: Document,
        closingBraceStartOffset: Int,
        closingBraceText: String,
        closingDelimiterEnd: Int,
        endX: Int,
        effectiveEndOffset: Int
    ): Int {
        // Only extend if the highlighter range actually includes content after the closing brace
        if (effectiveEndOffset <= closingDelimiterEnd) return endX
        val line = document.getLineNumber(closingBraceStartOffset.coerceIn(0, document.textLength))
        val lineEnd = document.getLineEndOffset(line)
        return if (closingDelimiterEnd < lineEnd && !document.immutableCharSequence.subSequence(closingDelimiterEnd, lineEnd).isBlank())
            xAt(editor, lineEnd)
        else
            endX
    }

    private fun rightMostX(editor: Editor, start: Int, end: Int, endX: Int, startX: Int): Int {
        if (start == end) return endX
        var right = endX
        for (line in start..end) {
            val lastCol = EditorUtil.getLastVisualLineColumnNumber(editor, line)
            right = max(right, editor.visualPositionToXY(VisualPosition(line, lastCol)).x)
        }
        return max(right, startX + 1)
    }

    private fun firstContentXByVisualLine(editor: Editor, document: Document, excludeIndentWhenBracesTrimmed: Boolean, startLine: Int, endLine: Int): Map<Int, Int> {
        if (!excludeIndentWhenBracesTrimmed) return emptyMap()
        return buildMap {
            for (line in startLine..endLine) {
                firstNonWhitespaceOffset(document, line)?.let { offset ->
                    put(editor.offsetToVisualPosition(offset).line, xAt(editor, offset))
                }
            }
        }
    }

    private fun minimumIndent(excludeIndentWhenBracesTrimmed: Boolean, start: Int, end: Int, edges: Map<Int, Int>, startTrimmed: Boolean): Int? {
        if (!excludeIndentWhenBracesTrimmed) return null
        return ((if (startTrimmed) start else start + 1)..end).mapNotNull(edges::get).minOrNull()
    }

    private fun backgroundLeftEdges(excludeIndentWhenBracesTrimmed: Boolean, start: Int, end: Int, startX: Int, contentLeft: Int, minIndentX: Int?, startTrimmed: Boolean): Map<Int, Int> {
        return buildMap {
            for (line in start..end) {
                put(line, when {
                    line == start && startTrimmed && minIndentX != null -> minIndentX
                    line == start -> startX
                    excludeIndentWhenBracesTrimmed && minIndentX != null -> minIndentX
                    else -> contentLeft
                })
            }
        }
    }

    private fun paintLines(
        excludeIndentWhenBracesTrimmed: Boolean,
        start: Int,
        end: Int,
        leftEdges: Map<Int, Int>,
        minIndentX: Int?,
        maxRightX: Int,
        endX: Int,
        startTrimmed: Boolean
    ): List<HighlightPaintLine> {
        return buildList {
            for (line in start..end) {
                val left = if (excludeIndentWhenBracesTrimmed && minIndentX != null && (line != start || startTrimmed)) minIndentX else leftEdges.getValue(line)
                val right = if (line == end) endX else maxRightX
                if (right > left) add(HighlightPaintLine(line, left, right))
            }
        }
    }

    private fun firstNonWhitespaceOffset(document: Document, line: Int): Int? {
        val start = document.getLineStartOffset(line)
        val text = document.immutableCharSequence.subSequence(start, document.getLineEndOffset(line))
        val index = text.indexOfFirst { !it.isWhitespace() }
        return if (index >= 0) start + index else null
    }

    private fun xAt(editor: Editor, offset: Int): Int = editor.visualPositionToXY(editor.offsetToVisualPosition(offset)).x

    /** Extract brace text from document, handling multi-char braces like triple quotes. */
    private fun extractBraceText(document: Document, offset: Int, isOpening: Boolean): String {
        return extractBraceTextWithStart(document, offset, isOpening).first
    }

    /** Extract brace text and its start offset from document, handling multi-char braces like triple quotes. */
    private fun extractBraceTextWithStart(document: Document, offset: Int, isOpening: Boolean): Pair<String, Int> {
        val text = document.immutableCharSequence
        val len = text.length
        if (offset < 0 || offset >= len) return "" to offset

        val firstChar = text[offset]
        // Only handle quote sequences (", ', `)
        if (firstChar != '"' && firstChar != '\'' && firstChar != '`') {
            return firstChar.toString() to offset
        }

        var count = 1
        var startOffset = offset
        if (isOpening) {
            // Count consecutive same quotes forward
            while (offset + count < len && text[offset + count] == firstChar) {
                count++
            }
        } else {
            // For closing brace, count backward from offset to find the full sequence
            var backCount = 0
            while (offset - backCount >= 0 && text[offset - backCount] == firstChar) {
                backCount++
            }
            count = backCount
            startOffset = offset - count + 1 // Adjust to start of sequence
        }
        return text.subSequence(startOffset, startOffset + count).toString() to startOffset
    }
}
