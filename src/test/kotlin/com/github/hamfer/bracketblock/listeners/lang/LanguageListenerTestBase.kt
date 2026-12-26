package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.BraceListenerMeta
import com.github.hamfer.bracketblock.listeners.DefaultBraceListener
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Shared positive/negative assertions for one language listener class.
 * Subclasses name the listener, its sample resource, the words that must resolve
 * to a pair, and the words that must resolve to nothing.
 */
abstract class LanguageListenerTestBase : BasePlatformTestCase() {

    protected data class PairCheck(
        val caretText: String,
        val caretShift: Int,
        val leftText: String,
        val rightText: String
    )

    protected data class OutsideCheck(
        val word: String,
        val caretShift: Int = 1
    )

    protected abstract val meta: BraceListenerMeta
    protected abstract val sampleFileName: String
    protected abstract val expectedLanguages: Set<String>

    protected open val extraCategories: Set<String> = emptySet()
    protected open val pairChecks: List<PairCheck> = emptyList()
    protected open val outsideChecks: List<OutsideCheck> = emptyList()
    protected open val outsideSnippet: String? = null

    private val sampleKinds = listOf("(", ")", "[", "]", "{", "}", "<", ">", "'", "\"", "\"\"\"", "`")

    private fun sampleText(): String =
        javaClass.getResourceAsStream("/sample/$sampleFileName")
            ?.bufferedReader()?.use { it.readText() }
            ?: fail("Missing sample resource /sample/$sampleFileName") as Nothing

    private fun expectedLeftOffset(text: String, check: PairCheck, caretOffset: Int): Int {
        if (check.leftText == check.rightText &&
            check.caretText.startsWith(check.leftText) &&
            check.caretText.endsWith(check.rightText) &&
            check.caretText.length >= check.leftText.length + check.rightText.length
        ) {
            val offset = text.indexOf(check.caretText)
            assertTrue("$sampleFileName should contain '${check.caretText}'", offset >= 0)
            return offset
        }
        val offset = text.lastIndexOf(check.leftText, caretOffset)
        assertTrue(
            "$sampleFileName should contain '${check.leftText}' before '${check.caretText}'",
            offset >= 0
        )
        return offset
    }

    private fun expectedRightOffset(text: String, check: PairCheck, caretOffset: Int): Int {
        val open = expectedLeftOffset(text, check, caretOffset)
        if (check.leftText == check.rightText) {
            if (check.caretText.startsWith(check.leftText) &&
                check.caretText.endsWith(check.rightText) &&
                check.caretText.length >= check.leftText.length * 2
            ) {
                val offset = text.indexOf(check.caretText)
                assertTrue("$sampleFileName should contain '${check.caretText}'", offset >= 0)
                return offset + check.caretText.length
            }
            val start = text.indexOf(check.rightText, caretOffset)
            assertTrue(
                "$sampleFileName should contain '${check.rightText}' after '${check.caretText}'",
                start >= 0
            )
            return start + check.rightText.length
        }
        var depth = 0
        var index = open
        while (index < text.length) {
            if (text.startsWith(check.leftText, index)) {
                depth++
                index += check.leftText.length
            } else if (text.startsWith(check.rightText, index)) {
                depth--
                if (depth == 0) return index + check.rightText.length
                index += check.rightText.length
            } else {
                index++
            }
        }
        fail("$sampleFileName should contain a balanced '${check.rightText}' for '${check.caretText}'")
        return -1
    }

    protected fun verifyPositive() {
        val settings = meta.symbolSettings
        val text = sampleText()
        sampleKinds.forEach { kind ->
            val found = if (kind == "\"\"\"") {
                text.contains("\"\"\"") || text.contains("\\\"\\\"\\\"")
            } else {
                text.contains(kind)
            }
            assertTrue("$sampleFileName should include '$kind'", found)
        }

        val registered = BraceListenerFactory.listenerMetas
        assertEquals(
            "${settings.displayName} must be registered once",
            1,
            registered.count { it.symbolSettings.languageId == settings.languageId }
        )
        assertTrue("${settings.displayName} must be registered", registered.contains(meta))
        assertTrue("${settings.displayName} needs a display name", settings.displayName.isNotBlank())
        assertTrue(
            "${settings.displayName} should support $expectedLanguages, got ${meta.supportedLanguages}",
            meta.supportedLanguages.containsAll(expectedLanguages)
        )
        val categories = settings.symbolCategories.map { it.id }.toSet()
        assertTrue(
            "${settings.displayName} must declare at least one symbol category",
            categories.isNotEmpty()
        )
        assertTrue(
            "${settings.displayName} should declare $extraCategories",
            categories.containsAll(extraCategories)
        )
        if ("angle_brackets" !in extraCategories) {
            assertFalse(
                "${settings.displayName} does not use angle brackets as a pair and must not declare angle_brackets",
                categories.contains("angle_brackets")
            )
        }
        assertEquals(
            "${settings.displayName} category ids must be unique",
            settings.symbolCategories.size,
            categories.size
        )

        myFixture.configureByText(sampleFileName, text)
        val editor = myFixture.editor
        val psiFile = myFixture.file

        val direct = meta.create(editor, psiFile)
        assertTrue(
            "${settings.displayName} should resolve symbols through PSI",
            direct is StrategyBraceListener
        )
        assertEquals(settings, direct.symbolSettings)
        assertEquals(meta.supportedLanguages, direct.supportedLanguages)

        val installed = BraceListenerFactory.isInstalled(meta)
        val listener = if (installed) {
            BraceListenerFactory.createListener(editor, psiFile).also {
                assertEquals(
                    "factory should select ${settings.displayName} for $sampleFileName",
                    direct.javaClass,
                    it.javaClass
                )
            }
        } else {
            direct
        }

        assertTrue("$sampleFileName should declare inside-word checks", pairChecks.isNotEmpty())
        pairChecks.forEach { check ->
            val marker = text.indexOf(check.caretText)
            assertTrue("$sampleFileName should contain '${check.caretText}'", marker >= 0)
            val caretOffset = marker + check.caretShift
            assertTrue(
                "caret must be inside '${check.caretText}' marker",
                caretOffset in marker until marker + check.caretText.length + 1
            )
            val expectedLeft = expectedLeftOffset(text, check, caretOffset)
            val expectedRight = expectedRightOffset(text, check, caretOffset)
            assertTrue(
                "expected span for '${check.caretText}' should start before caret",
                expectedLeft < caretOffset
            )
            assertTrue(
                "expected span for '${check.caretText}' should end after caret",
                expectedRight > caretOffset
            )

            if (!installed) return@forEach

            val pair = listener.findClosestBracePair(caretOffset)
            assertNotNull(
                "${settings.displayName} should find the pair around '${check.caretText}'",
                pair
            )
            assertEquals("${check.caretText} left delimiter", check.leftText, pair!!.leftBrace.text)
            assertEquals("${check.caretText} right delimiter", check.rightText, pair.rightBrace.text)
            assertEquals("${check.caretText} left offset", expectedLeft, pair.leftBrace.offset)
            assertEquals("${check.caretText} right offset", expectedRight, pair.rightBrace.offset)

            val highlighter = listener.highlight(pair)
            assertNotNull("${settings.displayName} should highlight the pair", highlighter)
            assertEquals("${check.caretText} highlight start", expectedLeft, highlighter!!.startOffset)
            assertEquals("${check.caretText} highlight end", expectedRight, highlighter.endOffset)
            editor.markupModel.removeHighlighter(highlighter)
        }
    }

    protected fun verifyNegative() {
        myFixture.configureByText(PlainTextFileType.INSTANCE, "plain text without delimiters")
        val editor = myFixture.editor
        val textLength = editor.document.textLength

        val withoutPsi = meta.create(editor, null)
        assertNull(
            "${meta.symbolSettings.displayName} should return no pair without a PSI file",
            withoutPsi.findClosestBracePair(0)
        )
        assertNull(
            "${meta.symbolSettings.displayName} should ignore a negative offset",
            withoutPsi.findClosestBracePair(-1)
        )
        assertNull(
            "${meta.symbolSettings.displayName} should ignore an offset past the document end",
            withoutPsi.findClosestBracePair(textLength + 1)
        )

        val withPlainText = meta.create(editor, myFixture.file)
        assertNull(
            "${meta.symbolSettings.displayName} should return no pair for symbol-free plain text",
            withPlainText.findClosestBracePair(5)
        )

        val factoryFallback = BraceListenerFactory.createListener(editor, myFixture.file)
        assertTrue(
            "plain text must fall back to the default listener",
            factoryFallback is DefaultBraceListener
        )
        if (!BraceListenerFactory.isInstalled(meta)) {
            assertTrue(
                "${meta.symbolSettings.displayName} is not installed, factory must fall back to default",
                factoryFallback is DefaultBraceListener
            )
        }

        assertTrue("$sampleFileName should declare outside-word checks", outsideChecks.isNotEmpty())
        val sourceText = outsideSnippet ?: sampleText()
        myFixture.configureByText(sampleFileName, sourceText)
        val sampleEditor = myFixture.editor
        val sampleFile = myFixture.file
        val listener = if (BraceListenerFactory.isInstalled(meta)) {
            BraceListenerFactory.createListener(sampleEditor, sampleFile)
        } else {
            meta.create(sampleEditor, sampleFile)
        }
        outsideChecks.forEach { check ->
            val marker = sourceText.indexOf(check.word)
            assertTrue("$sampleFileName should contain outside word '${check.word}'", marker >= 0)
            val caretOffset = marker + check.caretShift
            assertTrue(
                "outside caret must be inside '${check.word}'",
                caretOffset in marker until marker + check.word.length + 1
            )
            val pair = listener.findClosestBracePair(caretOffset)
            assertNull(
                "${meta.symbolSettings.displayName} must not highlight outside word '${check.word}'",
                pair
            )
        }
    }
}
