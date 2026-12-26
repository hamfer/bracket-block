package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class PhpBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = PhpBraceListener.Companion
    override val sampleFileName = "Sample.php"
    override val expectedLanguages = setOf("php")
    override val pairChecks = listOf(
        PairCheck("(1 + 2)", 2, "(", ")"),
        PairCheck("[1, 2, 3]", 2, "[", "]"),
        PairCheck("'single'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("echo backtick", 2, "`", "`"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("function", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
