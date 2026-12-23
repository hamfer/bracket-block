package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val VUE = languageSpec(
    "vue", "Vue",
    setOf("vue", "vuejs", "vue.js"),
    pairs = mapOf(
        "parentheses" to listOf("JS:LPAR" to "JS:RPAR", "PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("JS:LBRACKET" to "JS:RBRACKET", "PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("JS:LBRACE" to "JS:RBRACE", "PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf(
            "XML_START_TAG_START" to "XML_TAG_END",
            "JS:LT" to "JS:GT"
        ),
        "single_quotes" to listOf("JS:STRING_LITERAL" to "JS:STRING_LITERAL", "XML_ATTRIBUTE_VALUE" to "XML_ATTRIBUTE_VALUE"),
        "double_quotes" to listOf("JS:STRING_LITERAL" to "JS:STRING_LITERAL", "XML_ATTRIBUTE_VALUE_START_DELIMITER" to "XML_ATTRIBUTE_VALUE_END_DELIMITER"),
        "backticks" to listOf("JS:BACKQUOTE" to "JS:BACKQUOTE"),
        "xml_body" to listOf("PSI_TEXT:XML_TAG|HTML_TAG|STUBBED_TAG|TEMPLATE_TAG" to "PSI_TEXT:XML_TAG|HTML_TAG|STUBBED_TAG|TEMPLATE_TAG")
    ),
    multiline = setOf("backticks"),
    anglePairAncestorMarkers = setOf("TYPE_ARGUMENT_LIST", "TYPE_PARAMETER_LIST"),
    tagPairTargets = setOf("XML_TAG", "HTML_TAG", "STUBBED_TAG", "TEMPLATE_TAG"),
    stringElementMarkers = setOf("STRING_LITERAL", "STRING_TEMPLATE_PART", "XML_ATTRIBUTE_VALUE", "XML_ATTRIBUTE_VALUE_TOKEN", "JSStringTemplateExpression"),
    multilineStringMarkers = setOf("TEMPLATE", "BACKTICK")
)

class VueBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, VUE) {
    companion object : BraceListenerMeta by languageMeta(VUE, ::VueBraceListener)
}
