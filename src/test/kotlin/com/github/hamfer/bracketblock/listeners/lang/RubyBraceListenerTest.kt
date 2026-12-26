package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class RubyBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = RubyBraceListener.Companion
    override val sampleFileName = "Sample.rb"
    override val expectedLanguages = setOf("ruby")
    override val pairChecks = listOf(
        PairCheck("(1 + 2)", 2, "(", ")"),
        PairCheck("[1, 2, 3]", 2, "[", "]"),
        PairCheck("'single'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("`echo backtick`", 2, "`", "`"),
        PairCheck("\"sample\"", 2, "\"", "\""),
        PairCheck("multiline heredoc text", 2, "<<~TEXT", "TEXT"),
    )
    override val extraCategories = setOf("heredoc")
    override val outsideChecks = listOf(
        OutsideCheck("class", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
