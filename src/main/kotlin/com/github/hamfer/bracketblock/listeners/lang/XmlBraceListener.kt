package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val XML = languageSpec(
    "xml", "XML", setOf("xml"),
    pairs = mapOf(
        "angle_brackets" to listOf("XML_START_TAG_START" to "XML_TAG_END"),
        "single_quotes" to listOf("XML_ATTRIBUTE_VALUE" to "XML_ATTRIBUTE_VALUE"),
        "double_quotes" to listOf("XML_ATTRIBUTE_VALUE_START_DELIMITER" to "XML_ATTRIBUTE_VALUE_END_DELIMITER"),
        "xml_body" to listOf("PSI_TEXT:XML_TAG" to "PSI_TEXT:XML_TAG")
    ),
    tagPairTargets = setOf("XML_TAG", "HTML_TAG"),
    stringElementMarkers = setOf("XML_ATTRIBUTE_VALUE", "XML_ATTRIBUTE_VALUE_TOKEN"),
    multilineStringMarkers = emptySet()
)

class XmlBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, XML) {
    companion object : BraceListenerMeta by languageMeta(XML, ::XmlBraceListener)
}
