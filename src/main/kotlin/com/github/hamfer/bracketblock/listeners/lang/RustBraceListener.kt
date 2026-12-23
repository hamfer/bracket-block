package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val RUST = languageSpec(
    "rust", "Rust", setOf("rust"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("PSI_TEXT:<" to "PSI_TEXT:>"),
        "pipes" to listOf("PSI_TEXT:|" to "PSI_TEXT:|"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\""),
        "triple_quotes" to listOf(
            "RAW_STRING_LITERAL" to "RAW_STRING_LITERAL",
            "RAW_STRING" to "RAW_STRING"
        )
    ),
    multiline = setOf("triple_quotes"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST", "PATH_GENERIC_ARGUMENTS", "RsTypeArgumentList", "RsTypeParameterList"),
    stringElementMarkers = setOf("STRING", "CHAR", "RAW"),
    multilineStringMarkers = setOf("RAW", "MULTILINE"),
    pairAncestorMarkers = mapOf(
        "pipes" to setOf("LAMBDA_EXPR", "RsLambdaExpr")
    )
)

class RustBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, RUST) {
    companion object : BraceListenerMeta by languageMeta(RUST, ::RustBraceListener)
}
