package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val KOTLIN = languageSpec(
    "kotlin", "Kotlin", setOf("kotlin"),
    pairs = mapOf(
        "parentheses" to listOf("LPAR" to "RPAR"),
        "square_brackets" to listOf("LBRACKET" to "RBRACKET"),
        "curly_braces" to listOf("LBRACE" to "RBRACE"),
        "angle_brackets" to listOf("LT" to "GT"),
        "single_quotes" to listOf("CHARACTER_LITERAL" to "CHARACTER_LITERAL"),
        "double_quotes" to listOf("OPEN_QUOTE" to "CLOSING_QUOTE", "REGULAR_STRING_PART" to "REGULAR_STRING_PART"),
        "triple_quotes" to listOf("KtStringTemplateExpression" to "KtStringTemplateExpression"),
        "backticks" to listOf("KtNameReferenceExpression" to "KtNameReferenceExpression")
    ),
    multiline = setOf("triple_quotes"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST"),
    stringElementMarkers = setOf("OPEN_QUOTE", "CLOSING_QUOTE", "REGULAR_STRING_PART", "CHARACTER_LITERAL", "StringTemplate"),
    multilineStringMarkers = setOf("MULTILINE", "TRIPLE")
)

class KotlinBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, KOTLIN) {
    companion object : BraceListenerMeta by languageMeta(KOTLIN, ::KotlinBraceListener)
}
