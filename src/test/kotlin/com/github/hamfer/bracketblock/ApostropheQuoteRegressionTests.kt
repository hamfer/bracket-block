package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Regression tests: a stray apostrophe must never pair with another one on a different line.
 * Regular quoted literals (and char literals) cannot span lines, so an unmatched quote is
 * skipped instead of swallowing the caret's real block.
 */
class ApostropheQuoteRegressionTests : BasePlatformTestCase() {

    fun testApostrophesInCommentsOnSeparateLinesDoNotFormAString() {
        val text = """
            fun main() {
                // it's a first comment
                val a = 1
                body
                // don't do this either
            }
        """.trimIndent()
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val caret = text.indexOf("body")
        val pair = block.findClosetBracePair(caret)

        assertNotNull("Expected the function's curly block", pair)
        assertEquals("{", pair!!.leftBrace.text)
        assertEquals("}", pair.rightBrace.text)
        assertEquals("block should start at the opening brace", text.indexOf('{'), pair.leftBrace.offset)
        assertEquals("block should end at the closing brace", text.lastIndexOf('}') + 1, pair.rightBrace.offset)
    }

    fun testUnterminatedSingleQuoteScanStopsAtLineBreak() {
        val text = "// it's\nval a = 1\n// don't\n"
        val result = BraceMatchingUtilAdapter.findStringTokenAtOffset(
            text, StdFileTypes.JAVA, text.indexOf("val a")
        )
        assertNull("Apostrophes on separate lines must not pair into a string", result)
    }

    fun testRealStringStillMatchesOnOneLine() {
        val text = "val a = \"first\"\nval b = 2\n"
        val result = BraceMatchingUtilAdapter.findStringTokenAtOffset(
            text, StdFileTypes.JAVA, text.indexOf("first")
        )
        assertNotNull("A normal single-line string should still be found", result)
        assertEquals('"', result!!.first)
        assertEquals(text.indexOf('"'), result.second.first)
        assertEquals(text.indexOf('"', text.indexOf('"') + 1) + 1, result.second.last + 1)
    }
}
