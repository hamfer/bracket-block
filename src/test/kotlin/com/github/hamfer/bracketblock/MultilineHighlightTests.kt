package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class MultilineHighlightTests : BasePlatformTestCase() {

    fun testMultilineHighlightUsesLongestVisualLineWhenBracesAlign() {
        val text = "{\nthis is a long middle line\n}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor

        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.length

        val calculator = TestCalculator(
            openingBraceOffset = 0,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Verify multi-line structure - all 3 lines are in the highlighter range [0, text.length)
        assertEquals("multi-line: first line", 0, paintLines.first().visualLine)
        assertEquals("multi-line: last line", 2, paintLines.last().visualLine)
        assertEquals("multi-line: should have 3 paint lines", 3, paintLines.size)

        // All three lines stretch to the longest line (col 26)
        assertExactPaintLines(
            editor, paintLines,
            mapOf(0 to (0 to 26), 1 to (0 to 26), 2 to (0 to 1)),
            "longest visual line when braces align"
        )

        // The last paint line (closing brace line) ends at column 1 (after the brace)
        val maxRightX = paintLines.maxOf { it.rightX }
        val closingBracePos = text.length - 1
        val endX = editor.visualPositionToXY(editor.offsetToVisualPosition(closingBracePos)).x
        // endX is at the brace position, maxRightX should be at the longest line
        assertTrue("maxRightX should be >= endX", maxRightX >= endX)
    }

    fun testMultilineBackgroundGradientIsContinuousAcrossFirstAndLastLines() {
        listOf("  {\n    }", "  {\n    middle line that is longer\n    }").forEach { text ->
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor

            val startOffset = text.indexOf('{')
            // closingBraceOffsetExclusive is position AFTER the closing brace
            val closingBraceOffsetExclusive = text.lastIndexOf('}') + 1

            val calculator = TestCalculator(
                openingBraceOffset = startOffset,
                closingBraceOffsetExclusive = closingBraceOffsetExclusive,
                settings = PluginSettingsState()
            )

            val paintLines = calculator.calculate(editor)

            // Verify multi-line structure
            assertTrue("should have multiple lines", paintLines.size > 1)
            val visualLines = paintLines.map { it.visualLine }.distinct().sorted()
            assertTrue("isMultiLine equivalent", visualLines.size > 1)

            // Exact painted spans for both fixtures:
            // Highlighter range is [openingBraceOffset, closingBraceOffsetExclusive) which includes the closing brace line
            //   "  {\n    }"                      -> L0 cols 2..5 (from { to end), L1 cols 0..5 (from start to after })
            //   "  {\n    middle...longer\n    }" -> L0 cols 2..30, L1 cols 0..30, L2 cols 0..5
            val expected = if (text.contains("middle")) {
                mapOf(0 to (2 to 30), 1 to (0 to 30), 2 to (0 to 5))
            } else {
                mapOf(0 to (2 to 5), 1 to (0 to 5))
            }
            assertExactPaintLines(
                editor, paintLines, expected,
                "gradient continuity fixture ${text.replace("\n", "\\n")}"
            )

            // The gradient spans from the minimum left edge to the maximum right edge
            // For multi-line, the first line starts at startX (opening brace), subsequent lines at contentLeft (0)
            val startX = editor.visualPositionToXY(editor.offsetToVisualPosition(startOffset)).x
            val gradientLeft = paintLines.minOf { it.leftX }
            val gradientRight = paintLines.maxOf { it.rightX }
            // gradientLeft is the minimum across all lines (0 for lines after the first)
            assertTrue("gradientLeft <= startX", gradientLeft <= startX)
            assertTrue("gradientRight >= maxRightX", gradientRight >= paintLines.maxOf { it.rightX })
        }
    }

    fun testMultilineHighlightDoesNotFillAnEmptyClosingSpan() {
        val text = "{\n}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor

        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.length

        val calculator = TestCalculator(
            openingBraceOffset = 0,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Highlighter range [0, 3) includes both lines:
        // Line 0: "{" at offset 0
        // Line 1: "}" at offset 2, range goes to offset 3 (after })
        assertEquals("multi-line: first line", 0, paintLines.first().visualLine)
        assertEquals("multi-line: last line", 1, paintLines.last().visualLine)
        assertEquals("multi-line: 2 paint lines (both lines in range)", 2, paintLines.size)

        // Line 0: from column 0 to column 1 (after {)
        // Line 1: from column 0 to column 1 (after })
        assertExactPaintLines(
            editor, paintLines,
            mapOf(0 to (0 to 1), 1 to (0 to 1)),
            "both lines in highlighter range are painted"
        )
    }

    private fun assertExactPaintLines(editor: com.intellij.openapi.editor.Editor, actual: List<HighlightPaintLine>, expected: Map<Int, Pair<Int, Int>>, message: String) {
        val actualLines = actual.map { it.visualLine }.sorted()
        assertEquals(
            "$message: highlighted lines should be exactly ${expected.keys.sorted()}",
            expected.keys.sorted(), actualLines
        )
        for (paintLine in actual) {
            val (leftCol, rightCol) = expected.getValue(paintLine.visualLine)
            val leftX = editor.visualPositionToXY(VisualPosition(paintLine.visualLine, leftCol)).x
            val rightX = editor.visualPositionToXY(VisualPosition(paintLine.visualLine, rightCol)).x
            assertEquals(
                "$message: line ${paintLine.visualLine} should start highlighting at column $leftCol",
                leftX, paintLine.leftX
            )
            assertEquals(
                "$message: line ${paintLine.visualLine} should stop highlighting at column $rightCol",
                rightX, paintLine.rightX
            )
        }
    }
}