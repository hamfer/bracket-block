package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsConfigurable
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil

/** "Only multi-line blocks" and "no highlight for empty blocks" filters. */
class HighlightFilterSettingsTests : BasePlatformTestCase() {

    private fun snapshot(): PluginSettingsState {
        val state = PluginSettings.getInstance().state
        return state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
    }

    fun testFiltersAreOffByDefault() {
        val state = PluginSettingsState()
        assertFalse("multi-line filter is opt-in", state.onlyMultilineHighlight)
        assertFalse("empty-block filter is opt-in", state.removeHighlightWhenEmpty)
        assertTrue("everything is allowed by default", state.allowsHighlight(startLine = 3, endLine = 3, bodyEmpty = true))
    }

    fun testOnlyMultilineHighlightSkipsSingleLineBlocks() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = true
            state.removeHighlightWhenEmpty = false

            val text = "(single)\n(\n  multi\n)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)

            assertNull(
                "a block whose braces share a line gets no highlight",
                block.findClosetBracePair(text.indexOf("single"))
            )
            val pair = block.findClosetBracePair(text.indexOf("multi"))
            assertNotNull("a multi-line block is still highlighted", pair)
            assertEquals("(", pair!!.leftBrace.text)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testOnlyMultilineHighlightFallsBackToTheEnclosingBlock() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = true
            state.removeHighlightWhenEmpty = false

            // The caret sits inside the single-line call, which is filtered out; the
            // multi-line function block around it must be highlighted instead.
            val text = "{\n  run(a)\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)

            val pair = block.findClosetBracePair(text.indexOf("a)"))
            assertNotNull("the enclosing multi-line block is highlighted", pair)
            assertEquals("{", pair!!.leftBrace.text)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testRemoveHighlightWhenEmptyOnlySkipsBlocksWithNothingBetweenBraces() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = false
            state.removeHighlightWhenEmpty = true

            myFixture.configureByText(PlainTextFileType.INSTANCE, "{}")
            val emptyBlock = BracketBlockHighlighter(myFixture.editor)
            assertNull(
                "a block with nothing between the braces gets no highlight",
                emptyBlock.findClosetBracePair(1)
            )

            // Whitespace between the braces is content, so these blocks stay highlighted.
            for (text in listOf("{ }", "{\n\n}", "{\n  \n}")) {
                myFixture.configureByText(PlainTextFileType.INSTANCE, text)
                val block = BracketBlockHighlighter(myFixture.editor)
                val pair = block.findClosetBracePair(1)
                assertNotNull(
                    "a block with whitespace inside is still highlighted: ${text.replace("\n", "\\n")}",
                    pair
                )
                assertEquals("{", pair!!.leftBrace.text)
                assertEquals(0, pair.leftBrace.offset)
            }

            val filled = "{\n  code\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, filled)
            val block = BracketBlockHighlighter(myFixture.editor)
            val pair = block.findClosetBracePair(filled.indexOf("code"))
            assertNotNull("a block with content is still highlighted", pair)
            assertEquals("{", pair!!.leftBrace.text)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testNestedBlockOfTheSameKindIsSkippedForTheOuterOne() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = false
            state.removeHighlightWhenEmpty = true

            // Caret in the empty inner braces: the enclosing braces must be found even
            // though both pairs use the same brace types.
            val text = "{\n  {}\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)
            val pair = block.findClosetBracePair(text.indexOf("{}") + 1)
            assertNotNull("the outer braces are highlighted", pair)
            assertEquals("the pair is the outer block", 0, pair!!.leftBrace.offset)
            assertEquals(text.lastIndexOf('}') + 1, pair.rightBrace.offset)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testFiltersAlsoApplyToQuotedLiterals() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = true
            state.removeHighlightWhenEmpty = false

            // A single-line quoted literal is filtered just like a single-line bracket pair.
            val text = "\"quoted\"\n(\n  multi\n)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)
            assertNull(
                "a single-line literal gets no highlight",
                block.findClosetBracePair(text.indexOf("quoted"))
            )
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testFiltersOffKeepsSingleLineAndEmptyBlocksHighlighted() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = false
            state.removeHighlightWhenEmpty = false

            val text = "()\n{\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)
            val single = block.findClosetBracePair(1)
            assertNotNull("single-line blocks are highlighted when the filter is off", single)
            assertEquals("(", single!!.leftBrace.text)

            val empty = block.findClosetBracePair(text.indexOf('{') + 1)
            assertNotNull("empty blocks are highlighted when the filter is off", empty)
            assertEquals("{", empty!!.leftBrace.text)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testRemoveHighlightWhenEmptyFallsBackToTheEnclosingBlock() {        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        try {
            state.onlyMultilineHighlight = false
            state.removeHighlightWhenEmpty = true

            val text = "{\n  call()\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val block = BracketBlockHighlighter(myFixture.editor)

            // The caret is inside the empty (), which is skipped, so the outer block wins.
            val pair = block.findClosetBracePair(text.indexOf(")"))
            assertNotNull("the enclosing block is highlighted instead", pair)
            assertEquals("{", pair!!.leftBrace.text)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testCaretInFilteredBlockClearsTheHighlight() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "{\n  code\n}\n()"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            state.onlyMultilineHighlight = true
            state.removeHighlightWhenEmpty = false

            editor.caretModel.moveToOffset(text.indexOf("code"))
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("the multi-line block is highlighted", bracketHighlighters(editor).isNotEmpty())

            editor.caretModel.moveToOffset(text.indexOf("()") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertTrue(
                "moving into the single-line () leaves no highlight",
                bracketHighlighters(editor).isEmpty()
            )
        } finally {
            listener.dispose()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testConfigurableAppliesAndResetsHighlightFilters() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val configurable = PluginSettingsConfigurable()
        try {
            state.onlyMultilineHighlight = false
            state.removeHighlightWhenEmpty = false
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            configurable.reset()

            assertFalse(component.onlyMultilineHighlight.isSelected)
            assertFalse(component.removeHighlightWhenEmpty.isSelected)
            assertFalse("no pending changes right after reset", configurable.isModified())

            component.onlyMultilineHighlight.isSelected = true
            component.removeHighlightWhenEmpty.isSelected = true
            assertTrue("filter edits mark the configurable modified", configurable.isModified())

            configurable.apply()
            assertTrue("multi-line filter is persisted", state.onlyMultilineHighlight)
            assertTrue("empty-block filter is persisted", state.removeHighlightWhenEmpty)

            component.onlyMultilineHighlight.isSelected = false
            component.removeHighlightWhenEmpty.isSelected = false
            configurable.reset()
            assertTrue("reset restores the applied multi-line filter", component.onlyMultilineHighlight.isSelected)
            assertTrue("reset restores the applied empty-block filter", component.removeHighlightWhenEmpty.isSelected)
            assertFalse("no pending changes after reset", configurable.isModified())
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    private fun bracketHighlighters(editor: com.intellij.openapi.editor.Editor) =
        editor.markupModel.allHighlighters.filter { it.customRenderer is com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer }
}
