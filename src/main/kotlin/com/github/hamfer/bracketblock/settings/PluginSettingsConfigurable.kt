package com.github.hamfer.bracketblock.settings

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.intellij.openapi.options.Configurable
import java.awt.Color
import javax.swing.JComponent

class PluginSettingsConfigurable : Configurable, Configurable.NoScroll {
    internal var pluginSettingsComponent: PluginSettingsComponent? = null

    private fun toArgbInt(color: Color): Int {
        return (color.alpha shl 24) or (color.red shl 16) or (color.green shl 8) or color.blue
    }

    private fun formatNumber(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
    override fun createComponent(): JComponent? {
        pluginSettingsComponent = PluginSettingsComponent()
        return pluginSettingsComponent!!.getPanel()
    }

    override fun isModified(): Boolean {
        val instance = PluginSettings.getInstance()
        val state = instance.state
        val component = pluginSettingsComponent ?: return false

        val borderColorChanged =
            component.getBorderMode() == BorderMode.SOLID &&
                toArgbInt(component.getBorderColor()) != state.solidBorderColor
        val borderModeChanged = component.getBorderMode() != state.borderMode
        val borderGradientStopsChanged =
            component.getBorderMode() == BorderMode.GRADIENT &&
                component.getBorderGradientStops() != instance.getBorderGradientStops()
        val borderGradientAngleChanged = component.getBorderGradientAngle() != state.borderGradientAngle
        val enableBorderChanged = component.isBorderEnabled() != state.enableBorder
        val enableAnimationChanged = component.isAnimationEnabled() != state.enableAnimation
        val animationSpeedChanged =
            component.getAnimationSpeedScale() != PluginSettingsState.snapAnimationSpeedScale(state.animationSpeedScale)
        val animationCurveChanged = component.getAnimationCurve() != state.animationCurve
        val borderWidthChanged = component.getBorderWidth() != state.borderWidth
        val cornerArcChanged = component.getCornerArc() != state.cornerArc
        val borderStyleChanged = component.getBorderStyle() != state.borderStyle
        val borderDashGapChanged = component.getBorderDashGap() != state.borderDashGap
        val borderDotGapChanged = component.getBorderDotGap() != state.borderDotGap
        val backgroundStartColorChanged =
            component.getBackgroundMode() == BackgroundMode.SOLID &&
                toArgbInt(component.getBackgroundStartColor()) != state.solidBackgroundColor
        val backgroundGradientStopsChanged =
            component.getBackgroundMode() == BackgroundMode.GRADIENT &&
                component.getGradientStops() != instance.getGradientStops()
        val backgroundModeChanged = component.getBackgroundMode() != state.backgroundMode
        val gradientAngleChanged = component.getGradientAngle() != state.gradientAngle
        val enableBackgroundChanged = component.isBackgroundEnabled() != state.enableBackground
        val excludeBracesChanged = component.excludeBracesFromHighlight.isSelected != state.excludeBracesFromHighlight
        val excludeIndentChanged =
            (state.excludeBracesFromHighlight && state.excludeIndentWhenBracesTrimmed) !=
                (component.excludeBracesFromHighlight.isSelected && component.excludeIndentWhenBracesTrimmed.isSelected)
        val onlyMultilineChanged = component.onlyMultilineHighlight.isSelected != state.onlyMultilineHighlight
        val removeEmptyChanged = component.removeHighlightWhenEmpty.isSelected != state.removeHighlightWhenEmpty

        // Compare category checkbox states with the persisted per-category flags.
        val symbolCategoriesChanged = BraceListenerFactory.availableSymbolSettings.any { lang ->
            lang.symbolCategories.any { category ->
                component.categoryCheckBoxes["${lang.languageId}/${category.id}"]?.isSelected !=
                    state.isCategoryEnabled(lang, category.id)
            }
        }

        return borderColorChanged || borderModeChanged || borderGradientStopsChanged || borderGradientAngleChanged ||
            enableBorderChanged || enableAnimationChanged || animationSpeedChanged || animationCurveChanged ||
            borderWidthChanged || cornerArcChanged || borderStyleChanged ||
            borderDashGapChanged || borderDotGapChanged ||
            backgroundStartColorChanged || backgroundGradientStopsChanged ||
            backgroundModeChanged || gradientAngleChanged || enableBackgroundChanged ||
            excludeBracesChanged || excludeIndentChanged || onlyMultilineChanged || removeEmptyChanged || symbolCategoriesChanged
    }

    override fun apply() {
        val instance = PluginSettings.getInstance()
        val state = instance.state
        val component = pluginSettingsComponent!!
        // Set the mode first: which colour field an edit belongs to depends on it.
        state.borderMode = component.getBorderMode()
        state.backgroundMode = component.getBackgroundMode()

        if (state.borderMode == BorderMode.SOLID) {
            instance.setSolidBorderColor(toArgbInt(component.getBorderColor()))
        } else {
            instance.setBorderGradientStops(component.getBorderGradientStops())
        }
        instance.setBorderGradientAngle(component.getBorderGradientAngle())
        state.enableBorder = component.isBorderEnabled()
        state.borderWidth = component.getBorderWidth()
        state.cornerArc = component.getCornerArc()
        state.borderStyle = component.getBorderStyle()
        state.borderDashGap = component.getBorderDashGap()
        state.borderDotGap = component.getBorderDotGap()

        // Gradient stops are persisted by the editors as they are edited; only the
        // solid colour comes from the swatch, and only while solid mode is selected.
        if (state.backgroundMode == BackgroundMode.SOLID) {
            state.solidBackgroundColor = toArgbInt(component.getBackgroundStartColor())
        }
        state.gradientAngle = component.getGradientAngle()
        state.enableBackground = component.isBackgroundEnabled()
        state.enableAnimation = component.isAnimationEnabled()
        state.animationSpeedScale = component.getAnimationSpeedScale()
        state.animationCurve = component.getAnimationCurve()
        state.excludeBracesFromHighlight = component.excludeBracesFromHighlight.isSelected
        state.excludeIndentWhenBracesTrimmed =
            state.excludeBracesFromHighlight && component.excludeIndentWhenBracesTrimmed.isSelected
        state.onlyMultilineHighlight = component.onlyMultilineHighlight.isSelected
        state.removeHighlightWhenEmpty = component.removeHighlightWhenEmpty.isSelected

        // Apply symbol category settings - only persist the enabled state.
        // Languages without a checkbox (plugin not installed) keep their stored flags.
        for ((languageId, _, symbolCategories) in BraceListenerFactory.availableSymbolSettings) {
            for ((categoryId, _) in symbolCategories) {
                val checkbox = component.categoryCheckBoxes["$languageId/$categoryId"] ?: continue
                state.setCategoryEnabled(languageId, categoryId, checkbox.isSelected)
            }
        }

        component.refreshPreview()
        // Repaint open editors so the new colours, border and exclusions show up at once.
        BracketBlockCaretListener.refreshAll()
    }

    override fun reset() {
        val instance = PluginSettings.getInstance()
        val state = instance.state
        val component = pluginSettingsComponent!!
        component.enableBackground.isSelected = state.enableBackground
        component.enableBorder.isSelected = state.enableBorder
        component.enableAnimation.isSelected = state.enableAnimation
        component.setAnimationSpeedScale(state.animationSpeedScale)
        component.setAnimationCurve(state.animationCurve)
        component.borderStyleCombo.selectedItem = state.borderStyle
        component.borderWidthField?.text = formatNumber(state.borderWidth)
        component.cornerArcField?.text = formatNumber(state.cornerArc)
        component.borderDashGapField?.text = formatNumber(state.borderDashGap)
        component.borderDotGapField?.text = formatNumber(state.borderDotGap)
        component.backgroundModeCombo.selectedItem = state.backgroundMode
        component.borderModeCombo.selectedItem = state.borderMode
        // The swatches live in the component, not in the state, so point them at the
        // stored colour for the mode that is now selected.
        component.setBackgroundStartColor(instance.getBackgroundColor())
        component.setBorderColor(instance.getBorderColor())
        component.anglePicker?.setAngle(state.gradientAngle)
        component.borderAnglePicker?.setAngle(state.borderGradientAngle)
        component.excludeBracesFromHighlight.isSelected = state.excludeBracesFromHighlight
        component.excludeIndentWhenBracesTrimmed.isSelected =
            state.excludeBracesFromHighlight && state.excludeIndentWhenBracesTrimmed
        component.excludeIndentWhenBracesTrimmed.isEnabled = state.excludeBracesFromHighlight
        component.onlyMultilineHighlight.isSelected = state.onlyMultilineHighlight
        component.removeHighlightWhenEmpty.isSelected = state.removeHighlightWhenEmpty

        // Reset symbol category checkboxes from the persisted flags
        for (lang in BraceListenerFactory.availableSymbolSettings) {
            for (category in lang.symbolCategories) {
                component.categoryCheckBoxes["${lang.languageId}/${category.id}"]?.isSelected =
                    state.isCategoryEnabled(lang, category.id)
            }
        }
        component.refreshPreview()
        component.resetPreviewText()
    }

    override fun disposeUIResources() {
        pluginSettingsComponent?.dispose()
        pluginSettingsComponent = null
    }

    override fun getDisplayName(): String {
        return "Bracket Block"
    }
}
