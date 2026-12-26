package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val PHP = languageSpec(
    "php", "PHP", setOf("php"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("left single quote" to "right single quote", "PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("left double quote" to "right double quote", "PSI_TEXT:\"" to "PSI_TEXT:\""),
        "backticks" to listOf("left backtrick" to "right backtrick", "BACKTICK_STRING" to "BACKTICK_STRING")
    ),
    stringElementMarkers = setOf("String", "single quoted string", "double quoted string", "backtrick"),
    multilineStringMarkers = emptySet()
)

class PhpBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, PHP) {
    companion object : BraceListenerMeta by languageMeta(PHP, ::PhpBraceListener)
}
