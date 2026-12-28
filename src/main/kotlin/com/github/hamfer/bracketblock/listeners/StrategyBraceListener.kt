package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.brace.bracketCategoryId
import com.github.hamfer.bracketblock.highlighter.BracketBlockConstant
import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.lang.LanguageSpec
import com.github.hamfer.bracketblock.listeners.strategies.PsiDelimiterStrategy
import com.github.hamfer.bracketblock.listeners.strategies.PsiStringStrategy
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.psi.PsiFile
import java.awt.Font

/**
 * Strategy-driven listener: owns settings, caret/filter arbitration and rendering;
 * language parsing details live in [PairStrategy] instances.
 */
open class StrategyBraceListener(
    protected val editor: Editor,
    protected val psiFile: PsiFile?,
    private val spec: LanguageSpec,
    extraStrategies: ((ListenerContext) -> List<PairStrategy>)? = null
) : BraceListener {

    private val pluginSettings: PluginSettings = PluginSettings.getInstance()

    internal var previewStateProvider: (() -> PluginSettingsState)? = null

    private val context: ListenerContext = ListenerContext(
        editor = editor,
        psiFile = psiFile,
        symbolSettings = spec.settings,
        stateProvider = { previewStateProvider?.invoke() ?: pluginSettings.state },
        commentMarkers = spec.commentMarkers
    )

    private val strategies: List<PairStrategy> =
        extraStrategies?.invoke(context) ?: defaultStrategies()

    private fun defaultStrategies(): List<PairStrategy> = buildList {
        add(
            PsiDelimiterStrategy(
                context = context,
                pairs = spec.pairs,
                anglePairAncestorMarkers = spec.anglePairAncestorMarkers,
                tagPairTargets = spec.tagPairTargets,
                pairAncestorMarkers = spec.pairAncestorMarkers
            )
        )
        add(
            PsiStringStrategy(
                context = context,
                pairs = spec.pairs,
                multilineCategories = spec.multilineCategories,
                stringElementMarkers = spec.stringElementMarkers,
                multilineStringMarkers = spec.multilineStringMarkers,
                opaqueElementMarkers = spec.opaqueStringMarkers
            )
        )
        spec.extraStrategyFactories.forEach { add(it.create(context)) }
    }

    override val symbolSettings: LanguageSymbolSettings get() = spec.settings
    override val supportedLanguages: Set<String> get() = spec.supportedLanguages

    /** Language id used to look up persisted settings. */
    open val settingsLanguageId: String get() = symbolSettings.languageId

    private fun currentState(): PluginSettingsState = context.currentState()

    override fun findClosestBracePair(offset: Int): BracePair? {
        // A pending edit leaves live PSI stale; commit first (write action, outside the read).
        context.psi.ensureCommitted()
        // Caret listeners run on EDT without read access; strategies walk PSI (element.parent, stubs).
        return com.intellij.openapi.application.ReadAction.compute<BracePair?, RuntimeException> {
            if (offset < 0 || offset > editor.document.textLength) return@compute null
            val enabled = currentState().getEnabledCategoryIds(symbolSettings)
            if (enabled.isEmpty()) return@compute null
            val candidates = strategies.asSequence()
                .flatMap { it.findCandidates(context, offset) }
                .filter { it.categoryId in enabled }
                .filter {
                    context.containsCaret(
                        offset, it.caretLeft, it.caretRight, it.pair.leftBrace.text.isEmpty()
                    )
                }
                .filter { PairFilters.passes(context, it.pair) }
                .toList()
            if (candidates.isEmpty()) return@compute null
            val maxPriority = candidates.maxOf { it.priority }
            val chosen = candidates.asSequence()
                .filter { it.priority == maxPriority }
                .minByOrNull { it.spanLength }
                ?: return@compute null
            BracePair(
                chosen.pair.leftBrace.text,
                chosen.pair.rightBrace.text,
                chosen.pair.leftBrace.offset,
                chosen.pair.rightBrace.offset,
                chosen.categoryId
            )
        }
    }

    override fun highlight(bracePair: BracePair?): RangeHighlighter? {
        if (bracePair == null) return null
        val textAttribute = TextAttributes(null, null, null, null, Font.PLAIN)
        val rangeHighlighter = editor.markupModel.addRangeHighlighter(
            bracePair.leftBrace.offset, bracePair.rightBrace.offset,
            HighlighterLayer.SELECTION + BracketBlockConstant.HIGHLIGHT_LAYER_WEIGHT,
            textAttribute, HighlighterTargetArea.EXACT_RANGE
        )
        val state = effectiveState(currentState(), bracePair)
        val renderer = createRenderer(state, bracePair)
        if (renderer is HighlightRenderer) {
            val startOffset = rangeHighlighter.startOffset.coerceIn(0, editor.document.textLength)
            val endOffset = rangeHighlighter.endOffset.coerceIn(startOffset, editor.document.textLength)
            val target = HighlightRenderer.targetRects(editor, startOffset, endOffset, state, bracePair)
            HighlightAnimator.forEditor(editor).prepare(
                key = startOffset to endOffset,
                target = target,
                enabled = state.enableAnimation,
                speedScale = state.animationSpeedScale,
                curve = state.animationCurve
            )
        }
        rangeHighlighter.bracketCategoryId = bracePair.categoryId
        rangeHighlighter.customRenderer = renderer
        return rangeHighlighter
    }

    protected open fun createRenderer(state: PluginSettingsState, bracePair: BracePair): CustomHighlighterRenderer =
        HighlightRenderer.fromState(state, { effectiveState(currentState(), bracePair) }, bracePair.categoryId)

    companion object {
        /** Effective settings; xml_body follows the user's exclude toggle like any other category. */
        fun effectiveState(state: PluginSettingsState, bracePair: BracePair?): PluginSettingsState = state
    }
}
