package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.BracePair

/** Settings-driven filters shared by every strategy and the listener. */
object PairFilters {
    fun passes(context: ListenerContext, pair: BracePair): Boolean {
        val state = context.currentState()
        if (!state.onlyMultilineHighlight && !state.removeHighlightWhenEmpty) return true
        val text = context.documentText()
        if (text.isEmpty()) return true
        val leftOffset = pair.leftBrace.offset.coerceIn(0, text.length - 1)
        val rightOffset = (pair.rightBrace.offset - 1).coerceIn(0, text.length - 1)
        val document = context.editor.document
        val startLine = document.getLineNumber(leftOffset)
        val endLine = document.getLineNumber(rightOffset)
        val bodyEmpty = if (state.removeHighlightWhenEmpty) {
            val bodyStart = (leftOffset + pair.leftBrace.text.length).coerceIn(0, text.length)
            val bodyEnd = (rightOffset + 1 - pair.rightBrace.text.length).coerceIn(0, text.length)
            bodyEnd <= bodyStart
        } else {
            false
        }
        return state.allowsHighlight(startLine, endLine, bodyEmpty)
    }
}
