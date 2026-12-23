package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class CppBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = CppBraceListener.Companion
    override val sampleFileName = "Sample.cpp"
    override val expectedLanguages = setOf("cpp", "c++", "c++17", "c++20")
    override val pairChecks = listOf(
        PairCheck("fallback", 2, "(", ")"),
        PairCheck("typename T", 9, "<", ">"),
        PairCheck("Ada", 1, "\"", "\""),
        PairCheck("Linus", 1, "\"", "\""),
    )
    override val extraCategories = setOf("angle_brackets")
    override val outsideChecks = listOf(
        OutsideCheck("template", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
