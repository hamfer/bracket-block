package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightGeometryCalculator
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** XML body highlights: when brace exclusion is off the whole tag pair is included. */
class XmlBodyHighlightRangeTests : BasePlatformTestCase() {

    private fun assertRange(name: String, text: String, word: String, expected: IntRange) {
        myFixture.configureByText(name, text)
        val editor = myFixture.editor
        val listener = BraceListenerFactory.createListener(editor, myFixture.file)
        val pair = listener.findClosestBracePair(text.indexOf(word) + 1)
        assertNotNull("$name should resolve a pair for '$word'", pair)
        assertEquals("$name pair category", "xml_body", pair!!.categoryId)
        val start = pair.leftBrace.offset
        val end = pair.rightBrace.offset
        val expectedEnd = expected.last + 1
        assertEquals("$name highlight start covers the opening tag", expected.first, start)
        assertEquals("$name highlight end covers the closing tag", expectedEnd, end)


        val state = PluginSettings.getInstance().state
        val previous = state.excludeBracesFromHighlight
        try {
            state.excludeBracesFromHighlight = false
            val lines = HighlightGeometryCalculator.calculate(editor, pair, state)
            assertEquals("$name explode=false paints one line", 1, lines.size)
            val leftX = editor.visualPositionToXY(editor.offsetToVisualPosition(expected.first)).x
            val rightX = editor.visualPositionToXY(editor.offsetToVisualPosition(expected.last + 1)).x
            assertEquals("$name exclude=false left x", leftX, lines[0].leftX)
            assertEquals("$name exclude=false right x", rightX, lines[0].rightX)

            state.excludeBracesFromHighlight = true
            val trimmed = HighlightGeometryCalculator.calculate(editor, pair, state)
            assertEquals("$name exclude=true paints one line", 1, trimmed.size)
            val bodyStart = text.indexOf(">", expected.first) + 1
            val bodyEnd = text.lastIndexOf("<", expected.last)
            val bodyLeftX = editor.visualPositionToXY(editor.offsetToVisualPosition(bodyStart)).x
            val bodyRightX = editor.visualPositionToXY(editor.offsetToVisualPosition(bodyEnd)).x
            assertEquals("$name exclude=true left x starts after '>'", bodyLeftX, trimmed[0].leftX)
            assertEquals("$name exclude=true right x stops before '<'", bodyRightX, trimmed[0].rightX)
        } finally {
            state.excludeBracesFromHighlight = previous
        }
    }

    fun testXmlBodyIncludesTagsWhenExclusionDisabled() {
        val text = "<root><title>Body text</title></root>"
        assertRange("probe.xml", text, "Body", text.indexOf("<title>") until text.indexOf("</title>") + "</title>".length)
    }

    fun testHtmlBodyIncludesTagsWhenExclusionDisabled() {
        val text = "<html><body><p>Paragraph text</p></body></html>"
        assertRange("probe.html", text, "Paragraph", text.indexOf("<p>") until text.indexOf("</p>") + "</p>".length)
    }

}
