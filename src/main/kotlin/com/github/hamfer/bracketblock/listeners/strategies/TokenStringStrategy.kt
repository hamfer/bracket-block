package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.github.hamfer.bracketblock.listeners.PairCandidate
import com.github.hamfer.bracketblock.listeners.PairPriority
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.intellij.openapi.editor.ex.EditorEx

/** Token-stream string strategy used by the fallback listener. */
class TokenStringStrategy(private val context: ListenerContext) : PairStrategy {
    override fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate> {
        val fileText = context.documentText()
        if (fileText.isEmpty()) return emptySequence()
        val fileType = context.psiFile?.fileType ?: return emptySequence()
        val editorEx = context.editor as? EditorEx ?: return emptySequence()
        if (context.isInComment(offset)) return emptySequence()
        val (quoteChar, range) =
            BraceMatchingUtilAdapter.findStringTokenByElementType(editorEx, offset)
                ?: BraceMatchingUtilAdapter.findStringTokenAtOffset(fileText, fileType, offset)
                ?: return emptySequence()
        val tokenText = fileText.subSequence(range.first, range.last + 1).toString()
        val categoryId = when {
            tokenText.startsWith("\"\"\"") -> "triple_quotes"
            tokenText.startsWith("'''") -> "triple_single_quotes"
            quoteChar == '`' -> "backticks"
            quoteChar == '\'' -> "single_quotes"
            else -> "double_quotes"
        }
        if (categoryId !in context.symbolSettings.symbolCategories.map { it.id }) return emptySequence()
        if (categoryId !in context.currentState().getEnabledCategoryIds(context.symbolSettings)) return emptySequence()
        val braceText = when {
            categoryId == "triple_quotes" -> "\"\"\""
            categoryId == "triple_single_quotes" -> "'''"
            quoteChar == '`' -> "`"
            quoteChar == '\'' -> "'"
            else -> "\""
        }
        if (categoryId != "triple_quotes" && categoryId != "triple_single_quotes" && categoryId != "backticks" &&
            context.editor.document.getLineNumber(range.first) != context.editor.document.getLineNumber(range.last)
        ) return emptySequence()
        return sequenceOf(
            PairCandidate(
                categoryId,
                BracePair(braceText, braceText, range.first, range.last + 1),
                PairPriority.STRING
            )
        )
    }
}
