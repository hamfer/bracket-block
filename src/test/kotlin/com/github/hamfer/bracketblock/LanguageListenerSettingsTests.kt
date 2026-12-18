package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.adapter.BraceMatchingUtilAdapter
import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.DefaultBraceListener
import com.github.hamfer.bracketblock.listeners.JavaBraceListener
import com.github.hamfer.bracketblock.listeners.JavaScriptTypeScriptBraceListener
import com.github.hamfer.bracketblock.listeners.KotlinBraceListener
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.fileTypes.StdFileTypes
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** Every listener owns its own symbol-pair settings list, and string scanning goes through element types. */
class LanguageListenerSettingsTests : BasePlatformTestCase() {

    fun testEachListenerOwnsItsSymbolSettingsList() {
        val settings = BraceListenerFactory.allSymbolSettings
        assertEquals("one settings list per listener", 4, settings.size)
        assertEquals(
            "language ids must be unique",
            settings.map { it.languageId }.toSet().size, settings.size
        )
        val defaultSettings = settings.first { it.languageId == "default" }
        assertTrue(
            "default listener covers the core symbol set",
            defaultSettings.symbolCategories.map { it.id }.containsAll(
                listOf(
                    "parentheses", "square_brackets", "curly_braces", "angle_brackets",
                    "double_quotes", "single_quotes"
                )
            )
        )
        settings.forEach { language ->
            assertTrue("${language.displayName} has categories", language.symbolCategories.isNotEmpty())
            assertEquals(
                "${language.languageId} category ids must be unique",
                language.symbolCategories.size,
                language.symbolCategories.map { it.id }.toSet().size
            )
        }
    }

    fun testFactoryPicksTheLanguageListener() {
        myFixture.configureByText(StdFileTypes.JAVA, "class A { }")
        val editor = myFixture.editor
        val psiFile = myFixture.file
        val listener = BraceListenerFactory.createListener(editor, psiFile)
        assertTrue(
            "Java file should use JavaBraceListener, got ${listener.javaClass.simpleName}",
            listener is JavaBraceListener
        )
        assertEquals("java", listener.symbolSettings.languageId)

        // A listener without a language (no PSI file) falls back to the default list.
        val fallback = BraceListenerFactory.createListener(editor, null)
        assertTrue(fallback is DefaultBraceListener)
        assertEquals("default", fallback.symbolSettings.languageId)
    }

    fun testStringLiteralFoundThroughElementTypes() {
        val text = "class A { String s = \"hello\"; }"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor as EditorEx

        val result = BraceMatchingUtilAdapter.findStringTokenByElementType(editor, text.indexOf("hello"))

        assertNotNull("Element-type scan should find the Java string literal", result)
        assertEquals('"', result!!.first)
        assertEquals(text.indexOf('"'), result.second.first)
        assertEquals(text.lastIndexOf('"') + 1, result.second.last + 1)
    }

    fun testElementTypeScanIgnoresComments() {
        val text = "class A { /* \"not a string\" */ }"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor as EditorEx

        val result = BraceMatchingUtilAdapter.findStringTokenByElementType(editor, text.indexOf("not a string"))

        assertNull("A quoted text inside a comment is not a string literal", result)

        // Comment contents are not special-cased: the enclosing block is still highlighted.
        val commentText = "class A { /* plain comment */ }"
        myFixture.configureByText(StdFileTypes.JAVA, commentText)
        val pair = BracketBlockHighlighter(myFixture.editor)
            .findClosetBracePair(commentText.indexOf("plain"))
        assertNotNull("The enclosing block is highlighted inside a comment", pair)
        assertEquals("{", pair!!.leftBrace.text)
    }

    fun testLanguageListenerHighlightsThroughItsOwnListener() {
        val text = "class A { void m(int a) { body(); } }"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)

        // Cursor on the parameter, inside the method's parentheses.
        val pair = block.findClosetBracePair(text.indexOf("int a"))
        assertNotNull("Expected a pair for the method parameters", pair)
        assertEquals("(", pair!!.leftBrace.text)

        val highlighter = block.highlightBracketBlock(pair)
        assertNotNull("Listener should create the highlighter", highlighter)
        assertEquals(pair.leftBrace.offset, highlighter!!.startOffset)
        assertEquals(pair.rightBrace.offset, highlighter.endOffset)
    }

    fun testEveryListenerBuildsItsOwnSettings() {
        myFixture.configureByText(StdFileTypes.JAVA, "class A { }")
        val editor = myFixture.editor
        // Each listener class resolves its own LanguageSymbolSettings, with no shared mutable list.
        val listeners = listOf(
            DefaultBraceListener(editor, null),
            JavaBraceListener(editor, null),
            KotlinBraceListener(editor, null),
            JavaScriptTypeScriptBraceListener(editor, null)
        )
        listeners.forEach { listener ->
            assertTrue("${listener.javaClass.simpleName} exposes a settings list", listener.symbolSettings.symbolCategories.isNotEmpty())
            assertEquals(
                "${listener.javaClass.simpleName} reads its own language id",
                listener.symbolSettings.languageId, listener.settingsLanguageId
            )
        }
    }

    fun testCategoriesAreTheOnlyPersistedSymbolSetting() {
        val state = PluginSettingsState()
        val java = JavaBraceListener.Companion.symbolSettings
        assertTrue("every category starts enabled", state.getEnabledCategoryIds(java).size == java.symbolCategories.size)

        state.setCategoryEnabled(java.languageId, "parentheses", false)
        assertEquals(
            "disabling a category removes exactly that id",
            java.symbolCategories.map { it.id }.toSet() - "parentheses",
            state.getEnabledCategoryIds(java)
        )
        assertFalse("persisted flag is read back", state.isCategoryEnabled(java, "parentheses"))
    }

    fun testDisablingCategoryHidesItsPairs() {
        val state = PluginSettings.getInstance().getState()
        val previous = HashMap(state.languageSymbolsEnabled)
        try {
            state.languageSymbolsEnabled.clear()
            state.setCategoryEnabled("java", "parentheses", false)

            val text = "class A { void m(int a) { body(); } }"
            myFixture.configureByText(StdFileTypes.JAVA, text)
            val block = BracketBlockHighlighter(myFixture.editor)

            // With the parenthesis category off, the caret in the parameter list falls
            // through to the enclosing method body instead of resolving '(' / ')'.
            val pair = block.findClosetBracePair(text.indexOf("int a"))
            assertNotNull("Expected the enclosing method body", pair)
            assertEquals("{", pair!!.leftBrace.text)
            assertEquals("}", pair.rightBrace.text)
        } finally {
            state.languageSymbolsEnabled.clear()
            state.languageSymbolsEnabled.putAll(previous)
        }
    }

    fun testListenerRegistryUsesDeclaredLanguages() {
        // Selection comes from each listener's own language set, not a factory map.
        assertTrue(JavaBraceListener.Companion.supportedLanguages.contains("java"))
        assertTrue(KotlinBraceListener.Companion.supportedLanguages.contains("kotlin"))
        assertTrue(
            "JavaScript listener also claims TypeScript",
            JavaScriptTypeScriptBraceListener.Companion.supportedLanguages.contains("typescript")
        )
        assertTrue(
            "the fallback listener claims no language",
            DefaultBraceListener.Companion.supportedLanguages.isEmpty()
        )
    }

    fun testInstalledLanguagesAreDetectedByRegistration() {
        assertTrue("Java is registered in the test IDE", BraceListenerFactory.isInstalled(setOf("java")))
        assertFalse(
            "an unknown language is not installed",
            BraceListenerFactory.isInstalled(setOf("definitely-not-installed-language"))
        )
        assertFalse(
            "language ids are matched as whole words, not prefixes",
            BraceListenerFactory.languageIdMatches("javascript", "java")
        )
        assertTrue("case-insensitive match", BraceListenerFactory.languageIdMatches("Java", "java"))
        assertTrue(
            "space-separated variants match",
            BraceListenerFactory.languageIdMatches("ECMAScript 6", "ecmascript")
        )
    }

    fun testOnlyInstalledLanguagesAreOfferedInSettings() {
        // The fallback group is always last and always present.
        val available = BraceListenerFactory.availableSymbolSettings
        assertEquals("default", available.last().languageId)
        assertEquals(
            "the fallback is not duplicated",
            1, available.count { it.languageId == "default" }
        )
        // Every offered language group is backed by a listener whose language is installed.
        val metas = listOf(
            JavaBraceListener.Companion,
            KotlinBraceListener.Companion,
            JavaScriptTypeScriptBraceListener.Companion
        )
        available.dropLast(1).forEach { settings ->
            val meta = metas.first { it.symbolSettings.languageId == settings.languageId }
            assertTrue(
                "${settings.languageId} must be installed to be shown",
                BraceListenerFactory.isInstalled(meta)
            )
        }
        // JavaScript is not registered in a plain IntelliJ IDEA test IDE: its group is hidden.
        if (!BraceListenerFactory.isInstalled(JavaScriptTypeScriptBraceListener.Companion)) {
            assertTrue(
                "uninstalled JavaScript must not get a settings group",
                available.none { it.languageId == "javascript_typescript" }
            )
        }
    }

    fun testUninstalledLanguageFallsBackToDefaultListener() {
        // Simulate a file whose language has no installed listener: the factory must
        // return the default listener instead of a language listener.
        myFixture.configureByText(PlainTextFileType.INSTANCE, "{ ( [ < > ] ) }")
        val listener = BraceListenerFactory.createListener(myFixture.editor, myFixture.file)
        assertTrue(
            "plain text has no language listener, got ${listener.javaClass.simpleName}",
            listener is DefaultBraceListener
        )
        assertEquals("default", listener.symbolSettings.languageId)
    }

    fun testJavaListenerHighlightsMultilineTextBlock() {
        val text = "class A { String s = \"\"\"line1\nline2\"\"\"; }"
        myFixture.configureByText(StdFileTypes.JAVA, text)
        val block = BracketBlockHighlighter(myFixture.editor)

        val pair = block.findClosetBracePair(text.indexOf("line1") + 1)

        assertNotNull("Java should highlight a text block that spans lines", pair)
        assertEquals("\"\"\"", pair!!.leftBrace.text)
        assertEquals("\"\"\"", pair.rightBrace.text)
        assertEquals(text.indexOf("\"\"\""), pair.leftBrace.offset)
    }

    fun testDefaultListenerMatchesAllPlainTextBrackets() {
        // Plain text lexes brackets with the platform's underscored names
        // (L_BRACKET, L_BRACET, L_BROCKET), which the default listener must know.
        val cases = mapOf(
            "[value]" to "[]",
            "<value>" to "<>",
            "(value)" to "()",
            "{value}" to "{}"
        )
        for ((text, expected) in cases) {
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)
            val offset = text.indexOf("value")
            val pair = block.findClosetBracePair(offset)

            assertNotNull("plain text should highlight $text", pair)
            assertEquals(
                "$text should resolve to $expected",
                expected,
                pair!!.leftBrace.text + pair.rightBrace.text
            )
            assertEquals("$text opening brace offset", 0, pair.leftBrace.offset)
            assertEquals("$text closing brace offset", text.length, pair.rightBrace.offset)
        }
    }

    fun testDefaultListenerIgnoresMultilineLiteral() {
        // Plain text has no lexer strings, so the fallback listener's raw scan decides.
        // It must not highlight a quote that closes on another line.
        val text = "it's open\nand closes ' here"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val block = BracketBlockHighlighter(myFixture.editor)

        assertNull(
            "A quote spanning lines is not a single-line literal",
            block.findClosetBracePair(text.indexOf("open"))
        )
    }
}
