package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.brace.BraceTokenTypes
import com.github.hamfer.bracketblock.highlighter.BracketBlockConstant
import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.github.hamfer.bracketblock.settings.SymbolCategory
import com.intellij.lang.LanguageBraceMatching
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import java.awt.Font

/**
 * Listener for languages that do not have their own implementation, and the shared
 * implementation every other listener builds on.
 *
 * It highlights parenthesis, square bracket, curly brace, angle bracket, single quote
 * and double quote. Quoted literals must stay on one line: backticks and triple quotes
 * are not highlighted at all here. Languages with more literal forms override
 * [stringCategoryFor] and [allowsMultiline].
 */
open class DefaultBraceListener(
    protected val editor: Editor,
    protected val psiFile: PsiFile?
) : BraceListener {

    override val symbolSettings: LanguageSymbolSettings get() = Companion.symbolSettings

    /** The fallback listener claims no language id; it is chosen when nothing else matches. */
    override val supportedLanguages: Set<String> get() = Companion.supportedLanguages

    /**
     * Element-type name pairs implementing each category, keyed by category id.
     * This is where a language says *how* a toggle like "Parenthesis ( )" is
     * realised in its lexer — the settings model never sees these.
     */
    protected open val symbolPairs: Map<String, List<Pair<String, String>>> = mapOf(
        "parentheses" to listOf(
            "LPARENTH" to "RPARENTH",
            "LPAR" to "RPAR",
            "LPAREN" to "RPAREN",
            "LEFT_PAREN" to "RIGHT_PAREN",
            "L_PARENTH" to "R_PARENTH"
        ),
        "square_brackets" to listOf(
            // Plain text (the default listener's main case) lexes [ ] as L_BRACKET/R_BRACKET.
            "L_BRACKET" to "R_BRACKET",
            "LBRACKET" to "RBRACKET",
            "LSQBRACKET" to "RSQBRACKET",
            "LEFT_SQ_BRACKET" to "RIGHT_SQ_BRACKET",
            "L_SQBRACKET" to "R_SQBRACKET"
        ),
        "curly_braces" to listOf(
            "LBRACE" to "RBRACE",
            "LCURLY" to "RCURLY",
            "LEFT_BRACE" to "RIGHT_BRACE",
            "L_BRACE" to "R_BRACE"
        ),
        "angle_brackets" to listOf(
            // Plain text lexes < > as L_BROCKET/R_BROCKET (the platform's own spelling).
            "L_BROCKET" to "R_BROCKET",
            "LT" to "GT",
            "LESS" to "GREATER",
            "LEFT_ANGLE" to "RIGHT_ANGLE",
            "LANGLE" to "RANGLE"
        ),
        "single_quotes" to listOf(
            "CHAR_LITERAL" to "CHAR_LITERAL",
            "SINGLE_QUOTE" to "SINGLE_QUOTE"
        ),
        "double_quotes" to listOf(
            "STRING_LITERAL" to "STRING_LITERAL",
            "DOUBLE_QUOTE" to "DOUBLE_QUOTE"
        )
    )

    protected val pluginSettings: PluginSettings = PluginSettings.getInstance()
    protected val highlighter = (editor as EditorEx).highlighter

    /**
     * Optional state override, used by the settings preview so it can highlight with
     * the settings being edited instead of the persisted ones.
     */
    internal var previewStateProvider: (() -> PluginSettingsState)? = null

    private fun currentState(): PluginSettingsState =
        previewStateProvider?.invoke() ?: pluginSettings.getState()

    /**
     * Whether literals of [categoryId] may span several lines. The fallback listener
     * only knows same-line quotes; a language with triple quotes or template literals
     * opts the matching category in.
     */
    protected open fun allowsMultiline(categoryId: String): Boolean = false

    /** Language id used to look up persisted settings. */
    open val settingsLanguageId: String get() = symbolSettings.languageId

    /** Language brace pairs are fixed for the lifetime of the file; the enabled subset is not. */
    private val languageBracePairs: List<Pair<IElementType, IElementType>> by lazy { supportedBracePairs() }

    // Settings snapshot, rebuilt only when the persisted state object is replaced or the
    // enabled map is mutated by the settings UI.
    private var cachedState: PluginSettingsState? = null
    private var cachedEnabledHash: Int = 0
    private var cachedEnabledPairs: List<Pair<IElementType, IElementType>> = emptyList()
    private var cachedEnabledCategories: Set<String> = emptySet()

    private fun enabledPairs(): List<Pair<IElementType, IElementType>> {
        refreshSettingsCache()
        return cachedEnabledPairs
    }

    private fun enabledCategories(): Set<String> {
        refreshSettingsCache()
        return cachedEnabledCategories
    }

    private fun refreshSettingsCache() {
        val state = currentState()
        val enabledHash = state.languageSymbolsEnabled.hashCode()
        if (state === cachedState && enabledHash == cachedEnabledHash) return
        val enabledCategoryIds = state.getEnabledCategoryIds(symbolSettings)
        val enabledNames = HashSet<Pair<String, String>>(enabledCategoryIds.size * 2)
        for (categoryId in enabledCategoryIds) {
            symbolPairs[categoryId]?.let { enabledNames.addAll(it) }
        }
        cachedEnabledPairs = languageBracePairs.filter { (left, right) ->
            (left.toString() to right.toString()) in enabledNames
        }
        cachedEnabledCategories = enabledCategoryIds
        cachedState = state
        cachedEnabledHash = enabledHash
    }

    override fun findClosestBracePair(offset: Int): BracePair? {
        if (offset < 0 || offset > editor.document.textLength) return null
        val bracePair = findBracePair(offset)
        val stringPair = findStringPair(offset)?.takeIf { passesHighlightFilters(it) }
        val braceContains = bracePair?.let { containsCaret(offset, it.leftBrace.offset, it.rightBrace.offset) } == true
        val stringContains = stringPair?.let { containsCaret(offset, it.leftBrace.offset, it.rightBrace.offset) } == true
        return when {
            stringContains -> stringPair          // A string literal is atomic: braces inside it are just content.
            braceContains -> bracePair
            else -> bracePair ?: stringPair
        }
    }

    /**
     * Whether the caret at [offset] belongs to a pair spanning `[leftOffset, rightOffset)`.
     * With a block caret the character at [offset] is selected, so the opening brace itself
     * belongs to the pair. With a normal caret [offset] is a boundary between characters:
     * sitting right before the opening brace is outside the pair.
     */
    private fun containsCaret(offset: Int, leftOffset: Int, rightOffset: Int): Boolean =
        if (editor.settings.isBlockCursor) {
            offset in leftOffset until rightOffset
        } else {
            offset > leftOffset && offset < rightOffset
        }

    /**
     * Applies the "multi-line only" and "no empty blocks" filters from the settings.
     * A filtered pair is treated as if it were not there, so an enclosing block that
     * does pass the filters is highlighted instead.
     */
    private fun passesHighlightFilters(pair: BracePair): Boolean {
        val state = currentState()
        if (!state.onlyMultilineHighlight && !state.removeHighlightWhenEmpty) return true
        val text = editor.document.immutableCharSequence
        if (text.isEmpty()) return true
        // Brace offsets are inclusive starts; a pair always lies inside the document.
        val leftOffset = pair.leftBrace.offset.coerceIn(0, text.length - 1)
        val rightOffset = (pair.rightBrace.offset - 1).coerceIn(0, text.length - 1)
        val document = editor.document
        val startLine = document.getLineNumber(leftOffset)
        val endLine = document.getLineNumber(rightOffset)
        // Empty means literally nothing between the braces; whitespace is content.
        val bodyEmpty = if (state.removeHighlightWhenEmpty) {
            val bodyStart = (leftOffset + pair.leftBrace.text.length).coerceIn(0, text.length)
            val bodyEnd = (rightOffset + 1 - pair.rightBrace.text.length).coerceIn(0, text.length)
            bodyEnd <= bodyStart
        } else {
            false
        }
        return state.allowsHighlight(startLine, endLine, bodyEmpty)
    }

    protected open fun findBracePair(offset: Int): BracePair? {
        val braceTokens = enabledPairs()
        if (braceTokens.isEmpty()) return null
        val fileType = psiFile?.fileType ?: return null
        val fileText = editor.document.immutableCharSequence
        val editorEx = editor as EditorEx
        val candidates = ArrayList<BracePair>(4)
        // The iterator starts one character past the caret (clamped to the document end).
        // Passing isBlockCaret = false makes findLeftLParen skip a brace whose token starts
        // at that iterator position: such a brace lies after the caret, not around it. It
        // still finds a brace at the caret itself by retreating to the previous token.
        // With block caret mode, including the token at the iterator position made the scan
        // return the same brace forever for adjacent braces (e.g. "{{}}" or "x{}").
        val initialSearchOffset = (offset + 1).coerceAtMost(fileText.length)
        for ((leftType, rightType) in braceTokens) {
            var searchOffset = initialSearchOffset
            while (searchOffset > 0) {
                val leftIterator = highlighter.createIterator(searchOffset)
                val leftOffset = BraceMatchingUtilAdapter.findLeftLParen(
                    leftIterator, leftType, rightType, fileText, fileType, isBlockCaret = false
                )
                if (leftOffset == BracketBlockConstant.NON_OFFSET || leftOffset >= searchOffset) break
                val rightOffset = BraceMatchingUtilAdapter.findMatchingRightBrace(editorEx, leftOffset, leftType, rightType, fileText, fileType)
                if (rightOffset == BracketBlockConstant.NON_OFFSET) {
                    searchOffset = leftOffset
                    continue
                }
                if (containsCaret(offset, leftOffset, rightOffset)) {
                    val leftText = fileText.subSequence(leftIterator.start, leftIterator.end).toString()
                    val rightIterator = highlighter.createIterator(rightOffset - 1)
                    val rightText = fileText.subSequence(rightIterator.start, rightIterator.end).toString()
                    val pair = BracePair(leftType, rightType, leftText, rightText, leftOffset, rightOffset)
                    if (passesHighlightFilters(pair)) {
                        candidates.add(pair)
                        break
                    }
                    // Filtered out: keep looking outward so an enclosing block of the
                    // same kind still gets its highlight.
                    searchOffset = leftOffset
                    continue
                }
                searchOffset = leftOffset
            }
        }
        return selectInnermost(candidates, offset)
    }

    /**
     * Resolve a quoted literal. The fallback listener only knows single and double
     * quotes; subclasses widen [stringCategoryFor] for their own literal forms.
     */
    protected open fun findStringPair(offset: Int): BracePair? {
        val fileText = editor.document.immutableCharSequence
        if (fileText.isEmpty()) return null
        val fileType = psiFile?.fileType ?: return null
        // Element types first (fast, no full-file scan); raw scan only when the lexer
        // cannot describe the literal (e.g. plain text or interpolated strings).
        val tokenResult = BraceMatchingUtilAdapter.findStringTokenByElementType(editor as EditorEx, offset)
        val (quoteChar, range) = tokenResult
            ?: BraceMatchingUtilAdapter.findStringTokenAtOffset(fileText, fileType, offset)
            ?: return null
        val categoryId = stringCategoryFor(quoteChar) ?: return null
        if (categoryId !in enabledCategories()) return null
        // Same-line-only categories refuse literals the lexer reports across lines.
        if (!allowsMultiline(categoryId)) {
            val document = editor.document
            if (document.getLineNumber(range.first) != document.getLineNumber(range.last)) return null
        }
        val braceText = when (quoteChar) {
            '\'' -> "'"
            '`' -> "`"
            '\u0000' -> "\"\"\""
            else -> "\""
        }
        return BracePair(BraceTokenTypes.DOUBLE_QUOTE, BraceTokenTypes.DOUBLE_QUOTE, braceText, braceText, range.first, range.last + 1)
    }

    /**
     * Category that owns a quote character, or null when this listener does not
     * highlight that literal type. The fallback listener knows only ' and ".
     */
    protected open fun stringCategoryFor(quoteChar: Char): String? = when (quoteChar) {
        '"' -> "double_quotes"
        '\'' -> "single_quotes"
        else -> null
    }

    override fun highlight(bracePair: BracePair?): RangeHighlighter? {
        if (bracePair == null) return null
        val textAttribute = TextAttributes(null, null, null, null, Font.PLAIN)
        val rangeHighlighter = editor.markupModel.addRangeHighlighter(
            bracePair.leftBrace.offset, bracePair.rightBrace.offset,
            HighlighterLayer.SELECTION + BracketBlockConstant.HIGHLIGHT_LAYER_WEIGHT,
            textAttribute, HighlighterTargetArea.EXACT_RANGE
        )
        val state = currentState()
        val renderer = createRenderer(state, bracePair)
        // Keep the moving geometry in sync with the new highlight the moment it is created:
        // a fresh renderer has not painted the leaving block yet, so the animator has to be
        // primed with it before the first repaint of the new highlight.
        if (renderer is HighlightRenderer) {
            val startOffset = rangeHighlighter.startOffset.coerceIn(0, editor.document.textLength)
            val endOffset = rangeHighlighter.endOffset.coerceIn(startOffset, editor.document.textLength)
            val target = HighlightRenderer.targetRects(editor, startOffset, endOffset, state)
            HighlightAnimator.forEditor(editor).prepare(
                key = startOffset to endOffset,
                target = target,
                enabled = state.enableAnimation,
                speedScale = state.animationSpeedScale,
                curve = state.animationCurve
            )
        }
        rangeHighlighter.customRenderer = renderer
        return rangeHighlighter
    }

    /** This listener's highlight style; subclasses may override to paint differently. */
    protected open fun createRenderer(state: PluginSettingsState, bracePair: BracePair): CustomHighlighterRenderer =
        HighlightRenderer.fromState(state) { currentState() }

    private fun supportedBracePairs(): List<Pair<IElementType, IElementType>> {
        val language = psiFile?.language ?: return emptyList()
        val matcher = LanguageBraceMatching.INSTANCE.forLanguage(language) ?: return emptyList()
        return matcher.pairs.map { Pair(it.leftBraceType, it.rightBraceType) }
    }

    private fun selectInnermost(candidates: List<BracePair>, offset: Int): BracePair? {
        val containing = candidates.filter { containsCaret(offset, it.leftBrace.offset, it.rightBrace.offset) }
        if (containing.isEmpty()) return null
        val valid = containing.filterNot { candidate ->
            containing.any { other ->
                other !== candidate &&
                    candidate.leftBrace.offset < other.leftBrace.offset &&
                    other.leftBrace.offset < candidate.rightBrace.offset &&
                    candidate.rightBrace.offset < other.rightBrace.offset
            }
        }
        return (valid.ifEmpty { containing }).minByOrNull { it.rightBrace.offset - it.leftBrace.offset }
    }

    companion object : BraceListenerMeta {
        /** Empty: this listener is the fallback, it does not claim any language id. */
        override val supportedLanguages: Set<String> = emptySet()

        override val symbolSettings: LanguageSymbolSettings = LanguageSymbolSettings(
            languageId = "default",
            displayName = "Default (All Languages)",
            symbolCategories = listOf(
                SymbolCategory("parentheses", "Parenthesis ( )"),
                SymbolCategory("square_brackets", "Square Bracket [ ]"),
                SymbolCategory("curly_braces", "Curly Brace { }"),
                SymbolCategory("angle_brackets", "Angle Bracket < >"),
                SymbolCategory("single_quotes", "Single Quote ' '"),
                SymbolCategory("double_quotes", "Double Quote \" \"")
            )
        )

        override fun create(editor: Editor, psiFile: PsiFile?): BraceListener =
            DefaultBraceListener(editor, psiFile)
    }
}
