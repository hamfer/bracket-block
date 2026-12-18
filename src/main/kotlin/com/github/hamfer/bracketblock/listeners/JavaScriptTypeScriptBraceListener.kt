package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.SymbolCategory
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/**
 * JavaScript / TypeScript listener.
 *
 * Besides parentheses, brackets, braces, JSX angle brackets, single quotes and
 * double quotes, it highlights backtick template literals — which may span lines.
 */
class JavaScriptTypeScriptBraceListener(editor: Editor, psiFile: PsiFile?) : DefaultBraceListener(editor, psiFile) {
    override val symbolSettings: LanguageSymbolSettings get() = Companion.symbolSettings

    override val supportedLanguages: Set<String> get() = Companion.supportedLanguages

    override val symbolPairs: Map<String, List<Pair<String, String>>> = mapOf(
        "parentheses" to listOf(
            "LPAREN" to "RPAREN",
            "LPARENTH" to "RPARENTH"
        ),
        "square_brackets" to listOf(
            "LBRACKET" to "RBRACKET"
        ),
        "curly_braces" to listOf(
            "LBRACE" to "RBRACE"
        ),
        "angle_brackets" to listOf(
            "LT" to "GT",
            "LESS" to "GREATER"
        ),
        "single_quotes" to listOf(
            "STRING" to "STRING"
        ),
        "double_quotes" to listOf(
            "STRING" to "STRING"
        ),
        "backticks" to listOf(
            "TEMPLATE_STRING" to "TEMPLATE_STRING",
            "BACKTICK" to "BACKTICK"
        )
    )

    /** Backticks are template literals in JavaScript/TypeScript. */
    override fun stringCategoryFor(quoteChar: Char): String? = when (quoteChar) {
        '`' -> "backticks"
        else -> super.stringCategoryFor(quoteChar)
    }

    /** Template literals may span lines; ' and " may not. */
    override fun allowsMultiline(categoryId: String): Boolean = categoryId == "backticks"

    companion object : BraceListenerMeta {
        override val supportedLanguages: Set<String> =
            setOf("javascript", "typescript", "ecmascript", "jsx", "tsx")

        override val symbolSettings: LanguageSymbolSettings = LanguageSymbolSettings(
            languageId = "javascript_typescript",
            displayName = "JavaScript / TypeScript",
            symbolCategories = listOf(
                SymbolCategory("parentheses", "Parenthesis ( )"),
                SymbolCategory("square_brackets", "Square Bracket [ ]"),
                SymbolCategory("curly_braces", "Curly Brace { }"),
                SymbolCategory("angle_brackets", "Angle Bracket < >"),
                SymbolCategory("single_quotes", "Single Quote ' '"),
                SymbolCategory("double_quotes", "Double Quote \" \""),
                SymbolCategory("backticks", "Backtick ` ` (Template Literal)")
            )
        )

        override fun create(editor: Editor, psiFile: PsiFile?): BraceListener =
            JavaScriptTypeScriptBraceListener(editor, psiFile)
    }
}
