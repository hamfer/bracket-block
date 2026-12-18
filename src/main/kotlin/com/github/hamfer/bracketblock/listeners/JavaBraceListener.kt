package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.SymbolCategory
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/**
 * Java listener.
 *
 * Every toggle resolves through Java's own element types — `LPARENTH`/`RPARENTH`,
 * `LBRACKET`/`RBRACKET`, `LBRACE`/`RBRACE`, `LT`/`GT`, `CHAR_LITERAL`,
 * `STRING_LITERAL` and `TEXT_BLOCK_LITERAL`.
 *
 * Single and double quoted literals stay on one line; `"""…"""` text blocks may
 * span several lines and are toggled by the "Multiline String" category.
 */
class JavaBraceListener(editor: Editor, psiFile: PsiFile?) : DefaultBraceListener(editor, psiFile) {

    override val symbolSettings: LanguageSymbolSettings get() = Companion.symbolSettings

    override val supportedLanguages: Set<String> get() = Companion.supportedLanguages

    /** Only Java's text blocks span lines; `'…'` and `"…"` never do. */
    override fun allowsMultiline(categoryId: String): Boolean = categoryId == "triple_quotes"

    override val symbolPairs: Map<String, List<Pair<String, String>>> = mapOf(
        "parentheses" to listOf(
            // Java's lexer names these LPARENTH/RPARENTH; LPAREN covers derived lexers.
            "LPARENTH" to "RPARENTH",
            "LPAREN" to "RPAREN"
        ),
        "square_brackets" to listOf(
            "LBRACKET" to "RBRACKET"
        ),
        "curly_braces" to listOf(
            "LBRACE" to "RBRACE"
        ),
        "angle_brackets" to listOf(
            "LT" to "GT"
        ),
        "single_quotes" to listOf(
            "CHAR_LITERAL" to "CHAR_LITERAL"
        ),
        "double_quotes" to listOf(
            "STRING_LITERAL" to "STRING_LITERAL"
        ),
        "triple_quotes" to listOf(
            "TEXT_BLOCK_LITERAL" to "TEXT_BLOCK_LITERAL",
            "TRIPLE_QUOTE" to "TRIPLE_QUOTE",
            "MULTILINE_STRING" to "MULTILINE_STRING"
        )
    )

    /** Java also highlights `"""…"""` text blocks. */
    override fun stringCategoryFor(quoteChar: Char): String? = when (quoteChar) {
        '\u0000' -> "triple_quotes"
        else -> super.stringCategoryFor(quoteChar)
    }

    companion object : BraceListenerMeta {
        /** Language ids this listener handles; selection is driven by this set, not by a factory map. */
        override val supportedLanguages: Set<String> = setOf("java")

        override val symbolSettings: LanguageSymbolSettings = LanguageSymbolSettings(
            languageId = "java",
            displayName = "Java",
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
            JavaBraceListener(editor, psiFile)
    }
}
