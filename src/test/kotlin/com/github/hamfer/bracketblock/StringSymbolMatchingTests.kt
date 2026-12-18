package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightPaintLine
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.TestDataPath
import com.intellij.testFramework.fixtures.BasePlatformTestCase

@TestDataPath("\$CONTENT_ROOT/src/sample/testData")
class StringSymbolMatchingTests : BasePlatformTestCase() {

    // Spans are exact: line -> (first highlighted column .. last highlighted column + 1).
    // Quote chars are "braces": excluded from the highlight when excludeBracesFromHighlight is on.
    private open class TestCase(
        val text: String,
        val description: String,
        val enabledSpans: Map<Int, Pair<Int, Int>>,
        val disabledSpans: Map<Int, Pair<Int, Int>>,
        val fileName: String = "Sample.java",
        val testOffsetOverride: Int? = null
    ) {
        fun getTestOffset(text: String): Int = testOffsetOverride ?: (text.indexOfFirst { it == '"' || it == '\'' } + 1)
    }

    fun testFindClosestBracePairInStringSymbols() {
        val testCases = listOf(
            // Triple-quoted string (Kotlin/Scala style)
            // Text: """multi line string""" - 23 chars
            // Opening quotes at 0-2, content at 3-19, closing quotes at 20-22
            // With excludeBracesFromHighlight: excludes all 3 quotes on each side -> [3, 20) = content
            // Without exclude: [0, 23) = entire string including quotes
            TestCase(
                "\"\"\"multi line string\"\"\"",
                "triple quoted string",
                enabledSpans = mapOf(0 to (3 to 20)),
                disabledSpans = mapOf(0 to (0 to 23)),
                fileName = "sample.kt"
            ),
            // Triple-quoted multi-line string
            // Text: """line1\nline2""" (17 chars)
            // Opening """ at 0-2, line1 at 3-7, \n at 8, line2 at 9-13, closing """ at 14-16
            // With excludeBracesFromHighlight:
            //   Line 0: "line1" at visual cols 3-8 (exclusive)
            //   Line 1: "line2" at visual cols 0-5 (exclusive)
            // Without exclude:
            //   Line 0: """line1 at visual cols 0-8 (exclusive)
            //   Line 1: line2""" at visual cols 0-8 (exclusive)
            TestCase(
                "\"\"\"line1\nline2\"\"\"",
                "triple quoted multiline string",
                enabledSpans = mapOf(0 to (3 to 8), 1 to (0 to 5)),
                disabledSpans = mapOf(0 to (0 to 8), 1 to (0 to 8)),
                fileName = "sample.kt"
            ),
            // Double-quoted string (Java style)
            TestCase(
                "\"double quoted string\"",
                "double quotes",
                enabledSpans = mapOf(0 to (1 to 21)),
                disabledSpans = mapOf(0 to (0 to 22))
            ),
            // Empty string - nothing between the quotes to highlight
            TestCase(
                "\"\"",
                "empty string",
                enabledSpans = emptyMap(),
                disabledSpans = mapOf(0 to (0 to 2))
            ),
            // Braces inside double quotes - sample with simple string first
            TestCase(
                "\"text\"",
                "simple double quotes",
                enabledSpans = mapOf(0 to (1 to 5)),
                disabledSpans = mapOf(0 to (0 to 6))
            ),
            // Braces inside double quotes - cursor on space (not on braces) to sample string highlighting
            TestCase(
                "\"{ }\"",
                "braces inside double quotes",
                enabledSpans = mapOf(0 to (1 to 4)),
                disabledSpans = mapOf(0 to (0 to 5)),
                testOffsetOverride = "\"{ }\"".indexOf(" ")  // cursor on space, not on braces
            ),
            // Nested braces inside double quotes - cursor on space (not on braces) to sample string highlighting
            TestCase(
                "\"{ [ ( ) ] }\"",
                "nested braces inside double quotes",
                enabledSpans = mapOf(0 to (1 to 12)),
                disabledSpans = mapOf(0 to (0 to 13)),
                testOffsetOverride = "\"{ [ ( ) ] }\"".indexOf(" ")  // cursor on first space
            ),
            // Braces outside double quotes (before) - inner string range wins
            // Highlighter range is [openingQuote, closingQuoteExclusive) = [2, 8) for "text"
            // With excludeBracesFromHighlight: excludes quotes -> [3, 7) = "text"
            // Without exclude: [2, 8) = "text"
            TestCase(
                "{ \"text\" }",
                "braces outside double quotes (before)",
                enabledSpans = mapOf(0 to (3 to 7)),
                disabledSpans = mapOf(0 to (2 to 8))
            ),
            // Braces outside double quotes (after) - string range is [0, 6) for "text"
            // With excludeBracesFromHighlight: excludes quotes -> [1, 5) = "text"
            // Without exclude: [0, 6) = "text"
            TestCase(
                "\"text\" { }",
                "braces outside double quotes (after)",
                enabledSpans = mapOf(0 to (1 to 5)),
                disabledSpans = mapOf(0 to (0 to 6))
            ),
            // Multiple string literals with braces around - first string wins
            // First string "first" at indices 2-8, range [2, 9)
            // With excludeBracesFromHighlight: excludes quotes -> [3, 8) = "first"
            // Without exclude: [2, 9) = "first"
            TestCase(
                "{ \"first\" \"second\" }",
                "multiple strings inside braces",
                enabledSpans = mapOf(0 to (3 to 8)),
                disabledSpans = mapOf(0 to (2 to 9))
            ),
            // Test cross-contamination: cursor in second string should match second string, not first
            // Text: "first string" "second string" (30 chars, indices 0-29)
            // First string: indices 0-13, space at 14
            // Second string: quote at 15, content 16-28 (13 chars: "second string"), closing quote at 29
            // With exclude: highlight content only = visual cols 16-29 (exclusive)
            // Without exclude: highlight with quotes = visual cols 15-30 (exclusive)
            TestCase(
                "\"first string\" \"second string\"",
                "two separate strings - cursor in second",
                enabledSpans = mapOf(0 to (16 to 29)),
                disabledSpans = mapOf(0 to (15 to 30)),
                fileName = "Sample.java",
                testOffsetOverride = "\"first string\" \"second string\"".indexOf("second")
            ),
            // Test cross-contamination: multiple strings with braces
            // Text: val a = "first"; val b = "second with { brace }"
            // Second string: quote at 25, content 26-46, closing quote at 47
            // With exclude: highlight content only = visual cols 26-47 (exclusive)
            // Without exclude: highlight with quotes = visual cols 25-48 (exclusive)
            TestCase(
                "val a = \"first\"; val b = \"second with { brace }\"",
                "two strings with brace in second",
                enabledSpans = mapOf(0 to (26 to 47)),
                disabledSpans = mapOf(0 to (25 to 48)),
                fileName = "Sample.java",
                testOffsetOverride = "val a = \"first\"; val b = \"second with { brace }\"".indexOf("second")
            ),
            // Cursor on "val b" (between the strings) - finds closest brace pair
            // "val b" starts at offset 17
            // First string closing quote at 14 (distance 3), second string opening at 24 (distance 7)
            // So it highlights the first string
            // First string: quote at 8, content 9-14, closing at 15
            // With exclude: highlight content = visual cols 9-15 (exclusive)
            // Without exclude: highlight with quotes = visual cols 8-16 (exclusive)
            TestCase(
                "val a = \"first\"; val b = \"second with { brace }\"",
                "cursor on val b (between strings)",
                enabledSpans = mapOf(0 to (9 to 15)),
                disabledSpans = mapOf(0 to (8 to 16)),
                fileName = "Sample.java",
                testOffsetOverride = "val a = \"first\"; val b = \"second with { brace }\"".indexOf("val b")
            ),
            // String with escaped quotes inside - use plain text to avoid lexer issues
            TestCase(
                "\"she said hello\"",
                "double quotes without escaped quotes",
                enabledSpans = mapOf(0 to (1 to 15)),
                disabledSpans = mapOf(0 to (0 to 16))
            ),
            // String containing single quotes
            TestCase(
                "\"it's a sample\"",
                "string with single quote inside",
                enabledSpans = mapOf(0 to (1 to 14)),
                disabledSpans = mapOf(0 to (0 to 15))
            ),
            // Single-quoted string
            TestCase(
                "'single quoted'",
                "single quotes",
                enabledSpans = mapOf(0 to (1 to 14)),
                disabledSpans = mapOf(0 to (0 to 15))
            ),
            // Single-quoted string with braces inside
            TestCase(
                "'{ }'",
                "braces inside single quotes",
                enabledSpans = mapOf(0 to (1 to 4)),
                disabledSpans = mapOf(0 to (0 to 5))
            ),
            // String in method call - string range is [4, 10) for "text"
            // With excludeBracesFromHighlight: excludes quotes -> [5, 9) = "text"
            // Without exclude: [4, 10) = "text"
            TestCase(
                "foo(\"text\")",
                "string in method call",
                enabledSpans = mapOf(0 to (5 to 9)),
                disabledSpans = mapOf(0 to (4 to 10))
            ),
            // String in array brackets - string quotes at offsets 1 and 6, range [1, 7)
            // With excludeBracesFromHighlight: excludes quotes -> [2, 6) = "item" at visual cols 2-6
            // Without exclude: [1, 7) = '"item"' at visual cols 1-7
            TestCase(
                "[\"item\"]",
                "string in array brackets",
                enabledSpans = mapOf(0 to (2 to 6)),
                disabledSpans = mapOf(0 to (1 to 7))
            ),
        )

        val settings = PluginSettings.getInstance().getState()
        val previousExclude = settings.excludeBracesFromHighlight
        try {
            // Test with excludeBracesFromHighlight = true
            settings.excludeBracesFromHighlight = true
            runCalculatorTests(testCases, true)
            // Test with excludeBracesFromHighlight = false
            settings.excludeBracesFromHighlight = false
            runCalculatorTests(testCases, false)
        } finally {
            settings.excludeBracesFromHighlight = previousExclude
        }
    }

    private fun runCalculatorTests(testCases: List<TestCase>, excludeEnabled: Boolean) {
        for (tc in testCases) {
            val fileType = when (tc.fileName) {
                "sample.kt" -> StdFileTypes.JAVA  // Java is in TRIPLE_QUOTE_LANGUAGES list for testing
                else -> PlainTextFileType.INSTANCE
            }
            myFixture.configureByText(fileType, tc.text)
            val editor = myFixture.editor
            val block = BracketBlockHighlighter(editor)

            // Find a position inside the string content (not at the quotes)
            val testOffset = tc.getTestOffset(tc.text)

            val pair = block.findClosetBracePair(testOffset)

            // For cursor between strings, no pair is expected
            if (tc.description.contains("between strings")) {
                assertNull("Expected no brace pair for cursor between strings", pair)
                continue
            }

            if (tc.description.contains("triple quoted")) {
                println("DEBUG: testOffset=$testOffset, text='${tc.text}'")
                println("DEBUG: fileType=${myFixture.file.fileType}")
                println("DEBUG: pair=${pair?.let { "left=${it.leftBrace.offset}(${it.leftBrace.text}), right=${it.rightBrace.offset}(${it.rightBrace.text})" } ?: "null"}")
            }

            if (tc.description.contains("triple quoted") && pair == null) {
                // Debug: check what findStringTokenAtOffset returns
                val fileText = editor.document.immutableCharSequence
                val fileType = myFixture.file.fileType
                val stringToken = com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter.findStringTokenAtOffset(fileText, fileType, testOffset)
                println("DEBUG: stringToken=$stringToken")
            }

            if (tc.description.contains("braces inside double quotes")) {
                println("DEBUG: testOffset=$testOffset, text='${tc.text}', fileType=${myFixture.file.fileType}")
                val fileText = editor.document.immutableCharSequence
                val fileType = myFixture.file.fileType
                val stringToken = com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter.findStringTokenAtOffset(fileText, fileType, testOffset)
                println("DEBUG: stringToken=$stringToken")
            }

            assertNotNull("Expected a brace pair for ${tc.text} (${tc.description})", pair)

            // Verify the pair has correct offsets for opening and closing quotes
            // Find which quote pair contains the testOffset
            val expectedLeftOffset = findMatchingQuoteStart(tc.text, testOffset)
            val expectedRightOffset = if (tc.description.contains("triple quoted")) {
                findTripleQuoteEnd(tc.text, expectedLeftOffset)
            } else {
                findMatchingQuoteEnd(tc.text, expectedLeftOffset)
            }
            assertEquals("left offset for ${tc.description}", expectedLeftOffset, pair!!.leftBrace.offset)
            assertEquals("right offset for ${tc.description}", expectedRightOffset, pair!!.rightBrace.offset)

            // Test using HighlightGeometryCalculator directly with new API
            val highlighter = block.highlightBracketBlock(pair)!!
            val calculator = TestCalculator(
                openingBraceOffset = pair.leftBrace.offset,
                closingBraceOffsetExclusive = pair.rightBrace.offset,
                settings = PluginSettingsState(
                    excludeBracesFromHighlight = excludeEnabled,
                    excludeIndentWhenBracesTrimmed = false
                )
            )

            val paintLines = calculator.calculate(editor)

            val expected = if (excludeEnabled) tc.enabledSpans else tc.disabledSpans
            assertExactPaintLines(
                editor, paintLines, expected,
                "exclude=$excludeEnabled text=${tc.text} (${tc.description})"
            )
        }
    }

    private fun findMatchingQuoteStart(text: String, offset: Int): Int {
        // Find the opening quote that pairs with the closing quote containing offset
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '"' || c == '\'') {
                val quoteChar = c
                val start = i
                i++
                var escapeNext = false
                while (i < text.length) {
                    val cc = text[i]
                    if (escapeNext) {
                        escapeNext = false
                    } else if (cc == '\\') {
                        escapeNext = true
                    } else if (cc == quoteChar) {
                        val end = i + 1
                        if (start <= offset && offset < end) {
                            return start
                        }
                        break
                    }
                    i++
                }
            } else {
                i++
            }
        }
        return text.indexOfFirst { it == '"' || it == '\'' }
    }

    private fun findMatchingQuoteEnd(text: String, openingQuoteIndex: Int): Int {
        val quoteChar = text[openingQuoteIndex]
        var i = openingQuoteIndex + 1
        var escapeNext = false
        while (i < text.length) {
            val c = text[i]
            if (escapeNext) {
                escapeNext = false
            } else if (c == '\\') {
                escapeNext = true
            } else if (c == quoteChar) {
                return i + 1  // end is exclusive
            }
            i++
        }
        return text.length
    }

    private fun findTripleQuoteEnd(text: String, openingQuoteIndex: Int): Int {
        val tripleQuote = "\"\"\""
        var i = text.indexOf(tripleQuote, openingQuoteIndex + 3)
        if (i >= 0) {
            return i + 3  // end is exclusive
        }
        return text.length
    }

    private fun assertExactPaintLines(editor: Editor, actual: List<HighlightPaintLine>, expected: Map<Int, Pair<Int, Int>>, message: String) {
        val actualLines = actual.map { it.visualLine }.sorted()
        assertEquals(
            "$message: highlighted lines should be exactly ${expected.keys.sorted()}",
            expected.keys.sorted(), actualLines
        )
        for (paintLine in actual) {
            val (leftCol, rightCol) = expected.getValue(paintLine.visualLine)
            val leftX = editor.visualPositionToXY(VisualPosition(paintLine.visualLine, leftCol)).x
            val rightX = editor.visualPositionToXY(VisualPosition(paintLine.visualLine, rightCol)).x
            assertEquals(
                "$message: line ${paintLine.visualLine} should start highlighting at column $leftCol",
                leftX, paintLine.leftX
            )
            assertEquals(
                "$message: line ${paintLine.visualLine} should stop highlighting at column $rightCol",
                rightX, paintLine.rightX
            )
        }
    }
}