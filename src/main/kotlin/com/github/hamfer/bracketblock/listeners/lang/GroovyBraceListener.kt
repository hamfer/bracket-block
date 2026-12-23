package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val GROOVY = languageSpec(
    "groovy", "Groovy", setOf("groovy", "Groovy"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("PSI_TEXT:<" to "PSI_TEXT:>"),
        "single_quotes" to listOf("single quoted string" to "single quoted string"),
        "double_quotes" to listOf("double quoted string" to "double quoted string", "Gstring begin" to "Gstring end"),
        "triple_quotes" to listOf("triple double quoted string" to "triple double quoted string"),
        "triple_single_quotes" to listOf("triple single quoted string" to "triple single quoted string")
    ),
    multiline = setOf("triple_quotes", "triple_single_quotes"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST"),
    stringElementMarkers = setOf("single quoted string", "double quoted string", "triple", "GSTRING"),
    multilineStringMarkers = setOf("triple", "MULTILINE")
)

class GroovyBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, GROOVY) {
    companion object : BraceListenerMeta by languageMeta(GROOVY, ::GroovyBraceListener)
}
