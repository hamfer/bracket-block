package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val PYTHON = languageSpec(
    "python", "Python", setOf("python"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\""),
        "triple_quotes" to listOf("TRIPLE_STRING" to "TRIPLE_STRING", "STRING" to "STRING", "STRING_LITERAL" to "STRING_LITERAL")
    ),
    multiline = setOf("triple_quotes"),
    stringElementMarkers = setOf("STRING", "FSTRING"),
    multilineStringMarkers = setOf("TRIPLE", "MULTILINE")
)

class PythonBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, PYTHON) {
    companion object : BraceListenerMeta by languageMeta(PYTHON, ::PythonBraceListener)
}
