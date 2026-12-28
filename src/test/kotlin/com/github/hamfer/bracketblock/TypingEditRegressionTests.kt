package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil

/** Highlight must track typing and deleting; pending edits must not leave PSI stale. */
class TypingEditRegressionTests : BasePlatformTestCase() {

    private fun highlighted(editor: Editor): List<Pair<Int, Int>> = editor.markupModel.allHighlighters
        .filter { it.customRenderer is HighlightRenderer }
        .map { it.startOffset to it.endOffset }

    private fun assertMatchesFresh(editor: Editor, label: String) {
        val fresh = BracketBlockHighlighter(editor).findClosetBracePair(editor.caretModel.offset)
        val expected = if (fresh == null) emptyList() else listOf(fresh.leftBrace.offset to fresh.rightBrace.offset)
        assertEquals("highlight after $label", expected, highlighted(editor))
    }

    fun testUncommittedEditLookupUsesEditedText() {
        val text = "class A {\n  void f() {\n    int x = 1;\n  }\n}\n"
        myFixture.configureByText("U.java", text)
        val editor = myFixture.editor
        val listener = BraceListenerFactory.createListener(editor, myFixture.file)
        val at = text.indexOf("x = 1")
        val before = listener.findClosestBracePair(at + 2)
        assertEquals(21, before!!.leftBrace.offset)
        assertEquals(41, before.rightBrace.offset)
        WriteCommandAction.runWriteCommandAction(project) {
            editor.document.insertString(at, "ab")
            editor.caretModel.moveToOffset(at + 4)
        }
        val manager = PsiDocumentManager.getInstance(project)
        assertFalse(manager.isCommitted(editor.document))
        val after = listener.findClosestBracePair(at + 4)
        assertNotNull("uncommitted edit should still resolve the enclosing block", after)
        assertEquals(21, after!!.leftBrace.offset)
        assertEquals("closing brace shifts with inserted text", 43, after.rightBrace.offset)
        assertTrue("lookup commits pending edits", manager.isCommitted(editor.document))
    }

    fun testHighlightTracksTypingAndBackspace() {
        val text = "class A {\n  void f() {\n    int x = 1;\n  }\n}\n"
        myFixture.configureByText("T.java", text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            editor.caretModel.moveToOffset(text.indexOf("x = 1") + 2)
            UIUtil.dispatchAllInvocationEvents()
            assertMatchesFresh(editor, "initial")
            for (ch in " ab(1)") {
                myFixture.type(ch.toString())
                UIUtil.dispatchAllInvocationEvents()
                assertMatchesFresh(editor, "typing '$ch'")
            }
            repeat(7) {
                myFixture.performEditorAction(IdeActions.ACTION_EDITOR_BACKSPACE)
                UIUtil.dispatchAllInvocationEvents()
                assertMatchesFresh(editor, "backspace $it")
            }
        } finally {
            listener.dispose()
        }
    }

    fun testHighlightTracksDeletingWholeBlockAndTypingAgain() {
        val text = "(value)"
        myFixture.configureByText("P.txt", text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            editor.caretModel.moveToOffset(2)
            UIUtil.dispatchAllInvocationEvents()
            assertMatchesFresh(editor, "initial")
            WriteCommandAction.runWriteCommandAction(project) {
                editor.document.deleteString(0, editor.document.textLength)
                editor.caretModel.moveToOffset(0)
            }
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("empty document has no highlight", highlighted(editor).isEmpty())
            for (ch in "(a)") {
                myFixture.type(ch.toString())
                UIUtil.dispatchAllInvocationEvents()
                assertMatchesFresh(editor, "retyping '$ch'")
            }
        } finally {
            listener.dispose()
        }
    }
}
