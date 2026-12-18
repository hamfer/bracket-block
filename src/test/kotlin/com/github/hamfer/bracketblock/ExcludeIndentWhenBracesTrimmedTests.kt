package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class ExcludeIndentWhenBracesTrimmedTests : BasePlatformTestCase() {

    // Spans are exact: line -> (first highlighted column .. last highlighted column + 1).
    private data class TestCase(
        val text: String,
        val description: String,
        val expectedSpansIndentEnabled: Map<Int, Pair<Int, Int>> = emptyMap(),
        val expectedSpansIndentDisabled: Map<Int, Pair<Int, Int>> = emptyMap()
    )

    fun testExcludeIndentWhenBracesTrimmed_Basic() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            val testCases = listOf(
                TestCase(
                    "  (\n  body\n  )",
                    "opening/closing braces trimmed, body indented",
                    expectedSpansIndentEnabled = mapOf(1 to (2 to 6)),
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 6))
                ),
                TestCase(
                    "(\n  body\n)",
                    "opening brace trimmed, body at column 0",
                    expectedSpansIndentEnabled = mapOf(1 to (2 to 6)),
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 6))
                ),
                TestCase(
                    "  (\n    body\n  )",
                    "different indents - align to body indent only",
                    expectedSpansIndentEnabled = mapOf(1 to (4 to 8)),
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 8))
                ),
            )

            for (indentEnabled in listOf(false, true)) {
                settings.excludeIndentWhenBracesTrimmed = indentEnabled
                for (tc in testCases) {
                    runTestCase(tc, indentEnabled)
                }
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testExcludeIndentWhenBracesTrimmed_MultipleBodyLines() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            val testCases = listOf(
                TestCase(
                    "(\n  body1\n    body2\n)",
                    "multiple body lines with different indents",
                    expectedSpansIndentEnabled = mapOf(1 to (2 to 9), 2 to (2 to 9)),
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 9), 2 to (0 to 9))
                ),
            )

            for (indentEnabled in listOf(false, true)) {
                settings.excludeIndentWhenBracesTrimmed = indentEnabled
                for (tc in testCases) {
                    runTestCase(tc, indentEnabled)
                }
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testExcludeIndentWhenBracesTrimmed_BraceOnCodeLine() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            val testCases = listOf(
                TestCase(
                    "body ( text ->\n  function\n    function\n)",
                    "brace on code line, body lines different indents",
                    expectedSpansIndentEnabled = mapOf(0 to (6 to 14), 1 to (2 to 14), 2 to (2 to 14)),
                    expectedSpansIndentDisabled = mapOf(0 to (6 to 14), 1 to (0 to 14), 2 to (0 to 14))
                ),
            )

            for (indentEnabled in listOf(false, true)) {
                settings.excludeIndentWhenBracesTrimmed = indentEnabled
                for (tc in testCases) {
                    runTestCase(tc, indentEnabled)
                }
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testExcludeIndentWhenBracesTrimmed_WithPrefixSuffix() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            val testCases = listOf(
                TestCase(
                    "prefix (\n  body\n )",
                    "opening brace with prefix, closing trimmed",
                    expectedSpansIndentEnabled = mapOf(1 to (2 to 6)),
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 6))
                ),
            )

            for (indentEnabled in listOf(false, true)) {
                settings.excludeIndentWhenBracesTrimmed = indentEnabled
                for (tc in testCases) {
                    runTestCase(tc, indentEnabled)
                }
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testExcludeIndentWhenBracesTrimmed_SingleLine() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            val testCases = listOf(
                TestCase(
                    "( body )",
                    "braces on same line with content - single line",
                    expectedSpansIndentEnabled = mapOf(0 to (1 to 7)),
                    expectedSpansIndentDisabled = mapOf(0 to (1 to 7))
                ),
                TestCase(
                    "prefix ( body ) suffix",
                    "single line with prefix/suffix",
                    expectedSpansIndentEnabled = mapOf(0 to (8 to 14)),
                    expectedSpansIndentDisabled = mapOf(0 to (8 to 14))
                ),
            )

            for (indentEnabled in listOf(false, true)) {
                settings.excludeIndentWhenBracesTrimmed = indentEnabled
                for (tc in testCases) {
                    runTestCase(tc, indentEnabled)
                }
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testExcludeIndentWhenBracesTrimmed_Disabled_ShouldAlignToColumn0() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            settings.excludeIndentWhenBracesTrimmed = false

            val testCases = listOf(
                TestCase(
                    "  (\n  body\n  )",
                    "disabled: body at column 2 but highlight starts at 0",
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 6))
                ),
                TestCase(
                    "(\n  body\n    body2\n)",
                    "disabled: multiple body lines start at column 0",
                    expectedSpansIndentDisabled = mapOf(1 to (0 to 9), 2 to (0 to 9))
                ),
            )

            for (tc in testCases) {
                runTestCase(tc, false)
            }
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testMinIndentX_Calculation() {
        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        val previousIndent = settings.excludeIndentWhenBracesTrimmed
        try {
            settings.excludeBracesFromHighlight = true
            settings.excludeIndentWhenBracesTrimmed = true

            val text = "  (\n    body1\n      body2\n  )"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(text.indexOf('(') + 1)!!
            val highlighter = block.highlightBracketBlock(pair)!!

            val calculator = TestCalculator(
                openingBraceOffset = pair.leftBrace.offset,
                closingBraceOffsetExclusive = pair.rightBrace.offset,
                settings = PluginSettingsState(
                    excludeBracesFromHighlight = true,
                    excludeIndentWhenBracesTrimmed = true
                )
            )

            val paintLines = calculator.calculate(editor)

            // minIndentX should be the minimum indent of body lines: line 1 indent 4, line 2 indent 6 -> 4
            val minIndentX = editor.visualPositionToXY(VisualPosition(1, 4)).x
            val actualMinIndentX = paintLines.filter { it.visualLine > 0 }.minOfOrNull { it.leftX }
            assertEquals("minIndentX should be column 4", minIndentX, actualMinIndentX)

            // Both body lines align to column 4 and stretch to the longest body line (column 11)
            assertExactPaintLines(
                editor, paintLines,
                mapOf(1 to (4 to 11), 2 to (4 to 11)),
                "indent exclusion aligns body lines to minIndentX"
            )
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
            settings.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    private fun runTestCase(tc: TestCase, indentEnabled: Boolean) {
        myFixture.configureByText(PlainTextFileType.INSTANCE, tc.text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)
        val braceIndex = tc.text.indexOf('(')
        val pair = block.findClosetBracePair(braceIndex + 1)!!
        val highlighter = block.highlightBracketBlock(pair)!!

        val calculator = TestCalculator(
            openingBraceOffset = pair.leftBrace.offset,
            closingBraceOffsetExclusive = pair.rightBrace.offset,
            settings = PluginSettingsState(
                excludeBracesFromHighlight = true,
                excludeIndentWhenBracesTrimmed = indentEnabled
            )
        )

        val paintLines = calculator.calculate(editor)

        val expected = if (indentEnabled) tc.expectedSpansIndentEnabled else tc.expectedSpansIndentDisabled
        assertExactPaintLines(
            editor, paintLines, expected,
            "indentEnabled=$indentEnabled text=${tc.text} (${tc.description})"
        )
    }

    private fun assertExactPaintLines(editor: Editor, actual: List<HighlightPaintLine>, expected: Map<Int, Pair<Int, Int>>, message: String) {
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