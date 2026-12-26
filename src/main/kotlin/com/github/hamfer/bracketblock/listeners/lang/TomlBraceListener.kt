package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val TOML = languageSpec(
    "toml", "TOML", setOf("toml"),
    pairs = mapOf(
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("LITERAL_STRING" to "LITERAL_STRING"),
        "double_quotes" to listOf("BASIC_STRING" to "BASIC_STRING"),
        "triple_quotes" to listOf("MULTILINE_BASIC_STRING" to "MULTILINE_BASIC_STRING", "MULTILINE_LITERAL_STRING" to "MULTILINE_LITERAL_STRING")
    ),
    multiline = setOf("triple_quotes"),
    stringElementMarkers = setOf("STRING"),
    multilineStringMarkers = setOf("MULTILINE", "BASIC_STRING", "LITERAL_STRING")
)

class TomlBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, TOML) {
    companion object : BraceListenerMeta by languageMeta(TOML, ::TomlBraceListener)
}
