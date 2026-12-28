package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class PythonBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = PythonBraceListener.Companion
    override val sampleFileName = "Sample.py"
    override val expectedLanguages = setOf("python")
    override val pairChecks = listOf(
        PairCheck("(1 + 2)", 2, "(", ")"),
        PairCheck("{\"key\"", 1, "{", "}"),
        PairCheck("'single'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("triple quoted", 2, "\"\"\"", "\"\"\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("from", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
