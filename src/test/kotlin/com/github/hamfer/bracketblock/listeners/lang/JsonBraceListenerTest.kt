package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class JsonBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = JsonBraceListener.Companion
    override val sampleFileName = "Sample.json"
    override val expectedLanguages = setOf("json")
    override val outsideSnippet = "outside json word"
    override val pairChecks = listOf(
        PairCheck("\"Bracket Block\"", 3, "\"", "\""),
        PairCheck("{ \"id\": 1, \"label\": \"first\" }", 2, "{", "}"),
        PairCheck("\"first\"", 2, "\"", "\""),
        PairCheck("value", 1, "\"", "\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("outside", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
