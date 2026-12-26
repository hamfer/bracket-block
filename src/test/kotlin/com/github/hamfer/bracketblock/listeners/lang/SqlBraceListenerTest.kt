package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class SqlBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = SqlBraceListener.Companion
    override val sampleFileName = "Sample.sql"
    override val expectedLanguages = setOf("sql")
    override val pairChecks = listOf(
        PairCheck("80", 1, "(", ")"),
        PairCheck("(1 + 2)", 2, "(", ")"),
        PairCheck("[square_brackets]", 2, "[", "]"),
        PairCheck("{curly_braces}", 2, "{", "}"),
        PairCheck("`backtick`", 2, "`", "`"),
        PairCheck("'single quoted'", 2, "'", "'"),
        PairCheck("\"double quoted\"", 2, "\"", "\""),
    )
    override val outsideChecks = listOf(
        OutsideCheck("CREATE", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()
}
