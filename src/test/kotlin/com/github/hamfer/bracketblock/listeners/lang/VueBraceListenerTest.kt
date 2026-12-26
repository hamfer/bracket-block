package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class VueBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = VueBraceListener.Companion
    override val sampleFileName = "Sample.vue"
    override val expectedLanguages = setOf("vue", "vuejs", "vue.js")
    override val extraCategories = setOf("xml_body", "angle_brackets")
    override val pairChecks = listOf(
        PairCheck("Vue template with", 2, "<h1>", "</h1>"),
        PairCheck("{{ item }}", 2, "<li v-for=\"item in items\" :key=\"item\">", "</li>"),
        PairCheck("\"card\"", 2, "\"", "\""),
        PairCheck("'single'", 2, "'", "'"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("doctype", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
