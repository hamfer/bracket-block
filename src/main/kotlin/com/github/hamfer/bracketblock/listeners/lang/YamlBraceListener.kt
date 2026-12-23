package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val YAML = languageSpec(
    "yaml", "Yaml", setOf("yaml", "yml"),
    pairs = mapOf(
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("scalar string" to "scalar string", "PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("scalar dstring" to "scalar dstring", "PSI_TEXT:\"" to "PSI_TEXT:\""),
        "triple_quotes" to listOf("block scalar" to "block scalar", "block scalar EOL" to "block scalar EOL")
    ),
    multiline = setOf("triple_quotes"),
    stringElementMarkers = setOf("scalar string", "scalar dstring", "quoted"),
    multilineStringMarkers = setOf("block scalar", "YAMLScalarList", "BLOCK", "MULTILINE")
)

class YamlBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, YAML) {
    companion object : BraceListenerMeta by languageMeta(YAML, ::YamlBraceListener)
}
