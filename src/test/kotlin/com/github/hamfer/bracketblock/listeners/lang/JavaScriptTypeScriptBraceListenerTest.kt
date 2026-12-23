package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.BraceListenerMeta

class JavaScriptTypeScriptBraceListenerTest : LanguageListenerTestBase() {
    override val meta: BraceListenerMeta = JavaScriptTypeScriptBraceListener.Companion
    override val sampleFileName = "Sample.ts"
    override val expectedLanguages = setOf("javascript", "typescript", "ecmascript", "jsx", "tsx")
    override val pairChecks = listOf(
        PairCheck("Pair<K, V>", 5, "<", ">"),
        PairCheck("Pair<string, number>", 6, "<", ">"),
        PairCheck("1, 2, 3", 1, "[", "]"),
        PairCheck("'one'", 2, "'", "'"),
        PairCheck("\"double quoted\"", 2, "\"", "\""),
        PairCheck("pair.value", 2, "`", "`"),
        PairCheck("values", 2, "(", ")"),
    )
    override val outsideChecks = listOf(
        OutsideCheck("interface", 1),
    )

    override val extraCategories = setOf("angle_brackets")

    fun testPositiveResolvesSamplePairsAndOffsets() = verifyPositive()
    fun testNegativeLeavesOutsideWordUnhighlighted() = verifyNegative()

    fun testArithmeticAngleComparisonIsNotHighlighted() {
        val text = "const ok = 1 < 2 && 2 > 1;"
        myFixture.configureByText("AngleArithmetic.ts", text)
        val listener = BraceListenerFactory.createListener(myFixture.editor, myFixture.file)
        assertNull(
            "arithmetic < > comparison must not be highlighted as an angle bracket pair",
            listener.findClosestBracePair(text.indexOf('<'))
        )
        assertNull(
            "arithmetic < > comparison must not be highlighted from the right side either",
            listener.findClosestBracePair(text.indexOf('>'))
        )
    }
}
