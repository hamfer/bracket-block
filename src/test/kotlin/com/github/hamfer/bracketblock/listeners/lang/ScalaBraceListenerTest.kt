package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class ScalaBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = ScalaBraceListener.Companion
    override val sampleFileName = "Sample.scala"
    override val expectedLanguages = setOf("scala")
    override val pairChecks = listOf(
        PairCheck("name: String", 2, "(", ")"),
        PairCheck("(0)", 1, "(", ")"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("This Scala string", 2, "\"\"\"", "\"\"\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("object", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
