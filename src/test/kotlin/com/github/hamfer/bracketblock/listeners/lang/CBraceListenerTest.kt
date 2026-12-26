package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class CBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = CBraceListener.Companion
    override val sampleFileName = "Sample.c"
    override val expectedLanguages = setOf("c", "objectivec", "objective-c")
    override val pairChecks = listOf(
        PairCheck("int values", 2, "(", ")"),
        PairCheck("values[i]", 7, "[", "]"),
        PairCheck("total += values[i]", 2, "{", "}"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"nested C blocks\"", 2, "\"", "\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("static", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
