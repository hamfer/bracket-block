package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.ide.highlighter.XmlFileType
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.psi.xml.XmlFile
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.PsiErrorElementUtil
import com.intellij.util.ui.UIUtil
import java.io.File

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class GeneralPluginTests : BasePlatformTestCase() {

    fun testHighlightRefreshesAfterUndoAndRedoWithoutCaretMove() {
        val state = PluginSettings.getInstance().getState()
        val previousExclude = state.excludeBracesFromHighlight
        val previousIndent = state.excludeIndentWhenBracesTrimmed
        try {
            state.excludeBracesFromHighlight = false
            state.excludeIndentWhenBracesTrimmed = false
            val text = "(value)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val listener = BracketBlockCaretListener(editor)
            try {
                editor.caretModel.moveToOffset(text.indexOf("value"))
                assertTrue(bracketHighlighters().isNotEmpty())
                assertExactPaintLines(
                    editor, paintLinesOf(currentBracketHighlighter()),
                    mapOf(0 to (0 to 7)),
                    "initial highlight of '(value)'"
                )
                val caretOffset = editor.caretModel.offset
                val closingBracePos = text.lastIndex

                WriteCommandAction.runWriteCommandAction(project) {
                    editor.document.deleteString(closingBracePos, closingBracePos + 1)
                }
                UIUtil.dispatchAllInvocationEvents()
                assertEquals(caretOffset, editor.caretModel.offset)
                assertTrue("Removing the matching brace should clear the highlight", bracketHighlighters().isEmpty())

                myFixture.performEditorAction(IdeActions.ACTION_UNDO)
                UIUtil.dispatchAllInvocationEvents()
                assertTrue("Undo should restore the highlight", bracketHighlighters().isNotEmpty())
                assertExactPaintLines(
                    editor, paintLinesOf(currentBracketHighlighter()),
                    mapOf(0 to (0 to 7)),
                    "highlight restored by undo"
                )

                myFixture.performEditorAction(IdeActions.ACTION_REDO)
                UIUtil.dispatchAllInvocationEvents()
                assertTrue("Redo should clear the highlight again", bracketHighlighters().isEmpty())
            } finally {
                listener.dispose()
            }
        } finally {
            state.excludeBracesFromHighlight = previousExclude
            state.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    /** Rebuilds paint lines for a highlighter created by the production listener. */
    private fun paintLinesOf(highlighter: com.intellij.openapi.editor.markup.RangeHighlighter): List<HighlightPaintLine> {
        val editor = myFixture.editor
        val calculator = TestCalculator(
            openingBraceOffset = highlighter.startOffset,
            closingBraceOffsetExclusive = highlighter.endOffset,
            settings = PluginSettingsState()
        )
        return calculator.calculate(editor)
    }

    private fun currentBracketHighlighter() = bracketHighlighters().firstOrNull()
        ?: throw AssertionError("Expected a bracket block highlighter")

    fun testRendererTracksRangeAfterDocumentEdit() {
        val text = "(value)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        editor.caretModel.moveToOffset(text.indexOf("value"))
        val bracketHighlighter = BracketBlockHighlighter(editor)
        val highlighter = bracketHighlighter.highlightBracketBlock(
            bracketHighlighter.findClosetBracePair(editor.caretModel.offset)
        ) ?: throw AssertionError("Expected a matching brace pair")

        val originalStartOffset = highlighter.startOffset
        val originalEndOffset = highlighter.endOffset

        WriteCommandAction.runWriteCommandAction(project) {
            editor.document.insertString(0, "xxxxxxxxxx")
        }
        assertTrue(highlighter.getStartOffset() > 0)

        // Use calculator to verify geometry after document edit
        val calculator = TestCalculator(
            openingBraceOffset = highlighter.startOffset,
            closingBraceOffsetExclusive = highlighter.endOffset,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // The whole "(value)" scope shifted by 10 columns; highlight must paint exactly cols 10..17
        assertExactPaintLines(
            editor, paintLines,
            mapOf(0 to (10 to 17)),
            "geometry after document edit"
        )

        // Verify the highlight range was shifted (startOffset should increase by 10)
        assertEquals("Highlight startOffset should shift by the inserted length", originalStartOffset + 10, highlighter.startOffset)
        assertEquals("Highlight endOffset should shift by the inserted length", originalEndOffset + 10, highlighter.endOffset)
    }

    private fun bracketHighlighters() = myFixture.editor.markupModel.allHighlighters.filter {
        it.getCustomRenderer() is com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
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