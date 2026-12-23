package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val SCALA = languageSpec(
    "scala", "Scala", setOf("scala"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("Character" to "Character"),
        "double_quotes" to listOf("string content" to "string content", "interpolated string" to "interpolated string"),
        "triple_quotes" to listOf("multiline string" to "multiline string")
    ),
    multiline = setOf("triple_quotes"),
    stringElementMarkers = setOf("string content", "multiline string", "interpolated string", "Character"),
    multilineStringMarkers = setOf("multiline string", "MULTILINE")
)

class ScalaBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, SCALA) {
    companion object : BraceListenerMeta by languageMeta(SCALA, ::ScalaBraceListener)
}
