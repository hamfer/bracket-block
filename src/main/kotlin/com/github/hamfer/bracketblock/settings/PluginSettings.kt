package com.github.hamfer.bracketblock.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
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
        return this.state
    }

    override fun loadState(state: PluginSettingsState) {
        this.state = state
    }

    fun setBorderColor(color: Int) {
        getState().borderColor = color
    }

    fun getBorderColor(): Color {
        return intToColor(getState().borderColor)
    }

    fun setSolidBorderColor(color: Int) {
        getState().solidBorderColor = color
    }

    fun getBorderGradientStops(): List<GradientStop> {
        return getState().borderGradientStops.toList()
    }

    fun setBorderGradientStops(stops: List<GradientStop>) {
        getState().borderGradientStops.clear()
        getState().borderGradientStops.addAll(stops)
    }

    fun setBorderGradientAngle(angle: Int) {
        getState().borderGradientAngle = angle.coerceIn(0, 359)
    }

    fun getBorderGradientAngle(): Int {
        return getState().borderGradientAngle
    }

    fun setBackgroundColor(color: Int) {
        getState().backgroundColor = color
    }

    fun getBackgroundColor(): Color {
        return intToColor(getState().backgroundColor)
    }

    fun setBackgroundEndColor(color: Int) {
        getState().backgroundEndColor = color
    }

    fun getBackgroundEndColor(): Color {
        return intToColor(getState().backgroundEndColor)
    }

    fun getGradientStops(): List<GradientStop> {
        return getState().gradientStops.toList()
    }

    fun setGradientStops(stops: List<GradientStop>) {
        getState().gradientStops.clear()
        getState().gradientStops.addAll(stops)
    }

    private fun intToColor(argb: Int): Color {
        return Color(
            (argb shr 16) and 0xFF,
            (argb shr 8) and 0xFF,
            argb and 0xFF,
            (argb shr 24) and 0xFF
        )
    }
}
