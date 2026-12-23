package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val MARKDOWN = languageSpec(
    "markdown", "Markdown", setOf("markdown", "md"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\""),
        "backticks" to listOf(
            "BACKTICK" to "BACKTICK",
            "CODE_FENCE" to "CODE_FENCE",
            "PSI:MARKDOWN_CODE_FENCE" to "PSI:MARKDOWN_CODE_FENCE",
            "PSI:MarkdownCodeFence" to "PSI:MarkdownCodeFence",
            "PSI:MarkdownCodeBlock" to "PSI:MarkdownCodeBlock"
        )
    ),
    multiline = setOf("backticks"),
    stringElementMarkers = setOf("TEXT", "CODE_SPAN", "backtick"),
    multilineStringMarkers = setOf("CODE_FENCE", "CODE_FENCE_CONTENT", "MarkdownCodeFence")
)

class MarkdownBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, MARKDOWN) {
    companion object : BraceListenerMeta by languageMeta(MARKDOWN, ::MarkdownBraceListener)
}
