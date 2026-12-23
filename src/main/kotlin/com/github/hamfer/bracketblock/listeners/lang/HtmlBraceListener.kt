package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val HTML = languageSpec(
    "html", "HTML", setOf("html", "xhtml"),
    pairs = mapOf(
        "parentheses" to listOf("JS:LPAR" to "JS:RPAR", "PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("JS:LBRACKET" to "JS:RBRACKET", "PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("JS:LBRACE" to "JS:RBRACE", "PSI_TEXT:{" to "PSI_TEXT:}"),
        "angle_brackets" to listOf("XML_START_TAG_START" to "XML_TAG_END"),
        "single_quotes" to listOf("JS:STRING_LITERAL" to "JS:STRING_LITERAL", "XML_ATTRIBUTE_VALUE" to "XML_ATTRIBUTE_VALUE"),
        "double_quotes" to listOf("JS:STRING_LITERAL" to "JS:STRING_LITERAL", "XML_ATTRIBUTE_VALUE_START_DELIMITER" to "XML_ATTRIBUTE_VALUE_END_DELIMITER"),
        "backticks" to listOf("JS:BACKQUOTE" to "JS:BACKQUOTE"),
        "xml_body" to listOf("PSI_TEXT:XML_TAG" to "PSI_TEXT:XML_TAG", "PSI_TEXT:HTML_TAG" to "PSI_TEXT:HTML_TAG")
    ),
    tagPairTargets = setOf("XML_TAG", "HTML_TAG"),
    stringElementMarkers = setOf("STRING_LITERAL", "XML_ATTRIBUTE_VALUE", "XML_ATTRIBUTE_VALUE_TOKEN"),
    multilineStringMarkers = setOf("TEMPLATE", "BACKTICK")
)

class HtmlBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, HTML) {
    companion object : BraceListenerMeta by languageMeta(HTML, ::HtmlBraceListener)
}
