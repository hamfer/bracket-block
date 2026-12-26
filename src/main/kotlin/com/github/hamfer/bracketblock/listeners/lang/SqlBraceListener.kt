package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

private val SQL = languageSpec(
    "sql", "SQL", setOf("sql"),
    pairs = mapOf(
        "parentheses" to listOf("PSI_TEXT:(" to "PSI_TEXT:)"),
        "square_brackets" to listOf("PSI_TEXT:[" to "PSI_TEXT:]"),
        "curly_braces" to listOf("PSI_TEXT:{" to "PSI_TEXT:}"),
        "single_quotes" to listOf("PSI_TEXT:'" to "PSI_TEXT:'"),
        "double_quotes" to listOf("PSI_TEXT:\"" to "PSI_TEXT:\"")
    ),
    stringElementMarkers = setOf("STRING", "QUOTED"),
    multilineStringMarkers = emptySet(),
    commentMarkers = listOf("--" to "", "/*" to "*/")
)

class SqlBraceListener(editor: Editor, psiFile: PsiFile?) :
    StrategyBraceListener(editor, psiFile, SQL) {
    companion object : BraceListenerMeta by languageMeta(SQL, ::SqlBraceListener)
}
