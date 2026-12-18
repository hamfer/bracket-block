package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.psi.tree.IElementType
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.junit.Assert.*

/**
 * Tests for BraceMatchingUtilAdapter - the core brace matching logic.
 * Tests findLeftLParen and findRightRParen with various scenarios.
 */
class BraceMatchingUtilAdapterTests : BasePlatformTestCase() {

    private var lBraceType: IElementType? = null
    private var rBraceType: IElementType? = null

    private fun getBraceTokenTypes(text: String): Pair<IElementType, IElementType> {
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        var leftType: IElementType? = null
        var rightType: IElementType? = null

        for (i in 0..text.length) {
            val iterator = highlighter.createIterator(i)
            if (!iterator.atEnd()) {
                val tokenType = iterator.tokenType
                val tokenName = tokenType.toString()
                if (tokenName == "LBRACE" && leftType == null) {
                    leftType = tokenType
                } else if (tokenName == "RBRACE" && rightType == null) {
                    rightType = tokenType
                }
            }
            iterator.advance()
        }

        // If only one type found, create a dummy for the other (for unmatched brace tests)
        if (leftType == null) {
            leftType = IElementType("LBRACE", null)
        }
        if (rightType == null) {
            rightType = IElementType("RBRACE", null)
        }

        return Pair(leftType!!, rightType!!)
    }

    fun testFindLeftLParen_SimpleBracePair() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside body (after '{ ')
        val iterator = highlighter.createIterator(text.indexOf("body"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening brace at offset 0", text.indexOf("{"), result)
    }

    fun testFindRightRParen_SimpleBracePair() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside body (after '{ ')
        val iterator = highlighter.createIterator(text.indexOf("body"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Right brace at offset 7, exclusive end = 8
        assertEquals("Should find closing brace at offset 8", text.indexOf("}") + 1, result)
    }

    fun testFindLeftLParen_NestedBraces() {
        val text = "{ outer { inner } }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside inner block
        val iterator = highlighter.createIterator(text.indexOf("inner"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the inner opening brace at offset 7
        assertEquals("Should find inner opening brace", text.indexOf("{ inner"), result)
    }

    fun testFindRightRParen_NestedBraces() {
        val text = "{ outer { inner } }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside inner block
        val iterator = highlighter.createIterator(text.indexOf("inner"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the inner closing brace at offset 14, exclusive end = 15
        assertEquals("Should find inner closing brace", text.indexOf("} }") + 1, result)
    }

    fun testFindLeftLParen_CursorAtOpeningBrace_BlockCaret() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Block caret at opening brace position
        val iterator = highlighter.createIterator(text.indexOf("{"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, true // isBlockCaret = true
        )
        // Should find the opening brace
        assertEquals("Should find opening brace for block caret", text.indexOf("{"), result)
    }

    fun testFindLeftLParen_CursorAtOpeningBrace_NotBlockCaret() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Normal caret at opening brace position - should skip it
        val iterator = highlighter.createIterator(text.indexOf("{"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false // isBlockCaret = false
        )
        // Should NOT find this brace (skipped because cursor is at it)
        assertEquals("Should NOT find brace at cursor position for non-block caret", -1, result)
    }

    fun testFindRightRParen_CursorAtClosingBrace_BlockCaret() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Block caret at closing brace position
        val iterator = highlighter.createIterator(text.indexOf("}"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, true // isBlockCaret = true
        )
        // Should find the closing brace
        assertEquals("Should find closing brace for block caret", text.indexOf("}") + 1, result)
    }

    fun testFindRightRParen_CursorAtClosingBrace_NotBlockCaret() {
        val text = "{ body }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Normal caret at closing brace position - should include it
        val iterator = highlighter.createIterator(text.indexOf("}"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false // isBlockCaret = false
        )
        // Should include this closing brace
        assertEquals("Should include closing brace at cursor position", text.indexOf("}") + 1, result)
    }

    fun testFindLeftLParen_CursorAfterClosingBrace() {
        val text = "{ } body"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor after the closing brace of empty block
        val iterator = highlighter.createIterator(text.indexOf("}") + 1)
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the opening brace of the empty block
        assertEquals("Should find opening brace of previous block", text.indexOf("{"), result)
    }

    fun testFindRightRParen_CursorBeforeOpeningBrace() {
        val text = "body { }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor before the opening brace
        val iterator = highlighter.createIterator(text.indexOf("{"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the closing brace of the following block
        assertEquals("Should find closing brace of next block", text.indexOf("}") + 1, result)
    }

    fun testFindLeftLParen_MultipleNestedLevels() {
        val text = "{ a { b { c } } }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside deepest level
        val iterator = highlighter.createIterator(text.indexOf("c"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the innermost opening brace
        assertEquals("Should find innermost opening brace", text.indexOf("{ c"), result)
    }

    fun testFindRightRParen_MultipleNestedLevels() {
        val text = "{ a { b { c } } }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside deepest level
        val iterator = highlighter.createIterator(text.indexOf("c"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the innermost closing brace
        assertEquals("Should find innermost closing brace", text.indexOf("} } }") + 1, result)
    }

    fun testFindLeftLParen_UnmatchedBrace() {
        val text = "{ body"  // missing closing brace
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("body"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should still find the opening brace
        assertEquals("Should find opening brace even if unmatched", text.indexOf("{"), result)
    }

    fun testFindRightRParen_UnmatchedBrace() {
        val text = "body }"  // missing opening brace
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("body"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the closing brace
        assertEquals("Should find closing brace even if unmatched", text.indexOf("}") + 1, result)
    }

    fun testFindLeftLParen_EmptyDocument() {
        val text = ""
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // We can't get brace token types from empty document, so use placeholder
        val lBrace = IElementType("LBRACE", null)
        val rBrace = IElementType("RBRACE", null)
        val iterator = highlighter.createIterator(0)
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should return -1 for empty document", -1, result)
    }

    fun testFindRightRParen_EmptyDocument() {
        val text = ""
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val lBrace = IElementType("LBRACE", null)
        val rBrace = IElementType("RBRACE", null)
        val iterator = highlighter.createIterator(0)
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should return -1 for empty document", -1, result)
    }

    fun testFindStringTokenAtOffset_DoubleQuotedString() {
        val text = "\"hello\""
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val fileType = myFixture.file?.fileType ?: StdFileTypes.JAVA

        // Position inside string
        val offset = text.indexOf("h")
        val result = BraceMatchingUtilAdapter.findStringTokenAtOffset(text, fileType, offset)

        assertNotNull("Should find double-quoted string", result)
        assertEquals("quote char should be '\"'", '"', result!!.first)
        assertEquals("start offset", 0, result.second.start)
        assertEquals("end offset", 7, result.second.endInclusive + 1)
    }

    fun testFindStringTokenAtOffset_SingleQuotedString() {
        val text = "'hello'"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val fileType = myFixture.file?.fileType ?: StdFileTypes.JAVA

        val offset = text.indexOf("h")
        val result = BraceMatchingUtilAdapter.findStringTokenAtOffset(text, fileType, offset)

        assertNotNull("Should find single-quoted string", result)
        assertEquals("quote char should be '''", '\'', result!!.first)
        assertEquals("start offset", 0, result.second.start)
        assertEquals("end offset", 7, result.second.endInclusive + 1)
    }

    fun testFindStringTokenAtOffset_NonStringPosition() {
        val text = "{ }"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val fileType = myFixture.file?.fileType ?: StdFileTypes.JAVA

        val offset = text.indexOf("{")
        val result = BraceMatchingUtilAdapter.findStringTokenAtOffset(text, fileType, offset)

        assertNull("Should NOT find string at brace position", result)
    }

    fun testFindLeftLParen_AdjacentBlocks() {
        val text = "{ }{ }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor in second block - after the space following first block
        // text: { } { } - indices: 0={, 1=}, 2=space, 3={, 4=}, 5=space
        // Second opening brace is at index 3
        val secondOpenBraceIndex = text.indexOf("{", text.indexOf("}") + 1)
        val iterator = highlighter.createIterator(secondOpenBraceIndex + 1) // cursor after second {
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the second opening brace at index 3
        assertEquals("Should find second block opening brace", secondOpenBraceIndex, result)
    }

    fun testFindLeftLParen_BlockCaretAtOpeningBraceSkipsCorrectly() {
        val text = "{ }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Block caret at opening brace - should include it
        val iterator = highlighter.createIterator(text.indexOf("{"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, true
        )
        assertEquals("Block caret at opening brace should find it", text.indexOf("{"), result)

        // Normal caret at opening brace - should skip it
        val iterator2 = highlighter.createIterator(text.indexOf("{"))
        val result2 = BraceMatchingUtilAdapter.findLeftLParen(
            iterator2, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Normal caret at opening brace should skip it", -1, result2)
    }

    fun testFindRightRParen_BlockCaretAtClosingBraceSkipsCorrectly() {
        val text = "{ }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Block caret at closing brace - DOES find it (returns exclusive end)
        // This is the actual behavior: when stack is empty and it's the matching rparenTokenType, it returns start+1
        val iterator = highlighter.createIterator(text.indexOf("}"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, true
        )
        // Block caret at closing brace finds it (returns exclusive end offset)
        assertEquals("Block caret at closing brace finds it", text.indexOf("}") + 1, result)

        // Normal caret at closing brace - should include it
        val iterator2 = highlighter.createIterator(text.indexOf("}"))
        val result2 = BraceMatchingUtilAdapter.findRightRParen(
            iterator2, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Normal caret at closing brace should include it", text.indexOf("}") + 1, result2)
    }

    // ==================== MULTILINE TESTS ====================

    fun testFindLeftLParen_MultilineBlock() {
        val text = "{\n    line1\n    line2\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor on line 2 (inside block)
        val iterator = highlighter.createIterator(text.indexOf("line2"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening brace at start of multiline block", text.indexOf("{"), result)
    }

    fun testFindRightRParen_MultilineBlock() {
        val text = "{\n    line1\n    line2\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor on line 1 (inside block)
        val iterator = highlighter.createIterator(text.indexOf("line1"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Closing brace at end, exclusive end
        assertEquals("Should find closing brace at end of multiline block", text.lastIndexOf("}") + 1, result)
    }

    fun testFindLeftLParen_MultilineNestedBlocks() {
        val text = "{\n    outer\n    {\n        inner\n    }\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside inner block
        val iterator = highlighter.createIterator(text.indexOf("inner"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the inner opening brace (second {)
        val innerOpenIndex = text.indexOf("{", text.indexOf("{") + 1)
        assertEquals("Should find inner opening brace in multiline", innerOpenIndex, result)
    }

    fun testFindRightRParen_MultilineNestedBlocks() {
        val text = "{\n    outer\n    {\n        inner\n    }\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside inner block
        val iterator = highlighter.createIterator(text.indexOf("inner"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the inner closing brace (first })
        val innerCloseIndex = text.indexOf("}")
        assertEquals("Should find inner closing brace in multiline", innerCloseIndex + 1, result)
    }

    fun testFindLeftLParen_MultilineWithIndentation() {
        val text = "class Test {\n    void method() {\n        if (true) {\n            return;\n        }\n    }\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside the if block
        val iterator = highlighter.createIterator(text.indexOf("return"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the if block opening brace (third {)
        val firstBrace = text.indexOf("{")
        val secondBrace = text.indexOf("{", firstBrace + 1)
        val thirdBrace = text.indexOf("{", secondBrace + 1)
        assertEquals("Should find if block opening brace", thirdBrace, result)
    }

    fun testFindRightRParen_MultilineWithIndentation() {
        val text = "class Test {\n    void method() {\n        if (true) {\n            return;\n        }\n    }\n}"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor inside the if block
        val iterator = highlighter.createIterator(text.indexOf("return"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Should find the if block closing brace (first })
        val firstClose = text.indexOf("}")
        assertEquals("Should find if block closing brace", firstClose + 1, result)
    }

    fun testFindLeftLParen_MultilineCursorAfterClosingBrace() {
        val text = "{\n}\nbody"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Cursor after closing brace on new line
        val iterator = highlighter.createIterator(text.indexOf("body"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening brace of previous multiline block", text.indexOf("{"), result)
    }

    // ==================== MULTIPLE BRACE TYPE TESTS ====================

    private fun getParenTokenTypes(text: String): Pair<IElementType, IElementType> {
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        var leftType: IElementType? = null
        var rightType: IElementType? = null

        for (i in 0..text.length) {
            val iterator = highlighter.createIterator(i)
            if (!iterator.atEnd()) {
                val tokenType = iterator.tokenType
                val tokenName = tokenType.toString()
                if (tokenName == "LPARENTH" && leftType == null) {
                    leftType = tokenType
                } else if (tokenName == "RPARENTH" && rightType == null) {
                    rightType = tokenType
                }
            }
            iterator.advance()
        }

        if (leftType == null) leftType = IElementType("LPARENTH", null)
        if (rightType == null) rightType = IElementType("RPARENTH", null)

        return Pair(leftType!!, rightType!!)
    }

    private fun getBracketTokenTypes(text: String): Pair<IElementType, IElementType> {
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        var leftType: IElementType? = null
        var rightType: IElementType? = null

        for (i in 0..text.length) {
            val iterator = highlighter.createIterator(i)
            if (!iterator.atEnd()) {
                val tokenType = iterator.tokenType
                val tokenName = tokenType.toString()
                if (tokenName == "LBRACKET" && leftType == null) {
                    leftType = tokenType
                } else if (tokenName == "RBRACKET" && rightType == null) {
                    rightType = tokenType
                }
            }
            iterator.advance()
        }

        if (leftType == null) leftType = IElementType("LBRACKET", null)
        if (rightType == null) rightType = IElementType("RBRACKET", null)

        return Pair(leftType!!, rightType!!)
    }

    fun testFindLeftLParen_Parentheses() {
        val text = "(a + b)"
        val (lParen, rParen) = getParenTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("+"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening parenthesis", text.indexOf("("), result)
    }

    fun testFindRightRParen_Parentheses() {
        val text = "(a + b)"
        val (lParen, rParen) = getParenTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("+"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find closing parenthesis", text.indexOf(")") + 1, result)
    }

    fun testFindLeftLParen_NestedParentheses() {
        val text = "(a + (b * c))"
        val (lParen, rParen) = getParenTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("*"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        // Should find inner opening parenthesis
        val innerOpen = text.indexOf("(", text.indexOf("(") + 1)
        assertEquals("Should find inner opening parenthesis", innerOpen, result)
    }

    fun testFindRightRParen_NestedParentheses() {
        val text = "(a + (b * c))"
        val (lParen, rParen) = getParenTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("*"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        // Should find inner closing parenthesis
        val innerClose = text.indexOf(")")
        assertEquals("Should find inner closing parenthesis", innerClose + 1, result)
    }

    fun testFindLeftLParen_SquareBrackets() {
        val text = "array[index]"
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("index"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening bracket", text.indexOf("["), result)
    }

    fun testFindRightRParen_SquareBrackets() {
        val text = "array[index]"
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("index"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find closing bracket", text.indexOf("]") + 1, result)
    }

    fun testFindLeftLParen_NestedSquareBrackets() {
        val text = "matrix[row][col]"
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("col"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        // Should find second opening bracket
        val secondOpen = text.indexOf("[", text.indexOf("[") + 1)
        assertEquals("Should find second opening bracket", secondOpen, result)
    }

    fun testFindRightRParen_NestedSquareBrackets() {
        val text = "matrix[row][col]"
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        val iterator = highlighter.createIterator(text.indexOf("col"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        // Should find second closing bracket
        val secondClose = text.indexOf("]", text.indexOf("]") + 1)
        assertEquals("Should find second closing bracket", secondClose + 1, result)
    }

    fun testFindLeftLParen_MixedBraceTypes() {
        val text = "if (cond) { array[0]; }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        val (lParen, rParen) = getParenTokenTypes(text)
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Test brace matching for the block
        val iterator = highlighter.createIterator(text.indexOf("array"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find block opening brace", text.indexOf("{"), result)

        // Test parentheses matching for the condition
        val iterator2 = highlighter.createIterator(text.indexOf("cond"))
        val result2 = BraceMatchingUtilAdapter.findLeftLParen(
            iterator2, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening parenthesis", text.indexOf("("), result2)

        // Test bracket matching for array access
        val iterator3 = highlighter.createIterator(text.indexOf("0"))
        val result3 = BraceMatchingUtilAdapter.findLeftLParen(
            iterator3, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find opening bracket", text.indexOf("["), result3)
    }

    fun testFindRightRParen_MixedBraceTypes() {
        val text = "if (cond) { array[0]; }"
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        val (lParen, rParen) = getParenTokenTypes(text)
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Test brace matching for the block
        val iterator = highlighter.createIterator(text.indexOf("array"))
        val result = BraceMatchingUtilAdapter.findRightRParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find block closing brace", text.lastIndexOf("}") + 1, result)

        // Test parentheses matching for the condition
        val iterator2 = highlighter.createIterator(text.indexOf("cond"))
        val result2 = BraceMatchingUtilAdapter.findRightRParen(
            iterator2, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find closing parenthesis", text.indexOf(")") + 1, result2)

        // Test bracket matching for array access
        val iterator3 = highlighter.createIterator(text.indexOf("0"))
        val result3 = BraceMatchingUtilAdapter.findRightRParen(
            iterator3, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        assertEquals("Should find closing bracket", text.indexOf("]") + 1, result3)
    }

    fun testFindLeftLParen_ComplexMixedMultiline() {
        val text = """
        class Test {
            void method(int[] arr) {
                if (arr.length > 0) {
                    for (int i = 0; i < arr.length; i++) {
                        System.out.println(arr[i]);
                    }
                }
            }
        }
        """
        val (lBrace, rBrace) = getBraceTokenTypes(text)
        val (lParen, rParen) = getParenTokenTypes(text)
        val (lBracket, rBracket) = getBracketTokenTypes(text)
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val highlighter = (editor as EditorEx).highlighter

        // Inside the for loop block - should find for block opening brace
        val iterator = highlighter.createIterator(text.indexOf("System.out"))
        val result = BraceMatchingUtilAdapter.findLeftLParen(
            iterator, lBrace, rBrace, text, StdFileTypes.JAVA, false
        )
        // Find the for loop opening brace (after method and if braces)
        val firstBrace = text.indexOf("{")
        val secondBrace = text.indexOf("{", firstBrace + 1)
        val thirdBrace = text.indexOf("{", secondBrace + 1)
        val fourthBrace = text.indexOf("{", thirdBrace + 1)
        assertEquals("Should find for loop opening brace", fourthBrace, result)

        // Inside the if condition - should find if condition opening parenthesis
        val iterator2 = highlighter.createIterator(text.indexOf("arr.length"))
        val result2 = BraceMatchingUtilAdapter.findLeftLParen(
            iterator2, lParen, rParen, text, StdFileTypes.JAVA, false
        )
        // The if condition has parentheses around it
        val ifParenOpen = text.indexOf("(", text.indexOf("if"))
        assertEquals("Should find if condition opening parenthesis", ifParenOpen, result2)

        // Inside array access - should find array access opening bracket
        // The "i" in arr[i] is at offset 162 - find the "arr[i]" pattern
        val arrAccessStart = text.indexOf("arr[")
        val arrayAccessIIndex = arrAccessStart + 4 // Position of "i" in "arr[i]"
        val iterator3 = highlighter.createIterator(arrayAccessIIndex)
        val result3 = BraceMatchingUtilAdapter.findLeftLParen(
            iterator3, lBracket, rBracket, text, StdFileTypes.JAVA, false
        )
        val arrayBracketOpen = text.indexOf("[", text.indexOf("arr["))
        assertEquals("Should find array access opening bracket", arrayBracketOpen, result3)
    }
}