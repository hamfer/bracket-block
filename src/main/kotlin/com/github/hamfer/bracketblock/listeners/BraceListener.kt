package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.psi.PsiFile

/**
 * Contract every language listener fulfils — it is only an interface.
 *
 * An implementation owns the symbol-pair settings for its language ([symbolSettings]),
 * declares the languages it handles ([supportedLanguages]), returns a [BracePair] for a
 * caret offset, and paints that pair in its own way ([highlight]).
 * All shared logic lives in [DefaultBraceListener].
 */
interface BraceListener {

    /** Symbol pairs this listener can highlight; each listener owns its own list. */
    val symbolSettings: LanguageSymbolSettings

    /** Language ids this listener handles. Empty for the fallback listener. */
    val supportedLanguages: Set<String>

    /** Find the closest pair containing [offset]; null when nothing valid is found. */
    fun findClosestBracePair(offset: Int): BracePair?

    /** Mark [bracePair] in the editor using this listener's own highlight style. */
    fun highlight(bracePair: BracePair?): RangeHighlighter?
}

/**
 * What a listener declares about itself without being instantiated: its settings and
 * the languages it supports. Each listener's companion object implements this, so the
 * registry can pick a listener without a language→listener table.
 */
interface BraceListenerMeta {
    val symbolSettings: LanguageSymbolSettings
    val supportedLanguages: Set<String>
    fun create(editor: Editor, psiFile: PsiFile?): BraceListener
}
