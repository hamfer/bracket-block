package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.github.hamfer.bracketblock.listeners.PairCandidate
import com.github.hamfer.bracketblock.listeners.PairPriority
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * Resolves quoted/literal scopes through PSI, including PSI token markers,
 * standalone quote leaves and the raw-text fallback for lexers that flatten quotes.
 */
class PsiStringStrategy(
    private val context: ListenerContext,
    private val pairs: Map<String, List<Pair<String, String>>>,
    private val multilineCategories: Set<String>,
    private val stringElementMarkers: Set<String>,
    private val multilineStringMarkers: Set<String>,
    private val opaqueElementMarkers: Set<String> = emptySet()
) : PairStrategy {

    override fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate> {
        val file = context.psi.psiFile() ?: return emptySequence()
        val text = context.documentText()
        if (text.isEmpty()) return emptySequence()
        val safeOffset = offset.coerceIn(0, text.length - 1)
        if (context.isInComment(safeOffset)) return emptySequence()
        val atCaret = file.findElementAt(safeOffset) ?: return emptySequence()
        val enabled = context.currentState().getEnabledCategoryIds(context.symbolSettings)
        val enabledStringCategories = STRING_CATEGORIES
            .filter { it in enabled && !pairs[it].isNullOrEmpty() }
            .toSet()
        if (enabledStringCategories.isEmpty()) return emptySequence()
        if (isOpaqueContext(file, atCaret)) return emptySequence()

        var element: PsiElement? = atCaret
        var best: BracePair? = null
        while (element != null && element !== file) {
            val range = element.textRange ?: break
            // PSI can lag behind the document (uncommitted/detached tree): never feed
            // offsets from an older tree into the live document's line map.
            if (range.endOffset > text.length) break
            if (range.length > 0 && safeOffset in range.startOffset until range.endOffset) {
                val name = context.psi.elementTypeName(element)
                val className = element.javaClass.simpleName
                if (!context.psi.isCommentElement(name, className)) {
                    val explicitCategory = explicitStringCategory(element, name, className, enabledStringCategories)
                    val standaloneLeaf = element.firstChild == null
                    val quotedLeaf = standaloneLeaf && range.length <= 12 &&
                        QUOTE_CHARS.any { text[range.startOffset] == it }
                    val stringElement = explicitCategory != null ||
                        isStringPsiElement(name, className) ||
                        quotedLeaf
                    if (stringElement) {
                        val literalText = element.text
                        if (explicitCategory != null ||
                            isStringPsiElement(name, className) ||
                            (standaloneLeaf && isStandaloneQuotedLiteral(element, literalText))
                        ) {
                            val candidate = stringPairForElement(
                                name,
                                literalText,
                                range,
                                enabledStringCategories,
                                explicitCategory
                            )
                            val bestLength = best?.let { it.rightBrace.offset - it.leftBrace.offset }
                            if (candidate != null && (bestLength == null || range.length <= bestLength)) {
                                best = candidate
                            }
                        }
                    }
                    if (standaloneLeaf && range.length in 1..3 && quotedLeaf) {
                        val paired = pairStandaloneDelimiter(element, enabledStringCategories)
                        if (paired != null) best = paired
                    }
                }
            }
            element = element.parent
        }
        val resolved = best ?: if (context.isInComment(safeOffset)) null
            else fallbackQuotedScan(context, safeOffset, text, enabledStringCategories)
        if (resolved == null) return emptySequence()
        val category = categoryForStringPair(resolved, enabledStringCategories)
        return sequenceOf(PairCandidate(category, resolved, PairPriority.STRING))
    }

    private fun isOpaqueContext(file: PsiFile, element: PsiElement): Boolean {
        if (opaqueElementMarkers.isEmpty()) return false
        var current: PsiElement? = element
        while (current != null && current !== file) {
            val name = context.psi.elementTypeName(current) + " " + current.javaClass.simpleName
            if (opaqueElementMarkers.any { name.contains(it, ignoreCase = true) }) return true
            current = current.parent
        }
        return false
    }

    private fun categoryForStringPair(pair: BracePair, enabled: Set<String>): String {
        val delimiter = pair.leftBrace.text
        return when {
            "triple_single_quotes" in enabled && delimiter.endsWith("'") && delimiter.length == 3 -> "triple_single_quotes"
            "triple_quotes" in enabled && delimiter.length == 3 && delimiter.all { it == '"' } -> "triple_quotes"
            delimiter.contains('`') && "backticks" in enabled -> "backticks"
            delimiter.contains('\'') && "single_quotes" in enabled -> "single_quotes"
            delimiter.contains('"') && "double_quotes" in enabled -> "double_quotes"
            else -> enabled.firstOrNull() ?: "double_quotes"
        }
    }

    private fun fallbackQuotedScan(
        context: ListenerContext,
        offset: Int,
        text: CharSequence,
        enabledStringCategories: Set<String>
    ): BracePair? {
        val document = context.editor.document
        val line = document.getLineNumber(offset)
        val lineStart = document.getLineStartOffset(line)
        var index = offset.coerceAtMost(document.getLineEndOffset(line) - 1)
        while (index >= lineStart) {
            val quote = text[index]
            if (quote in QUOTE_CHARS) {
                var run = 1
                while (index - run >= lineStart && text[index - run] == quote && run < 3) run++
                val category = when {
                    quote == '`' -> "backticks"
                    run == 3 && quote == '\'' -> "triple_single_quotes"
                    run == 3 -> "triple_quotes"
                    quote == '\'' -> "single_quotes"
                    else -> "double_quotes"
                }
                if (category in enabledStringCategories) {
                    val opening = index - run + 1
                    val delimiter = quote.toString().repeat(run)
                    val beforeOpen = openerCount(text, lineStart, opening, quote)
                    if ((run == 1 && beforeOpen % 2 == 0) || run > 1) {
                        val closing = findClosing(
                            text,
                            opening + run,
                            delimiter,
                            allowsMultiline(category),
                            document.getLineEndOffset(line)
                        )
                        if (closing > index) return BracePair(delimiter, delimiter, opening, closing + run)
                    }
                }
            }
            index--
        }
        return null
    }

    private fun openerCount(text: CharSequence, start: Int, end: Int, quote: Char): Int {
        var count = 0
        var i = start
        while (i < end) {
            if (text[i] == quote) {
                var run = 1
                while (i + run < end && text[i + run] == quote) run++
                count += run
                i += run
            } else i++
        }
        return count
    }

    private fun findClosing(
        text: CharSequence,
        from: Int,
        delimiter: String,
        multiline: Boolean,
        lineEnd: Int
    ): Int {
        var i = from
        while (i < text.length) {
            if (!multiline && i > lineEnd) return -1
            if (text.startsWith(delimiter, i)) return i
            i++
        }
        return -1
    }

    private fun isStringPsiElement(name: String, className: String): Boolean {
        val combined = "$name $className"
        if (context.psi.isCommentElement(name, className)) return false
        return stringElementMarkers.any { marker -> combined.contains(marker, ignoreCase = true) }
    }

    private fun isStandaloneQuotedLiteral(element: PsiElement, literalText: String): Boolean {
        if (literalText.length < 2) return false
        val quoteOffset = literalText.indexOfAny(QUOTE_CHARS)
        if (quoteOffset < 0) return false
        val isComposite = element.firstChild != null
        if (isComposite) {
            if (quoteOffset != 0) return false
        } else {
            if (quoteOffset > 8) return false
            val prefix = literalText.substring(0, quoteOffset)
            if (!prefix.all { it.isLetterOrDigit() || it == '#' || it == '$' || it == '@' || it == '_' }) return false
        }
        val quote = literalText[quoteOffset]
        val triple = quoteOffset + 2 < literalText.length &&
            literalText[quoteOffset + 1] == quote && literalText[quoteOffset + 2] == quote
        val delimiter = quote.toString().repeat(if (triple) 3 else 1)
        val closingStart = literalText.lastIndexOf(delimiter)
        if (closingStart <= quoteOffset) return false
        val suffix = literalText.substring(closingStart + delimiter.length)
        return suffix.length <= 8 &&
            suffix.all { it.isLetterOrDigit() || it == '#' || it == '$' || it == '@' || it == '_' }
    }

    private fun explicitStringCategory(
        element: PsiElement,
        name: String,
        className: String,
        enabledStringCategories: Set<String>
    ): String? {
        for (category in enabledStringCategories) {
            for ((left, right) in pairs[category].orEmpty()) {
                if (left != right) continue
                if (left.startsWith(PSI_PREFIX)) {
                    if (context.psi.matchesPsiType(element, left.removePrefix(PSI_PREFIX))) return category
                } else if (left == name || left == className) return category
            }
        }
        return null
    }

    private fun stringPairForElement(
        name: String,
        literalText: String,
        range: com.intellij.openapi.util.TextRange,
        enabledStringCategories: Set<String>,
        explicitCategory: String?
    ): BracePair? {
        // A stale PSI tree can report offsets past the live document; never pass them to
        // Document.getLineNumber (throws IndexOutOfBoundsException).
        val document = context.editor.document
        val docLength = document.textLength
        if (range.startOffset < 0 || range.startOffset >= docLength || range.endOffset > docLength) return null
        val quoteOffset = literalText.indexOfAny(QUOTE_CHARS)
        if (quoteOffset < 0) {
            val category = explicitCategory ?: "triple_quotes"
            val multilineName = multilineStringMarkers.any { name.contains(it, ignoreCase = true) }
            if (category in enabledStringCategories && allowsMultiline(category) && multilineName) {
                return BracePair("", "", range.startOffset, range.endOffset)
            }
            return null
        }
        val quote = literalText[quoteOffset]
        val tripleQuoted = quoteOffset + 2 < literalText.length &&
            literalText[quoteOffset + 1] == quote && literalText[quoteOffset + 2] == quote
        val derivedCategory = when {
            quote == '`' -> "backticks"
            tripleQuoted && quote == '\'' -> "triple_single_quotes"
            tripleQuoted -> "triple_quotes"
            quote == '\'' -> "single_quotes"
            else -> "double_quotes"
        }
        val specialMultilineLiteral = multilineStringMarkers.any { name.contains(it, ignoreCase = true) }
        val category = when {
            derivedCategory in enabledStringCategories -> derivedCategory
            explicitCategory != null && explicitCategory in enabledStringCategories -> explicitCategory
            "triple_quotes" in enabledStringCategories && specialMultilineLiteral -> "triple_quotes"
            else -> return null
        }
        val delimiterLength = if (tripleQuoted) 3 else 1
        val delimiter = quote.toString().repeat(delimiterLength)
        val closingDelimiterStart = literalText.lastIndexOf(delimiter)
        if (closingDelimiterStart < quoteOffset + delimiterLength) return null
        if (!allowsMultiline(category) &&
            document.getLineNumber(range.startOffset) !=
            document.getLineNumber(range.endOffset - 1)
        ) return null
        val leftDelimiter = literalText.substring(0, quoteOffset) + delimiter
        val rightDelimiter = literalText.substring(closingDelimiterStart)
        return BracePair(leftDelimiter, rightDelimiter, range.startOffset, range.endOffset)
    }

    private fun pairStandaloneDelimiter(
        element: PsiElement,
        enabledStringCategories: Set<String>
    ): BracePair? {
        val text = context.documentText()
        val start = element.textRange?.startOffset ?: return null
        if (start < 0 || start >= text.length) return null
        val quote = text[start]
        if (quote !in QUOTE_CHARS) return null
        var run = 1
        while (run < 3 && start + run < text.length && text[start + run] == quote) run++
        val fullDelimiter = quote.toString().repeat(run)
        val category = when {
            quote == '`' -> "backticks"
            run == 3 && quote == '\'' -> "triple_single_quotes"
            run == 3 -> "triple_quotes"
            quote == '\'' -> "single_quotes"
            else -> "double_quotes"
        }
        if (category !in enabledStringCategories) return null
        val closing = text.indexOf(fullDelimiter, start + run)
        if (closing <= start) return null
        val end = closing + run
        if (!allowsMultiline(category) &&
            context.editor.document.getLineNumber(start) != context.editor.document.getLineNumber(end - 1)
        ) return null
        return BracePair(fullDelimiter, fullDelimiter, start, end)
    }

    private fun allowsMultiline(categoryId: String): Boolean = categoryId in multilineCategories

    companion object {
        private const val PSI_PREFIX = "PSI:"
        private val STRING_CATEGORIES = setOf("single_quotes", "double_quotes", "triple_quotes", "triple_single_quotes", "backticks")
        private val QUOTE_CHARS = charArrayOf('"', '\'', '`')
    }
}
