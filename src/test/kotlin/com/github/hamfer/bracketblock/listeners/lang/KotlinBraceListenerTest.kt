package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class KotlinBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = KotlinBraceListener.Companion
    override val sampleFileName = "Sample.kt"
    override val expectedLanguages = setOf("kotlin")
    override val pairChecks = listOf(
        PairCheck("numbers[0]", 8, "[", "]"),
        PairCheck("Map<String, Int>", 4, "<", ">"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"hello\"", 2, "\"", "\""),
        PairCheck("\"greeting = \$greeting", 2, "\"", "\""),
        PairCheck("first line", 2, "\"\"\"", "\"\"\""),
        PairCheck("`backtick`", 2, "`", "`"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("package", 1),
    )

    override val extraCategories = setOf("angle_brackets")

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
