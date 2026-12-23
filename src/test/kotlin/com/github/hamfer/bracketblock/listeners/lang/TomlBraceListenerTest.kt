package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class TomlBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = TomlBraceListener.Companion
    override val sampleFileName = "Sample.toml"
    override val expectedLanguages = setOf("toml")
    override val pairChecks = listOf(
        PairCheck("(value)", 2, "\"", "\""),
        PairCheck("[project]", 2, "[", "]"),
        PairCheck("key =", 2, "{", "}"),
        PairCheck("multiline triple", 2, "\"\"\"", "\"\"\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("title", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
