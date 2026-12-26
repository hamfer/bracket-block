package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val CPP = languageSpec(
    "cpp", "C++", setOf("cpp", "c++", "c++17", "c++20"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("PSI_TEXT:<" to "PSI_TEXT:>"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\"")
    ),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST", "TEMPLATE_ARGUMENT_LIST", "TEMPLATE_PARAMETER_LIST", "CppTemplateArgumentList", "OCTypeParameterList"),
    stringElementMarkers = setOf("STRING", "CHAR", "CHARACTER", "RAW"),
    multilineStringMarkers = setOf("RAW", "MULTILINE")
)

class CppBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, CPP) {
    companion object : BraceListenerMeta by languageMeta(CPP, ::CppBraceListener)
}
