package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightGeometryCalculator
import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.EditorFactory
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Unit tests for HighlightGeometryCalculator's pure core using a fake editor
 * geometry (10 px per column, no real visual layout). No editor fixtures needed.
 */
class HighlightGeometryCalculatorUnitTests : BasePlatformTestCase() {

    private val charWidth = 10

    private fun doc(text: String): Document = EditorFactory.getInstance().createDocument(text)

    private fun fakeGeometry(document: Document): HighlightGeometryCalculator.EditorGeometry =
        object : HighlightGeometryCalculator.EditorGeometry {
            override fun visualLineOfOffset(offset: Int): Int =
                document.getLineNumber(offset)

            override fun xAtOffset(offset: Int): Int =
                (offset - document.getLineStartOffset(document.getLineNumber(offset))) * charWidth

            override fun rightXOfVisualLine(visualLine: Int): Int =
                (document.getLineEndOffset(visualLine) - document.getLineStartOffset(visualLine)) * charWidth

            override val contentLeftInset: Int = 0
        }

    private fun linesOf(document: Document, start: Int, end: Int, settings: PluginSettingsState) =
        HighlightGeometryCalculator.calculate(document, start, end, settings, fakeGeometry(document))

    fun testSingleLineDefault() {
        val text = "foo(bar)"
        val document = doc(text)
        val lines = linesOf(document, 3, 8, PluginSettingsState())
        assertEquals(listOf(HighlightPaintLine(0, 30, 80)), lines)
    }

    fun testSingleLineBraceExclusion() {
        val text = "prefix ( body ) suffix"
        val document = doc(text)
        val lines = linesOf(
            document, text.indexOf('('), text.indexOf(')') + 1,
            PluginSettingsState(excludeBracesFromHighlight = true)
        )
        assertEquals(listOf(HighlightPaintLine(0, 80, 140)), lines)
    }

    fun testMultiLineBraceExclusionTrimsBraceOnlyLines() {
        val text = "(\n  body line 1\n  body line 2\n)"
        val document = doc(text)
        val lines = linesOf(
            document, 0, text.lastIndexOf(')') + 1,
            PluginSettingsState(excludeBracesFromHighlight = true)
        )
        assertEquals(
            listOf(
                HighlightPaintLine(1, 0, 13 * charWidth),
                HighlightPaintLine(2, 0, 13 * charWidth)
            ),
            lines
        )
    }

    fun testIndentExclusionUsesMinimumIndent() {
        val text = "  (\n    body1\n      body2\n  )"
        val document = doc(text)
        val lines = linesOf(
            document, text.indexOf('('), text.lastIndexOf(')') + 1,
            PluginSettingsState(excludeBracesFromHighlight = true, excludeIndentWhenBracesTrimmed = true)
        )
        assertEquals(
            listOf(
                HighlightPaintLine(1, 4 * charWidth, 11 * charWidth),
                HighlightPaintLine(2, 4 * charWidth, 11 * charWidth)
            ),
            lines
        )
    }

    fun testEmptyBodyWithBraceExclusionProducesNoLines() {
        val text = "(\n)"
        val document = doc(text)
        assertTrue(
            linesOf(document, 0, text.lastIndexOf(')') + 1, PluginSettingsState(excludeBracesFromHighlight = true)).isEmpty()
        )
    }

    fun testTripleQuotedDelimiterExclusion() {
        val text = "\"\"\"line1\nline2\"\"\""
        val document = doc(text)
        val lines = linesOf(
            document, 0, text.length,
            PluginSettingsState(excludeBracesFromHighlight = true)
        )
        assertEquals(
            listOf(
                HighlightPaintLine(0, 3 * charWidth, 8 * charWidth),
                HighlightPaintLine(1, 0, 5 * charWidth)
            ),
            lines
        )
    }

    fun testExtractBraceTextHandlesMultiCharQuotes() {
        val document = doc("\"\"\"hello\"\"\"")
        assertEquals("\"\"\"", HighlightGeometryCalculator.extractBraceText(document, 0, true))
        assertEquals("\"\"\"" to 8, HighlightGeometryCalculator.extractBraceTextWithStart(document, 10, false))
        assertEquals("(", HighlightGeometryCalculator.extractBraceText(doc("(x)"), 0, true))
    }

    fun testExcludeIndentIgnoredWhenBracesNotExcluded() {
        val text = "  (\n    body1\n      body2\n  )"
        val document = doc(text)
        val lines = linesOf(
            document, text.indexOf('('), text.lastIndexOf(')') + 1,
            PluginSettingsState(excludeBracesFromHighlight = false, excludeIndentWhenBracesTrimmed = true)
        )
        // No brace exclusion: indent exclusion must not apply.
        assertEquals(
            listOf(
                HighlightPaintLine(0, 2 * charWidth, 11 * charWidth),
                HighlightPaintLine(1, 0, 11 * charWidth),
                HighlightPaintLine(2, 0, 11 * charWidth),
                HighlightPaintLine(3, 0, 3 * charWidth),
            ),
            lines
        )
    }

    fun testTrimmingToleratesOpeningDelimiterAtLineEnd() {
        val text = "abc\"\"\"\ndef\"\"\""
        val document = doc(text)
        val trimming = HighlightGeometryCalculator.computeTrimming(
            document, 0, 1, openingDelimiterEnd = 6, closingBraceStartOffset = 9, excludeBraceChars = true
        )
        assertFalse("no crash and brace line has no trailing content", trimming.trimStartLine.not())
    }

    fun testExtractBraceTextHandlesHeredocDelimiters() {
        val document = doc("heredoc = <<~TEXT\n  body\nTEXT\n")
        val open = "heredoc = ".length
        val closeTag = document.text.lastIndexOf("TEXT")
        assertEquals("<<~TEXT" to open, HighlightGeometryCalculator.extractBraceTextWithStart(document, open, true))
        assertEquals("TEXT" to closeTag, HighlightGeometryCalculator.extractBraceTextWithStart(document, closeTag + 3, false))
    }
}
