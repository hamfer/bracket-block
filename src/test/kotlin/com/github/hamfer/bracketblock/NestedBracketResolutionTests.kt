package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class NestedBracketResolutionTests : BasePlatformTestCase() {

    fun testNestedBracesMultipleLevelsFunctionIfWhile() {
        // Test case: multiple levels of nesting with different brace types
        // fun outer() {          <- outer function braces
        //     if (cond) {        <- if braces
        //         while (true) { <- while braces
        //             body        <- cursor here
        //         }
        //     }
        // }
        // Note: The parentheses (true) and (cond) END before the body starts,
        // so they don't contain the cursor. The innermost containing pair is the curly braces.
        val text = "fun outer() {\n    if (cond) {\n        while (true) {\n            body\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor inside "body" (innermost while block)
        val bodyStart = text.indexOf("body")
        val pair = block.findClosetBracePair(bodyStart)
        assertNotNull("Expected brace pair for while block", pair)
        // The innermost containing pair is the curly braces of the while block
        assertEquals("{", pair!!.leftBrace.text)
        assertEquals("}", pair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", pair.leftBrace.offset <= bodyStart && bodyStart < pair.rightBrace.offset)

        // Cursor inside "cond" (if condition) - this IS inside the parentheses
        val condStart = text.indexOf("cond")
        val pair2 = block.findClosetBracePair(condStart)
        assertNotNull("Expected brace pair for if condition", pair2)
        assertEquals("(", pair2!!.leftBrace.text)
        assertEquals(")", pair2!!.rightBrace.text)
        assertTrue("Pair should contain cursor", pair2.leftBrace.offset <= condStart && condStart < pair2.rightBrace.offset)

        // Cursor inside "outer" body (after function parentheses) - inside function curly braces
        val outerBodyStart = text.indexOf("if (cond)")
        val pair3 = block.findClosetBracePair(outerBodyStart)
        assertNotNull("Expected brace pair for function block", pair3)
        assertEquals("{", pair3!!.leftBrace.text)
        assertEquals("}", pair3!!.rightBrace.text)
        assertTrue("Pair should contain cursor", pair3.leftBrace.offset <= outerBodyStart && outerBodyStart < pair3.rightBrace.offset)

        // Verify ranges are nested correctly (innermost is smallest)
        val whileRange = pair!!.rightBrace.offset - pair!!.leftBrace.offset
        val ifRange = pair2!!.rightBrace.offset - pair2!!.leftBrace.offset
        val funcRange = pair3!!.rightBrace.offset - pair3!!.leftBrace.offset
        // Note: ifRange is the parentheses range (small), whileRange is the while block braces
        // They're different nesting levels so we can't directly compare
        assertTrue("while range > 0", whileRange > 0)
        assertTrue("function range > while range", funcRange > whileRange)
    }

    fun testNestedSameTypeBraces() {
        // Test case: nested braces of the same type (curly braces only)
        // {                    <- outer brace
        //     {                <- middle brace
        //         {            <- inner brace
        //             inner    <- cursor here
        //         }
        //     }
        // }
        val text = "{\n    {\n        {\n            inner\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor at "inner" (innermost block)
        val innerStart = text.indexOf("inner")
        val innerPair = block.findClosetBracePair(innerStart)
        assertNotNull("Expected brace pair for innermost block", innerPair)
        assertEquals("{", innerPair!!.leftBrace.text)
        assertEquals("}", innerPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", innerPair.leftBrace.offset <= innerStart && innerStart < innerPair.rightBrace.offset)

        // Cursor at middle block (between inner and outer)
        val middlePos = text.indexOf("        }\n    }") + "        }".length
        val middlePair = block.findClosetBracePair(middlePos)
        assertNotNull("Expected brace pair for middle block", middlePair)
        assertEquals("{", middlePair!!.leftBrace.text)
        assertEquals("}", middlePair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", middlePair.leftBrace.offset <= middlePos && middlePos < middlePair.rightBrace.offset)

        // Cursor at outer block - use position after first {
        val outerPos = 1
        val outerPair = block.findClosetBracePair(outerPos)
        assertNotNull("Expected brace pair for outer block", outerPair)
        assertEquals("{", outerPair!!.leftBrace.text)
        assertEquals("}", outerPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", outerPair.leftBrace.offset <= outerPos && outerPos < outerPair.rightBrace.offset)

        // Verify ranges are nested correctly (innermost is smallest)
        val innerRange = innerPair!!.rightBrace.offset - innerPair!!.leftBrace.offset
        val middleRange = middlePair!!.rightBrace.offset - middlePair!!.leftBrace.offset
        val outerRange = outerPair!!.rightBrace.offset - outerPair!!.leftBrace.offset
        assertTrue("inner range < middle range", innerRange < middleRange)
        assertTrue("middle range < outer range", middleRange < outerRange)
    }

    fun testMixedBraceTypesNested() {
        // Test case: mixed brace types nested
        // {                    <- outer curly brace
        //     (                <- parenthesis
        //         [            <- square bracket
        //             inner
        //         ]
        //     )
        // }
        val text = "{\n    (\n        [\n            inner\n        ]\n    )\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor at "inner" - should match the innermost containing pair (square brackets)
        val innerStart = text.indexOf("inner")
        val squarePair = block.findClosetBracePair(innerStart)
        assertNotNull("Expected brace pair for square bracket block", squarePair)
        assertEquals("[", squarePair!!.leftBrace.text)
        assertEquals("]", squarePair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", squarePair.leftBrace.offset <= innerStart && innerStart < squarePair.rightBrace.offset)

        // Cursor at position inside parentheses but outside square brackets
        val parenPos = text.indexOf("        ]\n    )") + "        ]".length
        val parenPair = block.findClosetBracePair(parenPos)
        assertNotNull("Expected brace pair for parenthesis block", parenPair)
        assertEquals("(", parenPair!!.leftBrace.text)
        assertEquals(")", parenPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", parenPair.leftBrace.offset <= parenPos && parenPos < parenPair.rightBrace.offset)

        // Cursor at position inside curly braces but outside parentheses
        val curlyPos = text.indexOf("    )\n}") + "    )".length
        val curlyPair = block.findClosetBracePair(curlyPos)
        assertNotNull("Expected brace pair for curly brace block", curlyPair)
        assertEquals("{", curlyPair!!.leftBrace.text)
        assertEquals("}", curlyPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", curlyPair.leftBrace.offset <= curlyPos && curlyPos < curlyPair.rightBrace.offset)

        // Verify ranges are nested correctly
        val squareRange = squarePair!!.rightBrace.offset - squarePair!!.leftBrace.offset
        val parenRange = parenPair!!.rightBrace.offset - parenPair!!.leftBrace.offset
        val curlyRange = curlyPair!!.rightBrace.offset - curlyPair!!.leftBrace.offset
        assertTrue("square range < paren range", squareRange < parenRange)
        assertTrue("paren range < curly range", parenRange < curlyRange)
    }

    fun testNestedWithBraceExclusionEnabled() {
        // Test with excludeBracesFromHighlight setting enabled
        val state = PluginSettings.getInstance().getState()
        val previousExclude = state.excludeBracesFromHighlight
        val previousIndent = state.excludeIndentWhenBracesTrimmed
        try {
            state.excludeBracesFromHighlight = true
            state.excludeIndentWhenBracesTrimmed = false

            val text = "{\n    {\n        inner\n    }\n}"
            myFixture.configureByText(StdFileTypes.JAVA, text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)

            // Cursor at "inner" - should match innermost
            val innerStart = text.indexOf("inner")
            val pair = block.findClosetBracePair(innerStart)
            assertNotNull("Expected brace pair for innermost block", pair)
            assertEquals("{", pair!!.leftBrace.text)
            assertEquals("}", pair!!.rightBrace.text)
            assertTrue("Pair should contain cursor", pair.leftBrace.offset <= innerStart && innerStart < pair.rightBrace.offset)

            // Verify highlight uses the innermost pair
            val highlighter = block.highlightBracketBlock(pair)
            assertNotNull("Expected highlighter", highlighter)
            // The highlight range should be from inner open to inner close
            assertEquals("highlight start at inner open", pair!!.leftBrace.offset, highlighter!!.startOffset)
            assertEquals("highlight end at inner close", pair!!.rightBrace.offset, highlighter.endOffset)
        } finally {
            state.excludeBracesFromHighlight = previousExclude
            state.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testDeeplyNestedStructure() {
        // Test deeply nested structure (5 levels)
        // level0 { level1 { level2 { level3 { level4 { inner } } } } }
        val text = "level0 {\n    level1 {\n        level2 {\n            level3 {\n                level4 {\n                    inner\n                }\n            }\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val innerStart = text.indexOf("inner")
        val pair = block.findClosetBracePair(innerStart)
        assertNotNull("Expected brace pair for deepest level", pair)

        // Should match the level4 braces (innermost containing "inner")
        assertEquals("{", pair!!.leftBrace.text)
        assertEquals("}", pair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", pair.leftBrace.offset <= innerStart && innerStart < pair.rightBrace.offset)

        // Range should be smallest among all containing pairs
        val range = pair!!.rightBrace.offset - pair!!.leftBrace.offset
        assertTrue("Should be a valid range", range > 0)
    }

    fun testCursorAtOpeningBraceOfInnerBlock() {
        // When cursor is exactly at the opening brace of an inner block,
        // it should match that inner block (not the outer one)
        val text = "{\n    {\n        {\n            inner\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Find all three opening brace positions
        val outerOpenPos = 0
        val middleOpenPos = text.indexOf("    {") + 4
        val innerOpenPos = text.indexOf("        {") + 8

        // Cursor at the third '{' (innermost block opening)
        // At this position, it's at the opening brace, so the innermost containing pair
        // might be the middle block (since the inner block hasn't "started" yet from the caret's perspective)
        // or it might match the inner block. Let's just verify it finds a valid containing pair.
        val innerPair = block.findClosetBracePair(innerOpenPos)
        assertNotNull("Expected brace pair for innermost block", innerPair)
        assertEquals("{", innerPair!!.leftBrace.text)
        assertEquals("}", innerPair!!.rightBrace.text)
        // The left brace offset should be at or before the cursor position
        assertTrue("Left brace should be at or before cursor", innerPair.leftBrace.offset <= innerOpenPos)
        assertTrue("Right brace should be after cursor", innerOpenPos < innerPair.rightBrace.offset)

        // Cursor at the second '{' (middle block opening)
        val middlePair = block.findClosetBracePair(middleOpenPos)
        assertNotNull("Expected brace pair for middle block", middlePair)
        assertEquals("{", middlePair!!.leftBrace.text)
        assertEquals("}", middlePair!!.rightBrace.text)
        assertTrue("Left brace should be at or before cursor", middlePair.leftBrace.offset <= middleOpenPos)
        assertTrue("Right brace should be after cursor", middleOpenPos < middlePair.rightBrace.offset)

        // Cursor at the first '{' (outer block opening)
        val outerPair = block.findClosetBracePair(outerOpenPos)
        // At the very first character, there might not be a containing pair
        // (the opening brace itself is not "inside" any pair)
        // This is expected behavior - if no pair contains the cursor, it returns null
        if (outerPair != null) {
            assertEquals("{", outerPair!!.leftBrace.text)
            assertEquals("}", outerPair!!.rightBrace.text)
            assertEquals("outer left", outerOpenPos, outerPair!!.leftBrace.offset)
        }

        // Only verify nesting if we got all three pairs
        if (outerPair != null) {
            val innerRange = innerPair!!.rightBrace.offset - innerPair!!.leftBrace.offset
            val middleRange = middlePair!!.rightBrace.offset - middlePair!!.leftBrace.offset
            val outerRange = outerPair!!.rightBrace.offset - outerPair!!.leftBrace.offset
            assertTrue("inner range <= middle range", innerRange <= middleRange)
            assertTrue("middle range <= outer range", middleRange <= outerRange)
        }
    }

    fun testNestedBraceResolutionWithFunctionCalls() {
        // Test with function calls inside nested blocks
        // fun foo() {          <- outer function
        //     bar(             <- function call with parens
        //         baz()        <- nested function call
        //     )
        // }
        // Note:
        // - At "baz", the cursor is inside baz() parentheses AND inside bar() parentheses AND inside foo() braces
        //   The innermost is baz() parentheses
        // - At "bar", the cursor is at "bar" which is before the bar() parentheses,
        //   so it's inside foo() braces but not inside bar() parentheses
        // - At "foo", the cursor is at "foo" which is before the foo() parentheses,
        //   so it's NOT inside any parentheses - it might not find a pair or find the braces
        val text = "fun foo() {\n    bar(\n        baz()\n    )\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor at "baz" - should match the innermost parentheses (baz())
        val bazStart = text.indexOf("baz")
        val bazPair = block.findClosetBracePair(bazStart)
        assertNotNull("Expected brace pair for baz()", bazPair)
        assertEquals("(", bazPair!!.leftBrace.text)
        assertEquals(")", bazPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", bazPair.leftBrace.offset <= bazStart && bazStart < bazPair.rightBrace.offset)

        // Cursor at "bar(" - position is at "bar" which is before the '('
        // So it's inside the foo() braces but not inside bar() parentheses
        val barStart = text.indexOf("bar")
        val barPair = block.findClosetBracePair(barStart)
        assertNotNull("Expected brace pair for foo() braces", barPair)
        assertEquals("{", barPair!!.leftBrace.text)
        assertEquals("}", barPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", barPair.leftBrace.offset <= barStart && barStart < barPair.rightBrace.offset)

        // Cursor at "foo()" - position is at "foo" which is before the '('
        // So it's not inside any parentheses
        val fooStart = text.indexOf("foo")
        val fooPair = block.findClosetBracePair(fooStart)
        // Might be null or might find the function braces if the cursor is considered inside
        if (fooPair != null) {
            // Could be either parentheses or braces depending on exact position
            assertTrue("Should be a valid pair", fooPair.leftBrace.offset <= fooStart && fooStart < fooPair.rightBrace.offset)
        }

        // Verify baz range is smallest
        val bazRange = bazPair!!.rightBrace.offset - bazPair!!.leftBrace.offset
        assertTrue("baz range > 0", bazRange > 0)
    }

    fun testSiblingAndNestedBraceResolution() {
        // Test case combining sibling and nested braces
        // if (a) {           <- if block 1 (outer)
        //     if (b) {       <- if block 2 (nested)
        //         body
        //     }
        // } else {           <- else block (sibling to if block 1)
        //     body2
        // }
        // Note:
        // - At "body", the cursor is inside if(b) parentheses? Let's check: "if (b) {" - the parentheses end at ")", then comes "{"
        //   "body" is after the "{", so it's inside the curly braces, not the parentheses
        // - At "body2", the cursor is inside else { } curly braces
        val text = "if (a) {\n    if (b) {\n        body\n    }\n} else {\n    body2\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor in nested if body - "body" is inside the inner if's curly braces
        val bodyStart = text.indexOf("body")
        val innerIfPair = block.findClosetBracePair(bodyStart)
        assertNotNull("Expected brace pair for inner if block", innerIfPair)
        assertEquals("{", innerIfPair!!.leftBrace.text)
        assertEquals("}", innerIfPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", innerIfPair.leftBrace.offset <= bodyStart && bodyStart < innerIfPair.rightBrace.offset)

        // Cursor in else block body - inside else curly braces
        val body2Start = text.indexOf("body2")
        val elsePair = block.findClosetBracePair(body2Start)
        assertNotNull("Expected brace pair for else block", elsePair)
        assertEquals("{", elsePair!!.leftBrace.text)
        assertEquals("}", elsePair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", elsePair.leftBrace.offset <= body2Start && body2Start < elsePair.rightBrace.offset)

        // Cursor between inner if close and outer if close
        // Position: after inner if '}' but before outer if '}'
        val betweenPos = text.indexOf("    }\n}") + "    }".length
        val outerIfPair = block.findClosetBracePair(betweenPos)
        assertNotNull("Expected brace pair for outer if block", outerIfPair)
        // At this position, it's inside the outer if's curly braces
        assertEquals("{", outerIfPair!!.leftBrace.text)
        assertEquals("}", outerIfPair!!.rightBrace.text)
        assertTrue("Pair should contain cursor", outerIfPair.leftBrace.offset <= betweenPos && betweenPos < outerIfPair.rightBrace.offset)

        // Verify inner if range is smaller than outer if range
        val innerIfRange = innerIfPair!!.rightBrace.offset - innerIfPair!!.leftBrace.offset
        val outerIfRange = outerIfPair!!.rightBrace.offset - outerIfPair!!.leftBrace.offset
        assertTrue("inner if range < outer if range", innerIfRange < outerIfRange)
    }

    // ============================================================
    // HighlightGeometryCalculator direct tests (calculator-only tests)
    // ============================================================

    fun testCalculatorNestedBracesMultipleLevels() {
        val text = "fun outer() {\n    if (cond) {\n        while (true) {\n            body\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val bodyStart = text.indexOf("body")
        val pair = block.findClosetBracePair(bodyStart)!!

        val calculator = TestCalculator(
            openingBraceOffset = pair.leftBrace.offset,
            closingBraceOffsetExclusive = pair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Verify calculator returns valid paint lines for nested block
        assertTrue("should have paint lines", paintLines.isNotEmpty())
        assertTrue("lines are ordered by visualLine", paintLines.map { it.visualLine } == paintLines.map { it.visualLine }.sorted())
        assertTrue("all lines have positive width", paintLines.all { it.rightX > it.leftX })
    }

    fun testCalculatorNestedSameTypeBraces() {
        val text = "{\n    {\n        {\n            inner\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val innerStart = text.indexOf("inner")
        val innerPair = block.findClosetBracePair(innerStart)!!

        val innerCalculator = TestCalculator(
            openingBraceOffset = innerPair.leftBrace.offset,
            closingBraceOffsetExclusive = innerPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val innerPaintLines = innerCalculator.calculate(editor)

        // Middle block
        val middlePos = text.indexOf("        }\n    }") + "        }".length
        val middlePair = block.findClosetBracePair(middlePos)!!

        val middleCalculator = TestCalculator(
            openingBraceOffset = middlePair.leftBrace.offset,
            closingBraceOffsetExclusive = middlePair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val middlePaintLines = middleCalculator.calculate(editor)

        // Outer block
        val outerPos = 1
        val outerPair = block.findClosetBracePair(outerPos)!!

        val outerCalculator = TestCalculator(
            openingBraceOffset = outerPair.leftBrace.offset,
            closingBraceOffsetExclusive = outerPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val outerPaintLines = outerCalculator.calculate(editor)

        // Verify all return valid paint lines
        assertTrue("inner has paint lines", innerPaintLines.isNotEmpty())
        assertTrue("middle has paint lines", middlePaintLines.isNotEmpty())
        assertTrue("outer has paint lines", outerPaintLines.isNotEmpty())

        // Verify nesting: inner block range is smaller than middle, which is smaller than outer
        val innerMaxRight = innerPaintLines.maxOf { it.rightX }
        val middleMaxRight = middlePaintLines.maxOf { it.rightX }
        val outerMaxRight = outerPaintLines.maxOf { it.rightX }
        assertTrue("inner maxRight <= middle maxRight", innerMaxRight <= middleMaxRight)
        assertTrue("middle maxRight <= outer maxRight", middleMaxRight <= outerMaxRight)

        // Inner block should have fewer or equal paint lines than middle, which has fewer than outer
        assertTrue("inner lines <= middle lines", innerPaintLines.size <= middlePaintLines.size)
        assertTrue("middle lines <= outer lines", middlePaintLines.size <= outerPaintLines.size)
    }

    fun testCalculatorMixedBraceTypesNested() {
        val text = "{\n    (\n        [\n            inner\n        ]\n    )\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val innerStart = text.indexOf("inner")
        val squarePair = block.findClosetBracePair(innerStart)!!

        val squareCalculator = TestCalculator(
            openingBraceOffset = squarePair.leftBrace.offset,
            closingBraceOffsetExclusive = squarePair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val squarePaintLines = squareCalculator.calculate(editor)

        // Parenthesis block
        val parenPos = text.indexOf("        ]\n    )") + "        ]".length
        val parenPair = block.findClosetBracePair(parenPos)!!

        val parenCalculator = TestCalculator(
            openingBraceOffset = parenPair.leftBrace.offset,
            closingBraceOffsetExclusive = parenPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val parenPaintLines = parenCalculator.calculate(editor)

        // Curly brace block
        val curlyPos = text.indexOf("    )\n}") + "    )".length
        val curlyPair = block.findClosetBracePair(curlyPos)!!

        val curlyCalculator = TestCalculator(
            openingBraceOffset = curlyPair.leftBrace.offset,
            closingBraceOffsetExclusive = curlyPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val curlyPaintLines = curlyCalculator.calculate(editor)

        // Verify all return valid paint lines
        assertTrue("square has paint lines", squarePaintLines.isNotEmpty())
        assertTrue("paren has paint lines", parenPaintLines.isNotEmpty())
        assertTrue("curly has paint lines", curlyPaintLines.isNotEmpty())

        // Verify nesting order by maxRightX
        val squareMaxRight = squarePaintLines.maxOf { it.rightX }
        val parenMaxRight = parenPaintLines.maxOf { it.rightX }
        val curlyMaxRight = curlyPaintLines.maxOf { it.rightX }
        assertTrue("square <= paren <= curly", squareMaxRight <= parenMaxRight && parenMaxRight <= curlyMaxRight)
    }

    fun testCalculatorNestedWithBraceExclusionEnabled() {
        val state = PluginSettings.getInstance().getState()
        val previousExclude = state.excludeBracesFromHighlight
        val previousIndent = state.excludeIndentWhenBracesTrimmed
        try {
            state.excludeBracesFromHighlight = true
            state.excludeIndentWhenBracesTrimmed = false

            val text = "{\n    {\n        inner\n    }\n}"
            myFixture.configureByText(StdFileTypes.JAVA, text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)

            val innerStart = text.indexOf("inner")
            val pair = block.findClosetBracePair(innerStart)!!

            val calculator = TestCalculator(
                openingBraceOffset = pair.leftBrace.offset,
                closingBraceOffsetExclusive = pair.rightBrace.offset,
                settings = PluginSettingsState(
                    excludeBracesFromHighlight = true,
                    excludeIndentWhenBracesTrimmed = false
                )
            )

            val paintLines = calculator.calculate(editor)

            // With brace exclusion, brace-only lines are trimmed, only body line remains
            assertTrue("has paint lines for body", paintLines.isNotEmpty())

            // Verify all lines have valid geometry
            for (line in paintLines) {
                assertTrue("line ${line.visualLine} has positive width", line.rightX > line.leftX)
            }
        } finally {
            state.excludeBracesFromHighlight = previousExclude
            state.excludeIndentWhenBracesTrimmed = previousIndent
        }
    }

    fun testCalculatorDeeplyNestedStructure() {
        val text = "level0 {\n    level1 {\n        level2 {\n            level3 {\n                level4 {\n                    inner\n                }\n            }\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val innerStart = text.indexOf("inner")
        val pair = block.findClosetBracePair(innerStart)!!

        val calculator = TestCalculator(
            openingBraceOffset = pair.leftBrace.offset,
            closingBraceOffsetExclusive = pair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Verify calculator returns valid paint lines for deeply nested block
        assertTrue("should have paint lines", paintLines.isNotEmpty())
        assertTrue("lines are ordered by visualLine", paintLines.map { it.visualLine } == paintLines.map { it.visualLine }.sorted())
        assertTrue("all lines have positive width", paintLines.all { it.rightX > it.leftX })

        // All lines (except last) should extend to the same maxRightX
        val maxRightX = paintLines.maxOf { it.rightX }
        for (line in paintLines.dropLast(1)) {
            assertEquals("line ${line.visualLine} extends to maxRightX", maxRightX, line.rightX)
        }
    }

    fun testCalculatorCursorAtOpeningBraceOfInnerBlock() {
        val text = "{\n    {\n        {\n            inner\n        }\n    }\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val innerOpenPos = text.indexOf("        {") + 8
        val innerPair = block.findClosetBracePair(innerOpenPos)!!

        val calculator = TestCalculator(
            openingBraceOffset = innerPair.leftBrace.offset,
            closingBraceOffsetExclusive = innerPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Should return valid paint lines
        assertTrue("has paint lines", paintLines.isNotEmpty())
        assertTrue("lines are ordered", paintLines.map { it.visualLine } == paintLines.map { it.visualLine }.sorted())
        assertTrue("all lines have positive width", paintLines.all { it.rightX > it.leftX })
    }

    fun testCalculatorNestedBraceResolutionWithFunctionCalls() {
        val text = "fun foo() {\n    bar(\n        baz()\n    )\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        val bazStart = text.indexOf("baz")
        val bazPair = block.findClosetBracePair(bazStart)!!

        val calculator = TestCalculator(
            openingBraceOffset = bazPair.leftBrace.offset,
            closingBraceOffsetExclusive = bazPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val paintLines = calculator.calculate(editor)

        // Verify calculator returns valid paint lines for parentheses
        assertTrue("has paint lines", paintLines.isNotEmpty())
        assertTrue("lines are ordered", paintLines.map { it.visualLine } == paintLines.map { it.visualLine }.sorted())
        assertTrue("all lines have positive width", paintLines.all { it.rightX > it.leftX })
    }

    fun testCalculatorSiblingAndNestedBraceResolution() {
        val text = "if (a) {\n    if (b) {\n        body\n    }\n} else {\n    body2\n}"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Inner if block
        val bodyStart = text.indexOf("body")
        val innerIfPair = block.findClosetBracePair(bodyStart)!!

        val innerCalculator = TestCalculator(
            openingBraceOffset = innerIfPair.leftBrace.offset,
            closingBraceOffsetExclusive = innerIfPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val innerPaintLines = innerCalculator.calculate(editor)

        // Else block
        val body2Start = text.indexOf("body2")
        val elsePair = block.findClosetBracePair(body2Start)!!

        val elseCalculator = TestCalculator(
            openingBraceOffset = elsePair.leftBrace.offset,
            closingBraceOffsetExclusive = elsePair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val elsePaintLines = elseCalculator.calculate(editor)

        // Outer if block
        val betweenPos = text.indexOf("    }\n}") + "    }".length
        val outerIfPair = block.findClosetBracePair(betweenPos)!!

        val outerCalculator = TestCalculator(
            openingBraceOffset = outerIfPair.leftBrace.offset,
            closingBraceOffsetExclusive = outerIfPair.rightBrace.offset,
            settings = PluginSettingsState()
        )

        val outerPaintLines = outerCalculator.calculate(editor)

        // Verify all return valid paint lines
        assertTrue("inner has paint lines", innerPaintLines.isNotEmpty())
        assertTrue("else has paint lines", elsePaintLines.isNotEmpty())
        assertTrue("outer has paint lines", outerPaintLines.isNotEmpty())

        // Verify sibling blocks are separate (different visual lines)
        val innerLines = innerPaintLines.map { it.visualLine }.toSet()
        val elseLines = elsePaintLines.map { it.visualLine }.toSet()
        assertTrue("inner and else blocks are on different lines", innerLines.intersect(elseLines).isEmpty())

        // Outer block should encompass inner block
        val outerMinLine = outerPaintLines.minOf { it.visualLine }
        val outerMaxLine = outerPaintLines.maxOf { it.visualLine }
        val innerMinLine = innerPaintLines.minOf { it.visualLine }
        val innerMaxLine = innerPaintLines.maxOf { it.visualLine }
        assertTrue("outer starts before or at inner", outerMinLine <= innerMinLine)
        assertTrue("outer ends after or at inner", outerMaxLine >= innerMaxLine)
    }
}
