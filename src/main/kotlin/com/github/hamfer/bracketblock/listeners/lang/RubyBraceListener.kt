package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val RUBY = languageSpec(
    "ruby", "Ruby", setOf("ruby"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("single quoted like string beginning" to "string end"),
        "double_quotes" to listOf("double quoted like string beginning" to "string end"),
        "backticks" to listOf("shell command like string beginning" to "string end"),
        "heredoc" to listOf(
            "heredoc id" to "indented heredoc end",
            "heredoc id" to "heredoc end"
        )
    ),
    multiline = setOf("backticks"),
    stringElementMarkers = setOf("String", "string content", "shell command", "heredoc content"),
    multilineStringMarkers = setOf("heredoc", "HEREDOC", "backtick"),
    opaqueStringMarkers = setOf("Heredoc value", "RHeredocValueImpl", "heredoc content")
)

class RubyBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, RUBY) {
    companion object : BraceListenerMeta by languageMeta(RUBY, ::RubyBraceListener)
}
