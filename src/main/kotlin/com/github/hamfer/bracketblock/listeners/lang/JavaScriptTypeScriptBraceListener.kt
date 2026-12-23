package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val JAVASCRIPT = languageSpec(
    "javascript_typescript", "JavaScript / TypeScript",
    setOf("javascript", "typescript", "ecmascript", "jsx", "tsx"),
    pairs = mapOf(
        "parentheses" to listOf("LPAR" to "RPAR"),
        "square_brackets" to listOf("LBRACKET" to "RBRACKET"),
        "curly_braces" to listOf("LBRACE" to "RBRACE"),
        "angle_brackets" to listOf("LT" to "GT"),
        "single_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL"),
        "double_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL"),
        "backticks" to listOf("BACKQUOTE" to "BACKQUOTE", "STRING_TEMPLATE_EXPRESSION" to "STRING_TEMPLATE_EXPRESSION")
    ),
    multiline = setOf("backticks"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST", "JSX", "XML_TAG"),
    stringElementMarkers = setOf("STRING_LITERAL", "STRING_TEMPLATE_PART", "STRING_TEMPLATE_EXPRESSION"),
    multilineStringMarkers = setOf("BACKQUOTE", "STRING_TEMPLATE"),
    categoryLabels = mapOf("backticks" to "Backtick ` ` (Template Literal)")
)

class JavaScriptTypeScriptBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, JAVASCRIPT) {
    companion object : BraceListenerMeta by languageMeta(JAVASCRIPT, ::JavaScriptTypeScriptBraceListener)
}
