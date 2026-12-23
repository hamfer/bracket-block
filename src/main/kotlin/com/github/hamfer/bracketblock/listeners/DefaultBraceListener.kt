package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.highlighter.BracketBlockConstant
import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.lang.DefaultLanguageSpec
import com.github.hamfer.bracketblock.listeners.lang.LanguageSpec
import com.github.hamfer.bracketblock.listeners.strategies.PlatformBraceStrategy
import com.github.hamfer.bracketblock.listeners.strategies.TextDelimiterStrategy
import com.github.hamfer.bracketblock.listeners.strategies.TokenStringStrategy
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.psi.PsiFile
import java.awt.Font

/**
 * Listener for languages that do not have their own implementation.
 * The fallback intentionally uses the platform token-stream strategies.
 */
class DefaultBraceListener(
    editor: Editor,
    psiFile: PsiFile?
) : StrategyBraceListener(
    editor = editor,
    psiFile = psiFile,
    spec = DefaultLanguageSpec,
    extraStrategies = { context -> listOf(
        PlatformBraceStrategy(
            context = context,
            tokenPairs = DefaultLanguageSpec.pairs
        ),
        TextDelimiterStrategy(context),
        TokenStringStrategy(context)
    ) }
) {
    companion object : BraceListenerMeta {
        override val symbolSettings: LanguageSymbolSettings = DefaultLanguageSpec.settings
        override val supportedLanguages: Set<String> = emptySet()
        override fun create(editor: Editor, psiFile: PsiFile?): BraceListener =
            DefaultBraceListener(editor, psiFile)
    }
}
