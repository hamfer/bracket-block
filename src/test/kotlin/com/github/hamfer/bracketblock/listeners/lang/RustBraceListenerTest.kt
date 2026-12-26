package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class RustBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = RustBraceListener.Companion
    override val sampleFileName = "Sample.rs"
    override val expectedLanguages = setOf("rust")
    override val pairChecks = listOf(
        PairCheck("values: &[T]", 2, "(", ")"),
        PairCheck("T: Default", 1, "<", ">"),
        PairCheck("|v| T::default", 2, "(", ")"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"`backtick`\"", 3, "\"", "\""),
        PairCheck("raw multiline text", 2, "r##\"\"\"", "\"\"\"##"),
    )
    override val extraCategories = setOf("angle_brackets", "pipes")
    override val outsideChecks = listOf(
        OutsideCheck("fn", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
