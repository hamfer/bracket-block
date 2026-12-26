package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class VueScriptBodyTests : BasePlatformTestCase() {
    private val text = "<template>\n  <div>Body</div>\n</template>\n<script setup lang=\"ts\">\nconst props = defineProps<Props>();\nconst n = (1 + 2);\nrun([1, 2]);\n</script>\n<style>\n.card { color: red; }\n</style>"

    private fun pairAt(word: String, shift: Int = 1) =
        BraceListenerFactory.createListener(myFixture.editor, myFixture.file)
            .findClosestBracePair(text.indexOf(word) + shift)

    private fun setup() {
        myFixture.configureByText("probe.vue", text)
        assertEquals("Vue", myFixture.file.language.id)
        assertTrue(BraceListenerFactory.createListener(myFixture.editor, myFixture.file) is
            com.github.hamfer.bracketblock.listeners.lang.VueBraceListener)
    }

    fun testScriptBodyBracesHighlighted() {
        setup()
        val paren = pairAt("(1 + 2)")!!
        assertEquals("(", paren.leftBrace.text)
        assertEquals(")", paren.rightBrace.text)
        val call = pairAt("(1 + 2)")!!
        assertEquals("parentheses", call.categoryId)
        val square = pairAt("[1, 2]")!!
        assertEquals("[", square.leftBrace.text)
        assertEquals("]", square.rightBrace.text)
        assertEquals("square_brackets", square.categoryId)
        val curly = pairAt("{ color")!!
        assertEquals("{", curly.leftBrace.text)
        assertEquals("}", curly.rightBrace.text)
        assertEquals("curly_braces", curly.categoryId)
    }

    fun testTypeArgumentAngleBracketsHighlighted() {
        setup()
        val pair = pairAt("defineProps<Props>", 12)
        assertNotNull("defineProps<Props> should resolve an angle pair", pair)
        assertEquals("<", pair!!.leftBrace.text)
        assertEquals(">", pair.rightBrace.text)
        assertEquals("angle_brackets", pair.categoryId)
    }

    fun testScriptBlockTagsAreXmlBody() {
        setup()
        val pair = pairAt("const n", 0)
        assertNotNull(pair)
        assertEquals("xml_body", pair!!.categoryId)
        assertEquals("<script setup lang=\"ts\">", pair.leftBrace.text)
        assertEquals("</script>", pair.rightBrace.text)
    }
}
