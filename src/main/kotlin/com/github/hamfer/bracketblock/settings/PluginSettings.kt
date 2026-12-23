package com.github.hamfer.bracketblock.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.ui.JBColor
import java.awt.Color

@Service
@State(
    name = "BracketBlockSetting", storages = [Storage("bracket-block.xml")]
)
class PluginSettings private constructor() : PersistentStateComponent<PluginSettingsState> {
    companion object {
        fun getInstance(): PluginSettings {
            return ApplicationManager.getApplication().getService(PluginSettings::class.java)
        }
    }

    private var state = PluginSettingsState()

    override fun getState(): PluginSettingsState {
        return state
    }

    override fun loadState(state: PluginSettingsState) {
        this.state = state
    }

    fun getBorderColor(): Color {
        return intToColor(state.borderColor)
    }

    fun setSolidBorderColor(color: Int) {
        state.solidBorderColor = color
    }

    fun getBorderGradientStops(): List<GradientStop> {
        return state.borderGradientStops.toList()
    }

    fun setBorderGradientStops(stops: List<GradientStop>) {
        state.borderGradientStops.clear()
        state.borderGradientStops.addAll(stops)
    }

    fun setBorderGradientAngle(angle: Int) {
        state.borderGradientAngle = angle.coerceIn(0, 359)
    }

    fun getBackgroundColor(): Color {
        return intToColor(state.backgroundColor)
    }

    fun getGradientStops(): List<GradientStop> {
        return state.gradientStops.toList()
    }

    fun setGradientStops(stops: List<GradientStop>) {
        state.gradientStops.clear()
        state.gradientStops.addAll(stops)
    }

    private fun intToColor(argb: Int): Color {
        return JBColor(
            Color((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, (argb shr 24) and 0xFF),
            Color((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, (argb shr 24) and 0xFF)
        )
    }
}
