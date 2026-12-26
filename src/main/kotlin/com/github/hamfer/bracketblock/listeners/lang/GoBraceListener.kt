package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val GO = languageSpec(
    "go", "Go", setOf("go"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("char" to "char"),
        "double_quotes" to listOf("string" to "string"),
        "backticks" to listOf("raw_string" to "raw_string")
    ),
    multiline = setOf("backticks"),
    stringElementMarkers = setOf("string", "STRING", "RAW", "char"),
    multilineStringMarkers = setOf("raw_string", "RAW")
)

class GoBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, GO) {
    companion object : BraceListenerMeta by languageMeta(GO, ::GoBraceListener)
}
