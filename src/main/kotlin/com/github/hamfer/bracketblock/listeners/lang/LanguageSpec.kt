package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListener
import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.github.hamfer.bracketblock.listeners.PairStrategyFactory
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.SymbolCategory
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/**
 * Declarative description of one language listener.
 *
 * A language only supplies parse/token knowledge and optional strategy factories.
 * The listener owns selection, settings, filters and rendering.
 */
data class LanguageSpec(
    val languageId: String,
    val displayName: String,
    val supportedLanguages: Set<String>,
    val pairs: Map<String, List<Pair<String, String>>>,
    val multilineCategories: Set<String> = emptySet(),
    val anglePairAncestorMarkers: Set<String> = emptySet(),
    val tagPairTargets: Set<String> = emptySet(),
    val stringElementMarkers: Set<String> = emptySet(),
    val multilineStringMarkers: Set<String> = emptySet(),
    val categoryLabels: Map<String, String> = emptyMap(),
    val opaqueStringMarkers: Set<String> = emptySet(),
    val pairAncestorMarkers: Map<String, Set<String>> = emptyMap(),
    val commentMarkers: List<Pair<String, String>> = emptyList(),
    val extraStrategyFactories: List<PairStrategyFactory> = emptyList()
) {
    val stringCategories: Set<String>
        get() = pairs.keys.filter { it in STRING_CATEGORY_IDS }.toSet()

    val settings: LanguageSymbolSettings = LanguageSymbolSettings(
        languageId,
        displayName,
        pairs.keys.map { id -> SymbolCategory(id, categoryLabels[id] ?: categoryLabel(id)) }
    )

    fun allowsMultiline(categoryId: String): Boolean = categoryId in multilineCategories

    fun categoryForQuoteChar(quoteChar: Char): String? = when (quoteChar) {
        '\u0000' -> "triple_quotes".takeIf { it in pairs }
        '\'' -> "single_quotes".takeIf { it in pairs }
        '"' -> "double_quotes".takeIf { it in pairs }
        '`' -> "backticks".takeIf { it in pairs }
        else -> null
    }

    private fun categoryLabel(id: String): String = when (id) {
        "parentheses" -> "Parenthesis ( )"
        "square_brackets" -> "Square Bracket [ ]"
        "curly_braces" -> "Curly Brace { }"
        "angle_brackets" -> "Angle Bracket < >"
        "single_quotes" -> "Single Quote ' '"
        "double_quotes" -> "Double Quote \" \""
        "triple_quotes" -> "Multiline String (\"\"\")"
        "triple_single_quotes" -> "Multiline String (''' ''')"
        "backticks" -> "Backtick ` `"
        "pipes" -> "Vertical Bar | |"
        "heredoc" -> "Heredoc (<<~TEXT TEXT)"
        "xml_body" -> "XML Body"
        else -> id.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    companion object {
        private val STRING_CATEGORY_IDS = setOf(
            "single_quotes", "double_quotes", "triple_quotes", "triple_single_quotes", "backticks"
        )
    }
}

/** Standard PSI strategy composition; custom specs may override [LanguageSpec.strategyFactories]. */
internal fun defaultPsiStrategies(): List<PairStrategyFactory>? = null

internal fun languageSpec(
    languageId: String,
    displayName: String,
    languageIds: Set<String>,
    pairs: Map<String, List<Pair<String, String>>>,
    multiline: Set<String> = emptySet(),
    anglePairAncestorMarkers: Set<String> = emptySet(),
    tagPairTargets: Set<String> = emptySet(),
    stringElementMarkers: Set<String> = emptySet(),
    multilineStringMarkers: Set<String> = emptySet(),
    categoryLabels: Map<String, String> = emptyMap(),
    opaqueStringMarkers: Set<String> = emptySet(),
    pairAncestorMarkers: Map<String, Set<String>> = emptyMap(),
    commentMarkers: List<Pair<String, String>> = emptyList(),
    extraStrategyFactories: List<PairStrategyFactory> = emptyList()
): LanguageSpec = LanguageSpec(
    languageId = languageId,
    displayName = displayName,
    supportedLanguages = languageIds,
    pairs = pairs,
    multilineCategories = multiline,
    anglePairAncestorMarkers = anglePairAncestorMarkers,
    tagPairTargets = tagPairTargets,
    stringElementMarkers = stringElementMarkers,
    multilineStringMarkers = multilineStringMarkers,
    categoryLabels = categoryLabels,
    opaqueStringMarkers = opaqueStringMarkers,
    pairAncestorMarkers = pairAncestorMarkers,
    commentMarkers = commentMarkers,
    extraStrategyFactories = extraStrategyFactories
)

internal fun languageMeta(
    spec: LanguageSpec,
    creator: (Editor, PsiFile?) -> StrategyBraceListener
): BraceListenerMeta = object : BraceListenerMeta {
    override val symbolSettings: LanguageSymbolSettings = spec.settings
    override val supportedLanguages: Set<String> = spec.supportedLanguages
    override fun create(editor: Editor, psiFile: PsiFile?): BraceListener = creator(editor, psiFile)
}
