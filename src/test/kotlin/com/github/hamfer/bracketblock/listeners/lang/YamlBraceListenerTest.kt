package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class YamlBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = YamlBraceListener.Companion
    override val sampleFileName = "Sample.yaml"
    override val expectedLanguages = setOf("yaml", "yml")
    override val pairChecks = listOf(
        PairCheck("[plugin, editor]", 2, "[", "]"),
        PairCheck("(value)", 2, "\"", "\""),
        PairCheck("key: value", 2, "{", "}"),
        PairCheck("'single'", 2, "'", "'"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("app", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
