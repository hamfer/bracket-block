package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class MarkdownBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = MarkdownBraceListener.Companion
    override val sampleFileName = "Sample.md"
    override val expectedLanguages = setOf("markdown", "md")
    override val pairChecks = listOf(
        PairCheck("nested", 2, "(", ")"),
        PairCheck("https://example.com", 4, "(", ")"),
        PairCheck("'single'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("`backtick`", 2, "`", "`"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("Markdown", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
