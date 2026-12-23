package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.github.hamfer.bracketblock.listeners.PairCandidate
import com.github.hamfer.bracketblock.listeners.PairPriority
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.intellij.openapi.editor.Editor

/**
 * Text-level delimiter fallback for file types without a usable PSI/lexer brace matcher.
 *
 * It scans the document once per modification stamp, skips comments and quoted literals,
 * and pairs delimiters by nesting. Angle brackets are only accepted when the surrounding
 * shape looks like a generic type argument (`List<int>`), not a comparison expression.
 */
class TextDelimiterStrategy(private val context: ListenerContext) : PairStrategy {

    private data class Candidate(
        val category: String,
        val pair: BracePair,
        val leftOffset: Int,
        val rightOffset: Int
    )

    private var cacheStamp = Long.MIN_VALUE
    private var cache: List<Candidate>? = null

    override fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate> {
        val text = context.documentText()
        if (text.isEmpty()) return emptySequence()
        val stamp = context.editor.document.modificationStamp
        val all = if (cacheStamp == stamp && cache != null) cache!! else build(text).also {
            cache = it
            cacheStamp = stamp
        }
        val enabled = context.currentState().getEnabledCategoryIds(context.symbolSettings)
        return all.asSequence()
            .filter { it.category in enabled && context.containsCaret(offset, it.leftOffset, it.rightOffset) }
            .map { PairCandidate(it.category, it.pair, PairPriority.DELIMITER) }
    }

    private fun build(text: CharSequence): List<Candidate> {
        val result = ArrayList<Candidate>()
        val stacks = DELIMITERS.keys.associateWith { ArrayDeque<Int>() }
        val length = text.length
        var i = 0
        while (i < length) {
            val c = text[i]
            if (c == '/' && i + 1 < length && text[i + 1] == '/') {
                i += 2
                while (i < length && text[i] != '\n' && text[i] != '\r') i++
                continue
            }
            if (c == '-' && i + 1 < length && text[i + 1] == '-' &&
                context.isInComment(i)
            ) {
                i += 2
                while (i < length && text[i] != '\n' && text[i] != '\r') i++
                continue
            }
            if (c == '/' && i + 1 < length && text[i + 1] == '*') {
                i += 2
                while (i + 1 < length && !(text[i] == '*' && text[i + 1] == '/')) i++
                i = (i + 2).coerceAtMost(length)
                continue
            }
            if (c == '"' || c == '\'' || c == '`') {
                i = skipLiteral(text, i, c)
                continue
            }
            for ((category, delimiters) in DELIMITERS) {
                val (left, right) = delimiters
                if (c == left) {
                    stacks.getValue(category).addLast(i)
                } else if (c == right) {
                    val open = stacks.getValue(category).removeLastOrNull() ?: continue
                    if (category == "angle_brackets" && !looksLikeTypeArgument(text, open, i)) continue
                    val pair = BracePair(left.toString(), right.toString(), open, i + 1)
                    result.add(Candidate(category, pair, open, i + 1))
                }
            }
            i++
        }
        return result
    }

    private fun skipLiteral(text: CharSequence, start: Int, quote: Char): Int {
        val length = text.length
        val triple = quote == '"' && start + 2 < length &&
            text[start + 1] == '"' && text[start + 2] == '"'
        val delimiter = if (triple) "\"\"\"" else quote.toString()
        var i = start + delimiter.length
        while (i < length) {
            if (delimiter.length > 1 && text.startsWith(delimiter, i)) return i + delimiter.length
            val c = text[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (delimiter.length == 1 && c == quote) return i + 1
            if (delimiter.length == 1 && (c == '\n' || c == '\r') && quote != '`') return i
            i++
        }
        return length
    }

    private fun looksLikeTypeArgument(text: CharSequence, open: Int, close: Int): Boolean {
        if (open <= 0 || close <= open + 1) return false
        val before = text[open - 1]
        if (!(before.isLetter() || before == '_' || before == '>' || before == ']')) return false
        val after = if (close + 1 < text.length) text[close + 1] else ' '
        if (!(after.isWhitespace() || after == '{' || after == '(' || after == ')' ||
                after == '[' || after == ']' || after == ',' || after == ';' ||
                after == '.' || after == '>' || after == '?' || after == ':')) return false
        val inner = text.subSequence(open + 1, close)
        if (inner.isBlank()) return false
        return inner.all { ch ->
            ch.isLetterOrDigit() || ch == '_' || ch.isWhitespace() || ch == ',' || ch == '.' ||
                ch == '?' || ch == '[' || ch == ']' || ch == '(' || ch == ')' ||
                ch == ':' || ch == '<' || ch == '>' || ch == '*'
        }
    }

    companion object {
        private val DELIMITERS: Map<String, Pair<Char, Char>> = mapOf(
            "parentheses" to ('(' to ')'),
            "square_brackets" to ('[' to ']'),
            "curly_braces" to ('{' to '}'),
            "angle_brackets" to ('<' to '>')
        )
    }
}
