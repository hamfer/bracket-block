package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val JAVA = languageSpec(
    "java", "Java", setOf("java"),
    pairs = mapOf(
        "parentheses" to listOf("LPARENTH" to "RPARENTH"),
        "square_brackets" to listOf("LBRACKET" to "RBRACKET"),
        "curly_braces" to listOf("LBRACE" to "RBRACE"),
        "angle_brackets" to listOf("LT" to "GT"),
        "single_quotes" to listOf("CHAR_LITERAL" to "CHAR_LITERAL"),
        "double_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL"),
        "triple_quotes" to listOf("TEXT_BLOCK_LITERAL" to "TEXT_BLOCK_LITERAL")
    ),
    multiline = setOf("triple_quotes"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST", "REFERENCE_PARAMETER_LIST"),
    stringElementMarkers = setOf("STRING_LITERAL", "CHAR_LITERAL", "TEXT_BLOCK_LITERAL"),
    multilineStringMarkers = setOf("TEXT_BLOCK_LITERAL")
)

class JavaBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, JAVA) {
    companion object : BraceListenerMeta by languageMeta(JAVA, ::JavaBraceListener)
}
