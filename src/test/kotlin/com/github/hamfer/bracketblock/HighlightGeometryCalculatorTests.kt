package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class HighlightGeometryCalculatorTests : BasePlatformTestCase() {

    fun testHighlightGeometryCalculator() {
        // Test single-line highlight geometry calculation
        val text = "foo(bar)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // Highlighter range matches production: from opening brace to closing brace (exclusive)
        val openingBraceOffset = 3
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = 8

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // With default settings, highlight spans full highlighter range (3 to 8)
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(0, editor.visualPositionToXY(VisualPosition(0, 3)).x, editor.visualPositionToXY(VisualPosition(0, 8)).x)),
            "single-line foo(bar)"
        )
    }

    fun testHighlightGeometryCalculatorMultiLine() {
        // Test multi-line highlight geometry calculation
        val text = "{\n  body\n}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // Highlighter range: from opening brace (0) to closing brace (9) exclusive
        // Text: "{\n  body\n}" = indices 0-8, '}' at 8, exclusive end = 9
        val openingBraceOffset = 0
        val closingBraceOffsetExclusive = 9

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Line 0 paints to the longest line (col 6); closing line not in range
        val line0Right = editor.visualPositionToXY(VisualPosition(0, 6)).x
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 6)).x
        assertPaintLines(
            editor, paintLines,
            listOf(
                HighlightPaintLine(0, editor.visualPositionToXY(VisualPosition(0, 0)).x, line0Right),
                HighlightPaintLine(1, editor.visualPositionToXY(VisualPosition(1, 0)).x, line1Right)
            ),
            "multi-line {\n  body\n}"
        )
    }

    fun testHighlightGeometryCalculatorWithBraceExclusion() {
        // Test with excludeBraceChars = true
        val text = "{ body }"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // Highlighter range: from opening brace (0) to closing brace (8) exclusive
        // Text: "{ body }" = indices 0-7, '}' at 7, exclusive end = 8
        val openingBraceOffset = 0
        val closingBraceOffsetExclusive = 8

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // With brace exclusion, "{ body }" paints columns 1..7 only (excluding braces at 0 and 7)
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(0, editor.visualPositionToXY(VisualPosition(0, 1)).x, editor.visualPositionToXY(VisualPosition(0, 7)).x)),
            "brace exclusion { body }"
        )
    }

    fun testHighlightGeometryCalculatorWithIndentExclusion() {
        // Test with excludeIndentWhenBracesTrimmed = true
        val text = "  (\n  body\n  )"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // Highlighter range: from opening brace (2) to closing brace (13) exclusive
        // Text: "  (\n  body\n  )" = indices 0-12, ')' at 12, exclusive end = 13
        val openingBraceOffset = 2
        val closingBraceOffsetExclusive = 13

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(
                excludeBracesFromHighlight = true,
                excludeIndentWhenBracesTrimmed = true
            )
        )

        val paintLines = calculator.calculate(editor)

        // With indent exclusion, body lines align to their indent (column 2)
        val line1Left = editor.visualPositionToXY(VisualPosition(1, 2)).x
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 6)).x
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(1, line1Left, line1Right)),
            "indent exclusion on '  body'"
        )
    }

    fun testHighlightGeometryCalculator_SingleLine_WithBraceExclusion_ExactColumns() {
        // Test single-line with excludeBraceChars = true, verify exact columns
        val text = "prefix ( body ) suffix"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // Highlighter range: from opening brace (7) to closing brace (15) exclusive
        // Text: "prefix ( body ) suffix" - '(' at 7, ')' at 14, exclusive end = 15
        val openingBraceOffset = 7
        val closingBraceOffsetExclusive = 15

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // "prefix ( body ) suffix": '(' at 7, ')' at 14. Excluding braces starts at column 8.
        // Highlighter range is 7..15 (exclusive), so highlights columns 8..14 (content only)
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(0, editor.visualPositionToXY(VisualPosition(0, 8)).x, editor.visualPositionToXY(VisualPosition(0, 14)).x)),
            "single-line brace exclusion with suffix"
        )
    }

    fun testHighlightGeometryCalculator_MultiLine_BraceExclusion_ExactColumns() {
        // Test multi-line with excludeBraceChars = true, verify exact columns
        val text = "(\n  body line 1\n  body line 2\n)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.lastIndexOf(')') + 1

        val calculator = TestCalculator(
            openingBraceOffset = 0,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // Brace-only lines 0/3 trimmed; body lines 1-2 paint from contentLeft to the longest line
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 13)).x
        val line2Right = editor.visualPositionToXY(VisualPosition(2, 13)).x
        assertPaintLines(
            editor, paintLines,
            listOf(
                HighlightPaintLine(1, editor.visualPositionToXY(VisualPosition(1, 0)).x, line1Right),
                HighlightPaintLine(2, editor.visualPositionToXY(VisualPosition(2, 0)).x, line2Right)
            ),
            "multi-line brace exclusion"
        )
    }

    fun testHighlightGeometryCalculator_IndentExclusion_ExactColumns() {
        // Test indent exclusion with multiple body lines at different indents
        val text = "  (\n    body1\n      body2\n  )"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.lastIndexOf(')') + 1

        val calculator = TestCalculator(
            openingBraceOffset = 2,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(
                excludeBracesFromHighlight = true,
                excludeIndentWhenBracesTrimmed = true
            )
        )

        val paintLines = calculator.calculate(editor)

        // minIndentX should be 4 (minimum of body line indents)
        // Both body lines start at column 4 and stretch to the longest body line (column 11)
        val line1Left = editor.visualPositionToXY(VisualPosition(1, 4)).x
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 11)).x
        val line2Left = editor.visualPositionToXY(VisualPosition(2, 4)).x
        val line2Right = editor.visualPositionToXY(VisualPosition(2, 11)).x
        assertPaintLines(
            editor, paintLines,
            listOf(
                HighlightPaintLine(1, line1Left, line1Right),
                HighlightPaintLine(2, line2Left, line2Right)
            ),
            "indent exclusion exact columns"
        )
    }

    fun testHighlightGeometryCalculator_EmptyBody_BraceExclusion() {
        // Test empty body with brace exclusion - should result in empty geometry
        val text = "(\n)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.lastIndexOf(')') + 1

        val calculator = TestCalculator(
            openingBraceOffset = 0,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // Both lines trimmed, nothing highlighted at all
        assertTrue("empty body: paintLines should be empty", paintLines.isEmpty())
    }

    fun testHighlightGeometryCalculator_ClosingBraceWithSuffix() {
        // Test closing brace line with suffix content
        val text = "(\n  body\n) suffix"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.indexOf(')') + 1

        val calculator = TestCalculator(
            openingBraceOffset = 0,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // Line 0 trimmed (brace-only), line 2 trimmed -> line 1 is the whole highlight
        // Highlighter range excludes line 2, so maxRightX is based on line 1 only (column 6)
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 6)).x
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(1, editor.visualPositionToXY(VisualPosition(1, 0)).x, line1Right)),
            "closing brace with suffix"
        )
    }

    fun testHighlightGeometryCalculator_OpeningBraceWithPrefix() {
        // Test opening brace line with prefix content
        val text = "prefix (\n  body\n)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val openingBraceOffset = text.indexOf('(')
        // closingBraceOffsetExclusive is position AFTER the closing brace
        val closingBraceOffsetExclusive = text.indexOf(')') + 1

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // Line 0 trimmed (no content after brace), line 2 trimmed, only body line painted
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 6)).x
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(1, editor.visualPositionToXY(VisualPosition(1, 0)).x, line1Right)),
            "opening brace with prefix"
        )
    }

    fun testHighlightGeometryCalculator_TripleQuotedString_BraceExclusion() {
        // Test triple-quoted string with excludeBraceChars = true
        // Text: """multi line string""" = 23 chars (indices 0-22)
        // Opening """ at 0-2, content at 3-19, closing """ at 20-22
        // Highlighter range: from opening (0) to closing exclusive (23)
        val text = "\"\"\"multi line string\"\"\""
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val openingBraceOffset = 0
        val closingBraceOffsetExclusive = 23

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // With brace exclusion, should highlight columns 3..20 (content only, excluding 3 quotes each side)
        assertPaintLines(
            editor, paintLines,
            listOf(HighlightPaintLine(0, editor.visualPositionToXY(VisualPosition(0, 3)).x, editor.visualPositionToXY(VisualPosition(0, 20)).x)),
            "triple-quoted string brace exclusion"
        )
    }

    fun testHighlightGeometryCalculator_TripleQuotedMultiline_BraceExclusion() {
        // Test multi-line triple-quoted string with excludeBraceChars = true
        // Text: """line1\nline2""" = 17 chars
        // Opening """ at 0-2, line1 at 3-7, \n at 8, line2 at 9-13, closing """ at 14-16
        // Highlighter range: from opening (0) to closing exclusive (17)
        val text = "\"\"\"line1\nline2\"\"\""
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val openingBraceOffset = 0
        val closingBraceOffsetExclusive = 17

        val calculator = TestCalculator(
            openingBraceOffset = openingBraceOffset,
            closingBraceOffsetExclusive = closingBraceOffsetExclusive,
            settings = PluginSettingsState(excludeBracesFromHighlight = true)
        )

        val paintLines = calculator.calculate(editor)

        // Line 0: content "line1" at visual columns 3..8 (exclusive)
        // Line 1: content "line2" at visual columns 0..5 (exclusive)
        val line0Left = editor.visualPositionToXY(VisualPosition(0, 3)).x
        val line0Right = editor.visualPositionToXY(VisualPosition(0, 8)).x
        val line1Left = editor.visualPositionToXY(VisualPosition(1, 0)).x
        val line1Right = editor.visualPositionToXY(VisualPosition(1, 5)).x

        assertPaintLines(
            editor, paintLines,
            listOf(
                HighlightPaintLine(0, line0Left, line0Right),
                HighlightPaintLine(1, line1Left, line1Right)
            ),
            "triple-quoted multiline string brace exclusion"
        )
    }

    private fun assertPaintLines(editor: Editor, actual: List<HighlightPaintLine>, expected: List<HighlightPaintLine>, message: String) {
        assertEquals("$message: paintLines size", expected.size, actual.size)
        for (i in expected.indices) {
            val exp = expected[i]
            val act = actual[i]
            assertEquals("$message: line $i visualLine", exp.visualLine, act.visualLine)
            assertEquals("$message: line $i leftX", exp.leftX, act.leftX)
            assertEquals("$message: line $i rightX", exp.rightX, act.rightX)
        }
    }
}