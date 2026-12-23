package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val CSHARP = languageSpec(
    "csharp", "C#", setOf("csharp", "c#"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("PSI_TEXT:<" to "PSI_TEXT:>"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\""),
        "triple_quotes" to listOf("VERBATIM_STRING_LITERAL" to "VERBATIM_STRING_LITERAL", "RAW_STRING_LITERAL" to "RAW_STRING_LITERAL")
    ),
    multiline = setOf("triple_quotes"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST"),
    stringElementMarkers = setOf("STRING", "CHAR", "CHARACTER", "VERBATIM", "RAW", "INTERPOLATED"),
    multilineStringMarkers = setOf("VERBATIM", "RAW", "MULTILINE")
)

class CSharpBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, CSHARP) {
    companion object : BraceListenerMeta by languageMeta(CSHARP, ::CSharpBraceListener)
}
