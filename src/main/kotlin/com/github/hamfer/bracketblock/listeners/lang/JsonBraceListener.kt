package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val JSON = languageSpec(
    "json", "JSON", setOf("json"),
    pairs = mapOf(
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "double_quotes" to listOf("DOUBLE_QUOTED_STRING" to "DOUBLE_QUOTED_STRING")
    ),
    stringElementMarkers = setOf("STRING"),
    multilineStringMarkers = emptySet()
)

class JsonBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, JSON) {
    companion object : BraceListenerMeta by languageMeta(JSON, ::JsonBraceListener)
}
