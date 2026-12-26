package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class ReactBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = ReactBraceListener.Companion
    override val sampleFileName = "Sample.jsx"
    override val expectedLanguages = setOf("react", "jsx", "tsx", "javascript", "typescript")
    override val pairChecks = listOf(
        PairCheck("title", 2, "{", "}"),
        PairCheck("summary", 2, "{", "}"),
        PairCheck("count: \${values.length}", 4, "`", "`"),
        PairCheck("\"card\"", 2, "\"", "\""),
        PairCheck("'single'", 2, "'", "'"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("import", 1),
    )

    override val extraCategories = setOf("angle_brackets")

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
