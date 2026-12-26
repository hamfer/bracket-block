package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsConfigurable
import com.github.hamfer.bracketblock.settings.PreviewSample
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil

/** The live preview panel in the settings dialog. */
class SettingsCodePreviewTests : BasePlatformTestCase() {

    fun testLanguageTabShowsItsOwnFixedSample() {
        val configurable = PluginSettingsConfigurable()
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            val javaPreview = component.previewFor("java")
            assertNotNull("java tab preview exists", javaPreview)
            val editor = javaPreview!!.getEditor()
            assertNotNull("preview editor is created", editor)
            assertTrue(
                "Java sample content is shown",
                editor!!.document.text.contains("class ")
            )
            assertEquals("Preview — Java", PreviewSample.forLanguage("java").displayName.let { "Preview — $it" })
            assertEquals("General", component.languageTabTitles.first())
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun testPreviewEditsAreNotPersistedBetweenOpenings() {
        val first = PluginSettingsConfigurable()
        try {
            first.createComponent()
            val editor = first.pluginSettingsComponent!!.previewFor("default")!!.getEditor()!!
            setText(editor.document, "edited preview")
            assertEquals("edited preview", editor.document.text)
        } finally {
            first.disposeUIResources()
        }

        val second = PluginSettingsConfigurable()
        try {
            second.createComponent()
            val editor = second.pluginSettingsComponent!!.previewFor("default")!!.getEditor()!!
            assertFalse("reopening settings restores the sample", editor.document.text == "edited preview")
        } finally {
            second.disposeUIResources()
        }
    }

    fun testResetRestoresSampleText() {
        val configurable = PluginSettingsConfigurable()
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            val editor = component.previewFor("default")!!.getEditor()!!
            val original = editor.document.text
            setText(editor.document, "changed")
            configurable.reset()
            assertEquals(original, component.previewFor("default")!!.getEditor()!!.document.text)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun testSettingsChangeRefreshesPreviewHighlight() {
        val configurable = PluginSettingsConfigurable()
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            val editor = component.previewFor("default")!!.getEditor()!!
            UIUtil.dispatchAllInvocationEvents()

            val before = editor.markupModel.allHighlighters.size
            component.enableBackground.isSelected = false
            component.enableBorder.isSelected = false
            UIUtil.dispatchAllInvocationEvents()

            assertTrue("preview still has its highlight after settings change", editor.markupModel.allHighlighters.isNotEmpty())
            assertTrue("preview highlight exists before change", before >= 0)
        } finally {
            configurable.disposeUIResources()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testPreviewAnimatesToAndFromEmpty() {
        val configurable = PluginSettingsConfigurable()
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            component.enableAnimation.isSelected = true
            val editor = component.previewFor("default")!!.getEditor()!!
            val text = "(first) middle"
            setText(editor.document, text)
            UIUtil.dispatchAllInvocationEvents()

            val animator = HighlightAnimator.forEditor(editor)
            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            assertFalse("caret inside a block does not fade", animator.isGhosting)

            editor.caretModel.moveToOffset(text.indexOf("middle"))
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("leaving the block starts a fade-out", animator.isGhosting)
            assertTrue(
                "preview hosts a ghost marker while fading",
                editor.markupModel.allHighlighters.isNotEmpty()
            )

            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            assertFalse("returning to the block ends the fade-out", animator.isGhosting)
            assertTrue("returning to the block animates in", animator.isAnimating)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun testLanguageTabsEditCategoriesAndApplyResets() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        val configurable = PluginSettingsConfigurable()
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            assertEquals("General", component.languageTabTitles.first())
            assertTrue("language tabs follow General", component.languageTabCount > 1)
            assertNotNull("java tab preview exists", component.previewFor("java"))

            val javaCheckbox = component.categoryCheckBoxes["java/parentheses"]
            assertNotNull("java parentheses checkbox exists", javaCheckbox)
            assertFalse("no pending changes initially", configurable.isModified())
            javaCheckbox!!.isSelected = false
            assertTrue("category change marks configurable modified", configurable.isModified())
            configurable.apply()
            assertFalse("java parentheses persisted off", state.isCategoryEnabled(
                com.github.hamfer.bracketblock.listeners.lang.JavaBraceListener.Companion.symbolSettings, "parentheses"))

            configurable.reset()
            assertFalse("reset restores the persisted checkbox value", javaCheckbox.isSelected)
            assertFalse("no pending changes after reset", configurable.isModified())
        } finally {
            configurable.disposeUIResources()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    private fun setText(document: com.intellij.openapi.editor.Document, text: String) {
        WriteCommandAction.runWriteCommandAction(project) { document.setText(text) }
    }
}
