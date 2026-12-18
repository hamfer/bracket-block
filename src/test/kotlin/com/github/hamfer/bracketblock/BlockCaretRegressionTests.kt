package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil

class BlockCaretRegressionTests : BasePlatformTestCase() {

    private fun withBlockCaret(editor: Editor, action: () -> Unit) {
        val previous = editor.settings.isBlockCursor
        editor.settings.isBlockCursor = true
        try {
            action()
        } finally {
            editor.settings.isBlockCursor = previous
        }
    }

    fun testBlockCaretBeforeOpeningBraceDoesNotLoopOrHighlight() {
        val text = "x{}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        withBlockCaret(editor) {
            val pair = BracketBlockHighlighter(editor).findClosetBracePair(0)
            assertNull("Caret on 'x' is outside the block that starts at the next character", pair)
        }
    }

    fun testNonBlockCaretBeforeOpeningBraceDoesNotHighlight() {
        val text = "x{}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val previous = editor.settings.isBlockCursor
        editor.settings.isBlockCursor = false
        try {
            val highlighter = BracketBlockHighlighter(editor)
            assertNull(
                "A normal caret at the boundary before '{' is outside the block",
                highlighter.findClosetBracePair(1)
            )
            assertNotNull(
                "A normal caret inside the braces should highlight the block",
                highlighter.findClosetBracePair(2)
            )
        } finally {
            editor.settings.isBlockCursor = previous
        }
    }

    fun testBlockCaretOnOuterOpeningBraceWithAdjacentInnerBrace() {
        val text = "{{}}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        withBlockCaret(editor) {
            val pair = BracketBlockHighlighter(editor).findClosetBracePair(0)
            assertNotNull("Expected the outer block when the block caret is on the outer '{'", pair)
            assertEquals(0, pair!!.leftBrace.offset)
            assertEquals(text.length, pair!!.rightBrace.offset)
        }
    }

    fun testBlockCaretOnInnerOpeningBraceWithAdjacentOuterBrace() {
        val text = "{{}}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        withBlockCaret(editor) {
            val pair = BracketBlockHighlighter(editor).findClosetBracePair(1)
            assertNotNull("Expected the inner block when the block caret is on the inner '{'", pair)
            assertEquals(1, pair!!.leftBrace.offset)
            assertEquals(3, pair!!.rightBrace.offset)
        }
    }

    fun testBlockCaretListenerHighlightsAdjacentBracesWhenCaretMoves() {
        val text = "{{}}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            withBlockCaret(editor) {
                editor.caretModel.moveToOffset(1)
                UIUtil.dispatchAllInvocationEvents()
                val inner = bracketHighlighters(editor)
                assertEquals(1, inner.size)
                assertEquals(1, inner.first().startOffset)
                assertEquals(3, inner.first().endOffset)

                editor.caretModel.moveToOffset(0)
                UIUtil.dispatchAllInvocationEvents()
                val outer = bracketHighlighters(editor)
                assertEquals(1, outer.size)
                assertEquals(0, outer.first().startOffset)
                assertEquals(text.length, outer.first().endOffset)
            }
        } finally {
            listener.dispose()
        }
    }

    fun testBlockCaretBeforeOpeningBraceDoesNotHighlightThroughListener() {
        val text = "x{}"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            withBlockCaret(editor) {
                editor.caretModel.moveToOffset(1)
                UIUtil.dispatchAllInvocationEvents()
                assertEquals(1, bracketHighlighters(editor).size)

                editor.caretModel.moveToOffset(0)
                UIUtil.dispatchAllInvocationEvents()
                assertTrue(
                    "Caret on 'x' should not highlight the following block",
                    bracketHighlighters(editor).isEmpty()
                )
            }
        } finally {
            listener.dispose()
        }
    }

    private fun bracketHighlighters(editor: Editor) =
        editor.markupModel.allHighlighters.filter { it.customRenderer is HighlightRenderer }
}
