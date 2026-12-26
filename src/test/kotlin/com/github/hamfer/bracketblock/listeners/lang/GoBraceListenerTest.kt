package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class GoBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = GoBraceListener.Companion
    override val sampleFileName = "Sample.go"
    override val expectedLanguages = setOf("go")
    override val pairChecks = listOf(
        PairCheck("values []int", 2, "(", ")"),
        PairCheck("values := []int", 11, "[", "]"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("Go raw strings", 2, "`", "`"),
        PairCheck("\"fmt\"", 2, "\"", "\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("package", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
