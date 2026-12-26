package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class CssBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = CssBraceListener.Companion
    override val sampleFileName = "Sample.css"
    override val expectedLanguages = setOf("css", "scss", "less")
    override val pairChecks = listOf(
        PairCheck("var(--space)", 5, "(", ")"),
        PairCheck("(parentheses) [square brackets] {curly braces}", 2, "\"", "\""),
        PairCheck("'sample'", 2, "'", "'"),
        PairCheck("--accent", 2, "{", "}"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("root", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
