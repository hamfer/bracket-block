package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class XmlBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = XmlBraceListener.Companion
    override val sampleFileName = "Sample.xml"
    override val expectedLanguages = setOf("xml")
    override val extraCategories = setOf("xml_body", "angle_brackets")
    override val pairChecks = listOf(
        PairCheck("XML Body element", 2, "<title>", "</title>"),
        PairCheck("Sample Author", 2, "<author>", "</author>"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("xml", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
