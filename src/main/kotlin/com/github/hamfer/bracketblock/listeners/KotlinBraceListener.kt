package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.SymbolCategory
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/** Kotlin: parentheses, square brackets, curly braces, generics, char/string literals, templates and raw strings. */
class KotlinBraceListener(editor: Editor, psiFile: PsiFile?) : DefaultBraceListener(editor, psiFile) {
    override val symbolSettings: LanguageSymbolSettings get() = Companion.symbolSettings

    override val supportedLanguages: Set<String> get() = Companion.supportedLanguages

    /** Only Kotlin's raw strings span lines; `'…'` and `"…"` never do. */
    override fun allowsMultiline(categoryId: String): Boolean = categoryId == "triple_quotes"

    override val symbolPairs: Map<String, List<Pair<String, String>>> = mapOf(
        "parentheses" to listOf(
            "LPAR" to "RPAR",
            "LPARENTH" to "RPARENTH",
            "LEFT_PAREN" to "RIGHT_PAREN"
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
            "CHARACTER_LITERAL" to "CHARACTER_LITERAL"
        ),
        "double_quotes" to listOf(
            "STRING_TEMPLATE" to "STRING_TEMPLATE",
            "REGULAR_STRING_PART" to "REGULAR_STRING_PART"
        ),
        "triple_quotes" to listOf(
            "MULTILINE_STRING" to "MULTILINE_STRING",
            "TRIPLE_QUOTE" to "TRIPLE_QUOTE"
        )
    )

    /** Kotlin also highlights raw strings. */
    override fun stringCategoryFor(quoteChar: Char): String? = when (quoteChar) {
        '\u0000' -> "triple_quotes"
        else -> super.stringCategoryFor(quoteChar)
    }

    companion object : BraceListenerMeta {
        override val supportedLanguages: Set<String> = setOf("kotlin")

        override val symbolSettings: LanguageSymbolSettings = LanguageSymbolSettings(
            languageId = "kotlin",
            displayName = "Kotlin",
            symbolCategories = listOf(
                SymbolCategory("parentheses", "Parenthesis ( )"),
                SymbolCategory("square_brackets", "Square Bracket [ ]"),
                SymbolCategory("curly_braces", "Curly Brace { }"),
                SymbolCategory("angle_brackets", "Angle Bracket < >"),
                SymbolCategory("single_quotes", "Single Quote ' '"),
                SymbolCategory("double_quotes", "Double Quote \" \""),
                SymbolCategory("triple_quotes", "Multiline String (\"\"\")")
            )
        )

        override fun create(editor: Editor, psiFile: PsiFile?): BraceListener =
            KotlinBraceListener(editor, psiFile)
    }
}
