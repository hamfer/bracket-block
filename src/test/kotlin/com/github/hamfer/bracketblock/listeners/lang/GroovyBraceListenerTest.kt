package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class GroovyBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = GroovyBraceListener.Companion
    override val sampleFileName = "Sample.groovy"
    override val expectedLanguages = setOf("groovy", "Groovy")
    override val pairChecks = listOf(
        PairCheck("(1 + 2)", 2, "(", ")"),
        PairCheck("[1, 2, 3]", 2, "[", "]"),
        PairCheck("'single'", 2, "'", "'"),
        PairCheck("\"double\"", 2, "\"", "\""),
        PairCheck("triple double", 2, "\"\"\"", "\"\"\""),
        PairCheck("value ->", 2, "{", "}"),
    )
    override val extraCategories = setOf("angle_brackets")
    override val outsideChecks = listOf(
        OutsideCheck("class", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
