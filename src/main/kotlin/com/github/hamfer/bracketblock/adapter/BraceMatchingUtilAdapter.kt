package com.github.hamfer.bracketblock.adapter

import com.github.hamfer.bracketblock.highlighter.BracketBlockConstant
import com.intellij.codeInsight.highlighting.BraceMatchingUtil.*
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.highlighter.HighlighterIterator
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.psi.tree.IElementType
import java.util.Stack


object BraceMatchingUtilAdapter {
    /**
     * Languages that support triple-double-quote ("\"\"\"") multi-line strings.
     * These languages use """ for multi-line strings.
     */
    private val TRIPLE_QUOTE_LANGUAGES = setOf(
        "Python", "Kotlin", "Scala", "Java", "JavaScript", "TypeScript", "Ruby", "Swift", "Rust", "Go", "Dart"
    )

    /**
     * Languages that support backtick (`) template strings / multi-line strings.
     * These languages use backticks for template literals or multi-line strings.
     */
    private val BACKTICK_LANGUAGES = setOf(
        "JavaScript", "TypeScript", "Go", "Rust", "Swift", "Kotlin", "Dart", "Python", "Markdown"
    )

    /**
     * Check if the file's language supports triple-quote multi-line strings.
     */
    fun supportsTripleQuotes(fileType: FileType?): Boolean {
        if (fileType !is LanguageFileType) return false
        val languageId = fileType.language.id
        return TRIPLE_QUOTE_LANGUAGES.any { languageId.contains(it, ignoreCase = true) }
    }

    /**
     * Check if the file's language supports backtick template strings.
     */
    fun supportsBackticks(fileType: FileType?): Boolean {
        if (fileType !is LanguageFileType) return false
        val languageId = fileType.language.id
        return BACKTICK_LANGUAGES.any { languageId.contains(it, ignoreCase = true) }
    }

    /** Upper bound for the token walk around a literal; keeps a broken lexer from scanning the file. */
    private const val MAX_STRING_TOKENS = 4096

    private fun IElementType.isStringLike(): Boolean {
        val name = toString()
        return name.contains("STRING", ignoreCase = true) ||
            name.contains("CHAR", ignoreCase = true) ||
            name.contains("QUOTE", ignoreCase = true) ||
            name.contains("TEMPLATE", ignoreCase = true) ||
            name.contains("TEXT_BLOCK", ignoreCase = true)
    }

    private fun Char.isQuoteChar(): Boolean = this == '"' || this == '\'' || this == '`'

    /**
     * Find a string token at [offset] through the lexer token stream (element types).
     * Much faster than rescanning document text, and naturally skips comments and code.
     * Returns null when the language has no string tokens (e.g. plain text), so callers
     * can fall back to [findStringTokenAtOffset].
     */
    fun findStringTokenByElementType(editorEx: EditorEx, offset: Int): Pair<Char, IntRange>? {
        val document = editorEx.document
        if (document.textLength == 0) return null
        val safeOffset = offset.coerceIn(0, document.textLength - 1)
        val text = document.immutableCharSequence
        val highlighter = editorEx.highlighter
        val iterator = highlighter.createIterator(safeOffset)
        if (iterator.atEnd() || !iterator.tokenType.isStringLike()) return null

        val tokenStart = iterator.start
        val tokenEnd = iterator.end
        if (tokenStart >= tokenEnd || tokenEnd > text.length) return null
        val tokenText = text.subSequence(tokenStart, tokenEnd)

        // Most lexers (Java, JS) emit the whole literal as one token.
        val quote = tokenText.firstOrNull()?.takeIf { it.isQuoteChar() }
        if (quote != null && tokenText.length >= 2 && tokenText.last() == quote &&
            !(tokenText.length <= 3 && tokenText.all { it == quote })
        ) {
            val marker = if (quote == '"' && tokenText.length >= 3 &&
                tokenText[0] == '"' && tokenText[1] == '"' && tokenText[2] == '"'
            ) '\u0000' else quote
            return Pair(marker, tokenStart..(tokenEnd - 1))
        }

        // Split-quote lexers (Kotlin): quotes and content are separate tokens.
        val opening = findQuoteDelimiter(editorEx, text, safeOffset, forward = false) ?: return null
        val closing = findQuoteDelimiter(editorEx, text, safeOffset, forward = true) ?: return null
        if (opening.first >= closing.first) return null
        val openQuote = text[opening.first]
        val isTriple = opening.last - opening.first + 1 == 3 && openQuote == '"'
        return Pair(if (isTriple) '\u0000' else openQuote, opening.first..closing.last)
    }

    /** Nearest quote-delimiter token in one direction, or null if none is reached. */
    private fun findQuoteDelimiter(
        editorEx: EditorEx,
        text: CharSequence,
        offset: Int,
        forward: Boolean
    ): IntRange? {
        val iterator = editorEx.highlighter.createIterator(offset)
        if (iterator.atEnd()) return null
        var steps = 0
        while (!iterator.atEnd() && steps++ < MAX_STRING_TOKENS) {
            if (iterator.tokenType.isStringLike() && isQuoteDelimiter(text, iterator.start, iterator.end)) {
                return iterator.start until iterator.end
            }
            if (forward) iterator.advance() else iterator.retreat()
        }
        return null
    }

    /** A token made only of 1..3 identical quote characters (e.g. Kotlin's OPEN_QUOTE). */
    private fun isQuoteDelimiter(text: CharSequence, start: Int, end: Int): Boolean {
        if (end <= start || end > text.length || end - start > 3) return false
        val first = text[start]
        if (!first.isQuoteChar()) return false
        for (i in start until end) if (text[i] != first) return false
        return true
    }

    /**
     * Manually scan for a string token at the given offset.
     * Returns the quote character (", ', or `) and the token range if found.
     * Fallback for languages whose lexer has no string tokens (e.g. plain text).
     */
    fun findStringTokenAtOffset(
        fileText: CharSequence,
        fileType: FileType?,
        offset: Int
    ): Pair<Char, IntRange>? {
        // Check if we're inside a triple-quote string
        if (supportsTripleQuotes(fileType)) {
            val tripleQuoteResult = findTripleQuoteString(fileText, offset)
            if (tripleQuoteResult != null) return tripleQuoteResult
        }

        // Check if we're inside a backtick string
        if (supportsBackticks(fileType)) {
            val backtickResult = findBacktickString(fileText, offset)
            if (backtickResult != null) return backtickResult
        }

        // Check for regular double/single quoted strings
        return findRegularQuotedString(fileText, offset)
    }

    /**
     * Find a regular double-quoted or single-quoted string containing the offset.
     */
    private fun findRegularQuotedString(fileText: CharSequence, offset: Int): Pair<Char, IntRange>? {
        var i = 0
        while (i < fileText.length) {
            // Strings are scanned in order and never overlap: once past the offset outside a
            // string, no later string can contain it.
            if (i > offset) return null
            val c = fileText[i]
            if (c == '"' || c == '\'') {
                val start = i
                i++
                var escapeNext = false
                var foundClosing = false
                while (i < fileText.length) {
                    val cc = fileText[i]
                    // Regular quoted literals and char literals never span lines. Stopping at the
                    // line break keeps a stray quote (an apostrophe in a comment, say) from
                    // pairing with one far below and swallowing the caret's real block.
                    if (cc == '\n' || cc == '\r') break
                    if (escapeNext) {
                        escapeNext = false
                    } else if (cc == '\\') {
                        escapeNext = true
                    } else if (cc == c) {
                        // Found closing quote
                        val end = i + 1 // exclusive
                        if (offset in start..<end) {
                            return Pair(c, IntRange(start, end - 1))
                        }
                        foundClosing = true
                        break
                    }
                    i++
                }
                // After finding closing quote, continue from after it. An unterminated literal is
                // skipped: the outer loop resumes at the line break and scans the next line.
                if (foundClosing) {
                    i++ // Move past the closing quote
                }
            } else {
                i++
            }
        }
        return null
    }

    /**
     * Find a triple-quoted multi-line string containing the offset.
     * Looks for \"\"\" ... \"\"\" pattern.
     */
    private fun findTripleQuoteString(fileText: CharSequence, offset: Int): Pair<Char, IntRange>? {
        val text = fileText.toString()
        val tripleQuote = "\"\"\""

        var opening = text.indexOf(tripleQuote)
        while (opening >= 0) {
            // A string starting after the offset cannot contain it; and later ones start later.
            if (opening > offset) return null
            val closing = text.indexOf(tripleQuote, opening + 3)
            if (closing < 0) return null
            val end = closing + 3 // exclusive
            if (offset in opening..<end) {
                // Use a special char to denote triple-quote
                return Pair('\u0000', IntRange(opening, end - 1)) // null char as marker
            }
            opening = text.indexOf(tripleQuote, end)
        }
        return null
    }

    /**
     * Find a backtick template string containing the offset.
     * Looks for ` ... ` pattern (with escaped backtick support).
     */
    private fun findBacktickString(fileText: CharSequence, offset: Int): Pair<Char, IntRange>? {
        var i = 0
        while (i < fileText.length) {
            if (i > offset) return null
            if (fileText[i] == '`') {
                val start = i
                i++
                var escapeNext = false
                while (i < fileText.length) {
                    val c = fileText[i]
                    if (escapeNext) {
                        escapeNext = false
                    } else if (c == '\\') {
                        escapeNext = true
                    } else if (c == '`') {
                        val end = i + 1 // exclusive
                        if (offset in start..<end) {
                            return Pair('`', IntRange(start, end - 1))
                        }
                        break
                    }
                    i++
                }
            } else {
                i++
            }
        }
        return null
    }

    /**
     * Find the left closest brace offset position.
     *
     * @param iterator highlighter iterator
     * @param lparenTokenType left brace token type (e.g., '{')
     * @param rparenTokenType right brace token type (e.g., '}')
     * @param fileText file text
     * @param fileType file type
     * @return offset
     */
    fun findLeftLParen(
        iterator: HighlighterIterator,
        lparenTokenType: IElementType,
        rparenTokenType: IElementType,
        fileText: CharSequence?,
        fileType: FileType?, isBlockCaret: Boolean
    ): Int {
        val lastLbraceOffset = -1
        val initOffset = if (iterator.atEnd()) -1 else iterator.start
        val braceStack: Stack<IElementType> = Stack()
        while (!iterator.atEnd()) {
            val tokenType: IElementType = iterator.tokenType
            val isLeft = isLBraceToken(iterator, fileText!!, fileType!!)
            val isRight = isRBraceToken(iterator, fileText!!, fileType!!)
            // Only process tokens of the target brace types
            if (isLeft && tokenType === lparenTokenType) {
                if (!isBlockCaret && initOffset == iterator.start) {
                    iterator.retreat()
                    continue
                }
                if (braceStack.isNotEmpty()) {
                    val topToken: IElementType = braceStack.pop()
                    if (!isPairBraces(tokenType, topToken, fileType!!)) {
                        break // unmatched braces
                    }
                    if (braceStack.isEmpty() && topToken === rparenTokenType) {
                        return iterator.start
                    }
                } else {
                    return iterator.start
                }
            } else if (isRight && tokenType === rparenTokenType) {
                braceStack.push(iterator.tokenType)
            }
            iterator.retreat()
        }
        return lastLbraceOffset
    }

    /**
     * find the right closest brace offset position
     *
     * @param iterator highlight iterator
     * @param lparenTokenType left brace token type (e.g., '{')
     * @param rparenTokenType right brace token type (e.g., '}')
     * @param fileText file text
     * @param fileType file type
     * @return offset
     */
    fun findRightRParen(
        iterator: HighlighterIterator,
        lparenTokenType: IElementType,
        rparenTokenType: IElementType,
        fileText: CharSequence?,
        fileType: FileType?, isBlockCaret: Boolean
    ): Int {
        val lastRbraceOffset = BracketBlockConstant.NON_OFFSET
        val initOffset = if (iterator.atEnd()) -1 else iterator.start
        val braceStack: Stack<IElementType> = Stack()
        while (!iterator.atEnd()) {
            val tokenType: IElementType = iterator.tokenType
            val isLeft = isLBraceToken(iterator, fileText!!, fileType!!)
            val isRight = isRBraceToken(iterator, fileText!!, fileType!!)
            // Only process tokens of the target brace types
            if (isRight && tokenType === rparenTokenType) {
                if (braceStack.isNotEmpty()) {
                    val topToken: IElementType = braceStack.pop()
                    if (!isPairBraces(tokenType, topToken, fileType!!)) {
                        break // unmatched braces
                    }
                    if (braceStack.isEmpty() && topToken === lparenTokenType) {
                        return iterator.start + 1
                    }
                } else {
                    return iterator.start + 1
                }
            } else if (isLeft && tokenType === lparenTokenType) {
                if (initOffset == iterator.start && isBlockCaret) {
                    braceStack.push(iterator.tokenType)
                } else if (!isBlockCaret) {
                    braceStack.push(iterator.tokenType)
                }
            }
            iterator.advance()
        }
        return lastRbraceOffset
    }

    /**
     * Find the matching right brace for a given left brace by scanning forward from the left brace.
     * Pre-pushes the left brace type onto the stack so we only return when ITS matching right brace is found.
     */
    fun findMatchingRightBrace(
        editorEx: EditorEx,
        leftBraceOffset: Int,
        lparenTokenType: IElementType,
        rparenTokenType: IElementType,
        fileText: CharSequence,
        fileType: FileType
    ): Int {
        val iterator = editorEx.highlighter.createIterator(leftBraceOffset + 1)
        val braceStack: Stack<IElementType> = Stack()
        // Pre-push the initial left brace so we only return when ITS matching right brace is found
        braceStack.push(lparenTokenType)

        while (!iterator.atEnd()) {
            val tokenType: IElementType = iterator.tokenType
            val isLeft = isLBraceToken(iterator, fileText, fileType)
            val isRight = isRBraceToken(iterator, fileText, fileType)
            // Only process tokens of the target brace types
            if (isRight && tokenType === rparenTokenType) {
                if (braceStack.isNotEmpty()) {
                    val topToken: IElementType = braceStack.pop()
                    if (!isPairBraces(tokenType, topToken, fileType)) {
                        break // unmatched braces
                    }
                    if (braceStack.isEmpty() && topToken === lparenTokenType) {
                        return iterator.start + 1
                    }
                }
                // Stack empty but not our target left brace - continue searching
            } else if (isLeft && tokenType === lparenTokenType) {
                braceStack.push(iterator.tokenType)
            }
            iterator.advance()
        }
        return BracketBlockConstant.NON_OFFSET
    }
}

