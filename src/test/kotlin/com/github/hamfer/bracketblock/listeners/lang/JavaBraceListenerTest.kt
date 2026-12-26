package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class JavaBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = JavaBraceListener.Companion
    override val sampleFileName = "Sample.java"
    override val expectedLanguages = setOf("java")
    override val pairChecks = listOf(
        PairCheck("K key", 1, "(", ")"),
        PairCheck("numbers[0]", 8, "[", "]"),
        PairCheck("total += value", 1, "{", "}"),
        PairCheck("Map<K, V> pair", 5, "<", ">"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"hello\"", 2, "\"", "\""),
        PairCheck("first line", 2, "\"\"\"", "\"\"\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("package", 1),
    )

    override val extraCategories = setOf("angle_brackets")

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
