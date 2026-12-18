package com.github.hamfer.bracketblock.highlighter

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.listeners.BraceListener
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.psi.PsiDocumentManager

class BracketBlockHighlighter(private val editor: Editor) {
    private val braceListener: BraceListener = BraceListenerFactory.createListener(
        editor,
        editor.project?.let { PsiDocumentManager.getInstance(it).getPsiFile(editor.document) }
    )

    fun findClosetBracePair(offset: Int): BracePair? = braceListener.findClosestBracePair(offset)

    /** Delegates painting to the language listener, which knows its own highlight style. */
    fun highlightBracketBlock(bracePair: BracePair?): RangeHighlighter? = braceListener.highlight(bracePair)

    fun clearHighlight(highlighterList: MutableList<RangeHighlighter>) {
        highlighterList.forEach { editor.markupModel.removeHighlighter(it) }
        highlighterList.clear()
    }
}
