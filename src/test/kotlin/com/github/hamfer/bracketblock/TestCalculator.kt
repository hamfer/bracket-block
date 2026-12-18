package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.brace.BraceTokenTypes
import com.github.hamfer.bracketblock.highlighter.render.HighlightGeometryCalculator
import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor

/**
 * Test shim for the singleton [HighlightGeometryCalculator].
 * Keeps the old constructor shape so existing sample bodies stay readable:
 * only the leading `start`/`end` offsets matter for geometry.
 */
internal class TestCalculator(
    openingBraceOffset: Int,
    closingBraceOffsetExclusive: Int,
    settings: PluginSettingsState
) {
    private val start = openingBraceOffset
    private val end = closingBraceOffsetExclusive
    private val state = settings

    fun calculate(editor: Editor): List<HighlightPaintLine> = HighlightGeometryCalculator.calculate(
        editor,
        BracePair(BraceTokenTypes.DOUBLE_QUOTE, BraceTokenTypes.DOUBLE_QUOTE, "(", ")", start, end),
        state
    )
}
