package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val CSS = languageSpec(
    "css", "CSS", setOf("css", "scss", "less"),
    pairs = mapOf(
        "parentheses" to listOf("CSS_LPAREN" to "CSS_RPAREN", "PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("CSS_LBRACKET" to "CSS_RBRACKET", "PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("CSS_LBRACE" to "CSS_RBRACE", "PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("CSS_STRING" to "CSS_STRING", "CSS_STRING_TOKEN" to "CSS_STRING_TOKEN")
    ),
    stringElementMarkers = setOf("CSS_STRING", "CSS_STRING_TOKEN", "CSS_ATTRIBUTE_RSIDE"),
    multilineStringMarkers = emptySet()
)

class CssBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, CSS) {
    companion object : BraceListenerMeta by languageMeta(CSS, ::CssBraceListener)
}
