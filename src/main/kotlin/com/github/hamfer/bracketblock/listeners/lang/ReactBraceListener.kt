package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val REACT = languageSpec(
    "react", "React",
    setOf("react", "jsx", "tsx", "javascript", "typescript"),
    pairs = mapOf(
        "parentheses" to listOf("LPAR" to "RPAR", "PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("LBRACKET" to "RBRACKET", "PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("LBRACE" to "RBRACE", "XML_LBRACE" to "XML_RBRACE", "PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("LT" to "GT", "XML_START_TAG_START" to "XML_TAG_END"),
        "single_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL"),
        "double_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL"),
        "backticks" to listOf("BACKQUOTE" to "BACKQUOTE"),
        "xml_body" to listOf("PSI_TEXT:JSX_XML_LITERAL_EXPRESSION" to "PSI_TEXT:JSX_XML_LITERAL_EXPRESSION")
    ),
    multiline = setOf("backticks"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST"),
    tagPairTargets = setOf("JSX_XML_LITERAL_EXPRESSION"),
    stringElementMarkers = setOf("STRING_LITERAL", "STRING_TEMPLATE_PART", "XML_ATTRIBUTE_VALUE", "JSStringTemplateExpression"),
    multilineStringMarkers = setOf("TEMPLATE", "BACKQUOTE")
)

class ReactBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, REACT) {
    companion object : BraceListenerMeta by languageMeta(REACT, ::ReactBraceListener)
}
