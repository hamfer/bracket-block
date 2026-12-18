package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class SiblingBraceMatchingTests : BasePlatformTestCase() {

    fun testChoosesInnermostMatchingBracePair() {
        val text = "fun example() {\n    val value = call(argument)\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val highlighter = BracketBlockHighlighter(myFixture.editor)

        val pair = highlighter.findClosetBracePair(text.indexOf("argument"))

        assertNotNull("Expected a brace pair", pair)
        assertEquals("(", pair!!.leftBrace.text)
        assertEquals(text.indexOf("(", text.indexOf("call")), pair.leftBrace.offset)
    }

    fun testSiblingBraceMatchingTryFinally() {
        // Test case for sibling braces (try-finally)
        val text = "try {\n    body\n} finally {\n    body2\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Text structure:
        // Line 0: "try {"  - '{' at offset 4
        // Line 1: "    body"
        // Line 2: "} finally {"  - '}' at offset 15, '{' at offset 25
        // Line 3: "    body2"
        // Line 4: "}"  - '}' at offset 43

        // Test 1: Cursor inside try block (line 1) - should match try block braces
        val tryBodyStart = text.indexOf("body")
        var pair = block.findClosetBracePair(tryBodyStart)
        assertNotNull("Expected brace pair for try block", pair)
        assertEquals("try block left", text.indexOf("{"), pair!!.leftBrace.offset)  // '{' at 4
        // rightBrace.offset is exclusive (position after '}'), so it's indexOf("}") + 1
        assertEquals("try block right", text.indexOf("} finally {") + 1, pair!!.rightBrace.offset)  // '}' at 15, exclusive end at 16

        // Test 2: Cursor on line 2 (the "} finally {" line) - position is BETWEEN try block and finally block
        // No single brace pair contains this position (it's after try '}' and before finally '{')
        // Correct behavior: return null since caret is not inside any brace pair
        val finallyLineStart = text.indexOf("} finally {")
        val testOffsetOnFinallyLine = finallyLineStart + 1 // Position after '}'
        pair = block.findClosetBracePair(testOffsetOnFinallyLine)
        assertNull("No brace pair contains caret between sibling blocks", pair)

        // Test 3: Cursor inside finally block (line 3) - should match finally block braces
        val finallyBodyStart = text.indexOf("body2")
        pair = block.findClosetBracePair(finallyBodyStart)
        assertNotNull("Expected brace pair for finally block", pair)
        val finallyOpenBracePos = text.indexOf("finally {") + "finally ".length  // '{' at 25
        assertEquals("finally block left", finallyOpenBracePos, pair!!.leftBrace.offset)
        assertEquals("finally block right", text.lastIndexOf("}") + 1, pair!!.rightBrace.offset)  // '}' at 43, exclusive end at 44
    }

    fun testSiblingBraceMatchingIfElse() {
        // Test case for sibling braces (if-else)
        val text = "if (cond) {\n    body\n} else {\n    body2\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Text structure:
        // Line 0: "if (cond) {"  - '{' at offset 10
        // Line 1: "    body"
        // Line 2: "} else {"  - '}' at offset 20, '{' at offset 28
        // Line 3: "    body2"
        // Line 4: "}"  - '}' at offset 45

        // Test 1: Cursor inside if block (line 1) - should match if block braces
        val ifBodyStart = text.indexOf("body")
        var pair = block.findClosetBracePair(ifBodyStart)
        assertNotNull("Expected brace pair for if block", pair)
        assertEquals("if block left", text.indexOf("{"), pair!!.leftBrace.offset)  // '{' at 10
        assertEquals("if block right", text.indexOf("} else {") + 1, pair!!.rightBrace.offset)  // '}' at 20, exclusive end at 21

        // Test 2: Cursor on line 2 (the "} else {" line) - between if and else braces
        val elseLineStart = text.indexOf("} else {")
        val testOffsetOnElseLine = elseLineStart + 1 // Position after '}'
        pair = block.findClosetBracePair(testOffsetOnElseLine)
        // At this position, it's between two brace pairs - may not find a containing pair

        // Test 3: Cursor inside else block (line 3) - should match else block braces
        val elseBodyStart = text.indexOf("body2")
        pair = block.findClosetBracePair(elseBodyStart)
        assertNotNull("Expected brace pair for else block", pair)
        val elseOpenBracePos = text.indexOf("else {") + "else ".length  // '{' at 28
        assertEquals("else block left", elseOpenBracePos, pair!!.leftBrace.offset)
        assertEquals("else block right", text.lastIndexOf("}") + 1, pair!!.rightBrace.offset)  // '}' at 45, exclusive end at 46
    }
}