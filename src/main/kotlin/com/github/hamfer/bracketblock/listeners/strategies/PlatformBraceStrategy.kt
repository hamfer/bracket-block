package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.highlighter.BracketBlockConstant
import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.github.hamfer.bracketblock.listeners.PairCandidate
import com.github.hamfer.bracketblock.listeners.PairPriority
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.intellij.lang.LanguageBraceMatching
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.psi.tree.IElementType

/**
 * Platform highlighter/brace-matcher strategy used by the fallback listener.
 * Keeps the original token-stream behavior for languages without a PSI plugin.
 */
class PlatformBraceStrategy(
    private val context: ListenerContext,
    private val tokenPairs: Map<String, List<Pair<String, String>>>,
    private val multilineCategories: Set<String> = emptySet()
) : PairStrategy {

    private val languageBracePairs: List<Pair<IElementType, IElementType>> by lazy {
        val language = context.psiFile?.language ?: return@lazy emptyList()
        val matcher = LanguageBraceMatching.INSTANCE.forLanguage(language) ?: return@lazy emptyList()
        matcher.pairs.map { Pair(it.leftBraceType, it.rightBraceType) }
    }

    override fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate> {
        val fileType = context.psiFile?.fileType ?: return emptySequence()
        val fileText = context.documentText()
        val editorEx = context.editor as? EditorEx ?: return emptySequence()
        val highlighter = editorEx.highlighter
        val enabled = context.currentState().getEnabledCategoryIds(context.symbolSettings)
        val enabledNames = HashSet<Pair<String, String>>()
        for (category in enabled) {
            tokenPairs[category]?.let { enabledNames.addAll(it) }
        }
        val braceTokens = languageBracePairs.filter { (left, right) ->
            (left.toString() to right.toString()) in enabledNames
        }
        if (braceTokens.isEmpty()) return emptySequence()

        val candidates = ArrayList<PairCandidate>()
        val initialSearchOffset = (offset + 1).coerceAtMost(fileText.length)
        for ((leftType, rightType) in braceTokens) {
            var searchOffset = initialSearchOffset
            while (searchOffset > 0) {
                val leftIterator = highlighter.createIterator(searchOffset)
                val leftOffset = BraceMatchingUtilAdapter.findLeftLParen(
                    leftIterator, leftType, rightType, fileText, fileType, isBlockCaret = false
                )
                if (leftOffset == BracketBlockConstant.NON_OFFSET || leftOffset >= searchOffset) break
                val rightOffset = BraceMatchingUtilAdapter.findMatchingRightBrace(
                    editorEx, leftOffset, leftType, rightType, fileText, fileType
                )
                if (rightOffset == BracketBlockConstant.NON_OFFSET) {
                    searchOffset = leftOffset
                    continue
                }
                if (context.containsCaret(offset, leftOffset, rightOffset) &&
                    !context.isInComment(leftOffset) && !context.isInComment(rightOffset - 1)
                ) {
                    val leftText = fileText.subSequence(leftIterator.start, leftIterator.end).toString()
                    val rightIterator = highlighter.createIterator(rightOffset - 1)
                    val rightText = fileText.subSequence(rightIterator.start, rightIterator.end).toString()
                    val category = tokenPairs.entries.firstOrNull { entry ->
                        entry.value.any { it.first == leftType.toString() && it.second == rightType.toString() }
                    }?.key ?: ""
                    candidates.add(
                        PairCandidate(
                            category,
                            BracePair(leftText, rightText, leftOffset, rightOffset),
                            PairPriority.DELIMITER
                        )
                    )
                }
                searchOffset = leftOffset
            }
        }
        return candidates.asSequence()
    }
}
