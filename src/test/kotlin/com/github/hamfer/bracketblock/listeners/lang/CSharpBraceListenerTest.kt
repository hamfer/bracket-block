package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class CSharpBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = CSharpBraceListener.Companion
    override val sampleFileName = "Sample.cs"
    override val expectedLanguages = setOf("csharp", "c#")
    override val pairChecks = listOf(
        PairCheck("1, 2, 3", 1, "{", "}"),
        PairCheck("new List<int>", 10, "<", ">"),
        PairCheck("'A'", 2, "'", "'"),
        PairCheck("\"nested C# scopes\"", 2, "\"", "\""),
        PairCheck("A multiline raw string", 2, "\"\"\"", "\"\"\""),
    )
    override val extraCategories = setOf("angle_brackets")
    override val outsideChecks = listOf(
        OutsideCheck("using", 1),
    )

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()

    fun testGenericAngleBracketsResolveOnSample() {
        val text = javaClass.getResourceAsStream("/sample/$sampleFileName")!!
            .bufferedReader().use { it.readText() }
        myFixture.configureByText(sampleFileName, text)
        val listener = BraceListenerFactory.createListener(myFixture.editor, myFixture.file)
        val lt = text.indexOf("new List<int>")
        val open = text.indexOf('<', lt)
        val close = text.indexOf('>', open)
        for (caret in listOf(open + 2, open + 3, close)) {
            val pair = listener.findClosestBracePair(caret)
            assertNotNull("List<int> should highlight at $caret", pair)
            assertEquals("<", pair!!.leftBrace.text)
            assertEquals(">", pair.rightBrace.text)
            assertEquals(open, pair.leftBrace.offset)
            assertEquals(close + 1, pair.rightBrace.offset)
        }
        val cmp = text.indexOf("1 < 2 && 2 > 1")
        val comparison = listener.findClosestBracePair(cmp + 2)
        assertTrue(
            "comparison operators must not become an angle pair",
            comparison == null || comparison.leftBrace.text != "<"
        )
    }
}
