package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class HtmlBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = HtmlBraceListener.Companion
    override val sampleFileName = "Sample.html"
    override val expectedLanguages = setOf("html", "xhtml")
    override val extraCategories = setOf("xml_body", "angle_brackets")
    override val pairChecks = listOf(
        PairCheck("Nested HTML elements", 2, "<h1>", "</h1>"),
        PairCheck("Text inside a tag body", 2, "<p>", "</p>"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("doctype", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
