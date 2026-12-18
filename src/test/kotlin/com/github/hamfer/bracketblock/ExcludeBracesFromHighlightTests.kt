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
class ExcludeBracesFromHighlightTests : BasePlatformTestCase() {

    // Spans are exact: line -> (first highlighted column .. last highlighted column + 1).
    private data class TestCase(
        val text: String,
        val description: String,
        val expectedSpansEnabled: Map<Int, Pair<Int, Int>> = emptyMap(),
        val expectedSpansDisabled: Map<Int, Pair<Int, Int>> = emptyMap()
    )

    fun testExcludeBraceOnlyLines_BraceExclusionEnabled() {
        val settings = PluginSettings.getInstance().getState()
        val previous = settings.excludeBracesFromHighlight
        try {
            settings.excludeBracesFromHighlight = true
            // Brace-only lines are trimmed; body lines paint from contentLeft (0) to the
            // longest body line (endX == maxRightX because the closing line is trimmed).
            val testCases = listOf(
                TestCase(
                    "  ( \n  longest body line\n  short\n )",
                    "basic multi-line with trimmed braces",
                    mapOf(1 to (0 to 19), 2 to (0 to 19)),
                    mapOf(0 to (2 to 19), 1 to (0 to 19), 2 to (0 to 19), 3 to (0 to 2))
                ),
                TestCase(
                    "prefix (\n  body\n )",
                    "opening brace with prefix, closing trimmed",
                    mapOf(1 to (0 to 6)),
                    mapOf(0 to (7 to 8), 1 to (0 to 8), 2 to (0 to 2))
                ),
                TestCase(
                    " (\n  body\n )",
                    "both braces trimmed, no suffix",
                    mapOf(1 to (0 to 6)),
                    mapOf(0 to (1 to 6), 1 to (0 to 6), 2 to (0 to 2))
                ),
                TestCase(
                    "prefix ( x\n  body\n y )",
                    "content on both brace lines",
                    mapOf(0 to (8 to 10), 1 to (0 to 10), 2 to (0 to 3)),
                    mapOf(0 to (7 to 10), 1 to (0 to 10), 2 to (0 to 4))
                ),
                TestCase(
                    " (body) ",
                    "single line with content",
                    mapOf(0 to (2 to 6)),
                    mapOf(0 to (1 to 7))
                ),
                TestCase(
                    "(\n)",
                    "empty body - both lines trimmed",
                    emptyMap(),
                    mapOf(0 to (0 to 1), 1 to (0 to 1))
                ),
                TestCase(
                    "(\n  body\n)",
                    "opening brace on content line, closing trimmed",
                    mapOf(1 to (0 to 6)),
                    mapOf(0 to (0 to 6), 1 to (0 to 6), 2 to (0 to 1))
                ),
                TestCase(
                    " (body) // comment",
                    "single line with comment after",
                    mapOf(0 to (2 to 6)),
                    mapOf(0 to (1 to 7))
                ),
            )

            for (tc in testCases) {
                runTestCase(tc, true)
            }
        } finally {
            settings.excludeBracesFromHighlight = previous
        }
    }

    fun testExcludeBraceOnlyLines_BraceExclusionDisabled() {
        val settings = PluginSettings.getInstance().getState()
        val previous = settings.excludeBracesFromHighlight
        try {
            settings.excludeBracesFromHighlight = false
            // Nothing trimmed: every line in the range paints, extended to the longest line.
            val testCases = listOf(
                TestCase(
                    "  ( \n  longest body line\n  short\n )",
                    "basic multi-line - all lines painted",
                    expectedSpansDisabled = mapOf(0 to (2 to 19), 1 to (0 to 19), 2 to (0 to 19), 3 to (0 to 2))
                ),
                TestCase(
                    "prefix (\n  body\n )",
                    "prefix on opening line - all lines painted",
                    expectedSpansDisabled = mapOf(0 to (7 to 8), 1 to (0 to 8), 2 to (0 to 2))
                ),
                TestCase(
                    " (\n  body\n )",
                    "no suffix - all lines painted to closing brace",
                    expectedSpansDisabled = mapOf(0 to (1 to 6), 1 to (0 to 6), 2 to (0 to 2))
                ),
                TestCase(
                    "prefix ( x\n  body\n y )",
                    "content on both lines - all painted",
                    expectedSpansDisabled = mapOf(0 to (7 to 10), 1 to (0 to 10), 2 to (0 to 4))
                ),
                TestCase(
                    " (body) ",
                    "single line",
                    expectedSpansDisabled = mapOf(0 to (1 to 7))
                ),
                TestCase(
                    "(\n)",
                    "empty body - both lines painted",
                    expectedSpansDisabled = mapOf(0 to (0 to 1), 1 to (0 to 1))
                ),
                TestCase(
                    "(\n  body\n)",
                    "all lines painted",
                    expectedSpansDisabled = mapOf(0 to (0 to 6), 1 to (0 to 6), 2 to (0 to 1))
                ),
                TestCase(
                    " (body) // comment",
                    "single line with comment",
                    expectedSpansDisabled = mapOf(0 to (1 to 7))
                ),
            )

            for (tc in testCases) {
                runTestCase(tc, false)
            }
        } finally {
            settings.excludeBracesFromHighlight = previous
        }
    }

    fun testExcludeBraceChars_OnlyExcludesBracesNotEntireLine() {
        val settings = PluginSettings.getInstance().getState()
        val previous = settings.excludeBracesFromHighlight
        try {
            settings.excludeBracesFromHighlight = true
            val text = "( body )"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(text.indexOf('(') + 1)!!
            val highlighter = block.highlightBracketBlock(pair)!!

            val calculator = TestCalculator(
                openingBraceOffset = pair.leftBrace.offset,
                closingBraceOffsetExclusive = pair.rightBrace.offset,
                settings = PluginSettingsState(excludeBracesFromHighlight = true)
            )

            val paintLines = calculator.calculate(editor)

            // "( body )": '(' at 0, ')' at 7 - braces excluded, interior cols 1..6 painted
            assertExactPaintLines(
                editor, paintLines,
                mapOf(0 to (1 to 7)),
                "brace chars only excluded from '( body )'"
            )
        } finally {
            settings.excludeBracesFromHighlight = previous
        }
    }

    fun testExcludeBraceChars_WithIndentExclusion() {
        val settings = PluginSettings.getInstance().getState()
        val previous = settings.excludeBracesFromHighlight
        try {
            settings.excludeBracesFromHighlight = true
            val text = "  (\n    body\n  )"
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
                    excludeIndentWhenBracesTrimmed = false
                )
            )

            val paintLines = calculator.calculate(editor)

            // Brace-only lines 0 and 2 trimmed; "    body" paints cols 0..7, ending at maxRightX
            assertExactPaintLines(
                editor, paintLines,
                mapOf(1 to (0 to 8)),
                "trimmed brace lines exclude whole lines"
            )
        } finally {
            settings.excludeBracesFromHighlight = previous
        }
    }

    fun testMaxRightX_ExtendsToLongestLine() {
        val settings = PluginSettings.getInstance().getState()
        val previous = settings.excludeBracesFromHighlight
        try {
            settings.excludeBracesFromHighlight = true
            val text = "(\n    short\n    this is a very long line that should determine maxRightX\n    medium\n)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(text.indexOf('(') + 1)!!
            val highlighter = block.highlightBracketBlock(pair)!!

            val calculator = TestCalculator(
                openingBraceOffset = pair.leftBrace.offset,
                closingBraceOffsetExclusive = pair.rightBrace.offset,
                settings = PluginSettingsState(excludeBracesFromHighlight = true)
            )

            val paintLines = calculator.calculate(editor)

            // Lines 1..3 painted (brace lines trimmed), all stretched to the longest body line (col 60)
            assertExactPaintLines(
                editor, paintLines,
                mapOf(1 to (0 to 60), 2 to (0 to 60), 3 to (0 to 60)),
                "shorter lines extend to the longest line's end"
            )
        } finally {
            settings.excludeBracesFromHighlight = previous
        }
    }

    private fun runTestCase(tc: TestCase, excludeEnabled: Boolean) {
        myFixture.configureByText(PlainTextFileType.INSTANCE, tc.text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)
        val pair = block.findClosetBracePair(tc.text.indexOf('(') + 1)!!
        val highlighter = block.highlightBracketBlock(pair)!!

        val calculator = TestCalculator(
            openingBraceOffset = pair.leftBrace.offset,
            closingBraceOffsetExclusive = pair.rightBrace.offset,
            settings = PluginSettingsState(
                excludeBracesFromHighlight = excludeEnabled,
                excludeIndentWhenBracesTrimmed = false
            )
        )

        val paintLines = calculator.calculate(editor)

        val expected = if (excludeEnabled) tc.expectedSpansEnabled else tc.expectedSpansDisabled
        assertExactPaintLines(
            editor, paintLines, expected,
            "exclude=$excludeEnabled text=${tc.text} (${tc.description})"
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