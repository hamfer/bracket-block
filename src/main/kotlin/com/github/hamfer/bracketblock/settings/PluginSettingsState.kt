package com.github.hamfer.bracketblock.settings

import java.awt.Color
import kotlin.math.roundToInt

/**
 * One toggleable symbol group for a language, e.g. "Parenthesis ( )".
 *
 * Which element-type pairs actually implement a category is the language
 * listener's own business — the settings only ever see this id and label.
 */
data class SymbolCategory(
    val id: String,
    val displayName: String
)

/** The symbol categories one language listener can highlight. Each listener owns one of these. */
data class LanguageSymbolSettings(
    val languageId: String,
    val displayName: String,
    val symbolCategories: List<SymbolCategory>
)

data class GradientStop(
    var position: Float = 0.0f, // 0.0 to 1.0
    var color: Int = 0 // ARGB
) {
    constructor(position: Float, color: Color) : this(position, (color.alpha shl 24) or (color.red shl 16) or (color.green shl 8) or color.blue)
}

enum class BackgroundMode {
    GRADIENT, SOLID
}

enum class BorderMode {
    GRADIENT, SOLID
}

/** Stroke pattern of the highlight border. */
enum class BorderStyle {
    SOLID, DASHED, DOTTED, DASH_DOT, LONG_DASH
}

/**
 * Easing applied to the progress of a moving highlight.
 * [transform] maps linear progress 0..1 to eased progress 0..1.
 */
enum class AnimationCurve(val displayName: String) {
    LINEAR("Linear"),
    EASE_IN("Ease in"),
    EASE_OUT("Ease out"),
    EASE_IN_OUT("Ease in-out");

    fun transform(progress: Double): Double {
        val t = progress.coerceIn(0.0, 1.0)
        return when (this) {
            LINEAR -> t
            EASE_IN -> t * t * t
            EASE_OUT -> {
                val inv = 1.0 - t
                1.0 - inv * inv * inv
            }
            EASE_IN_OUT -> {
                if (t < 0.5) {
                    4.0 * t * t * t
                } else {
                    val inv = -2.0 * t + 2.0
                    1.0 - (inv * inv * inv) / 2.0
                }
            }
        }
    }
}

data class PluginSettingsState(
    // Border gradient mode defaults
    var borderGradientStops: MutableList<GradientStop> = mutableListOf(
        GradientStop(0.0f, 0xFFFFFFFF.toInt()), // White 100% at start
        GradientStop(1.0f, 0x80FFFFFF.toInt())  // White 50% at end
    ),
    var borderMode: BorderMode = BorderMode.SOLID,
    var borderGradientAngle: Int = 90, // 0=vertical (end at top), 90=horizontal (end at right), 180=vertical (end at bottom), 270=horizontal (end at left)
    // Border shape and stroke
    var enableBorder: Boolean = true,
    var borderWidth: Float = 1.5f,
    var cornerArc: Float = 6f,
    var borderStyle: BorderStyle = BorderStyle.SOLID,
    var borderDashGap: Float = 4f,
    var borderDotGap: Float = 4f,
    // Border solid mode default
    var solidBorderColor: Int = 0xFFFFFFFF.toInt(), // White, fully opaque
    // Background solid mode defaults
    var solidBackgroundColor: Int = 0x10FFFFFF.toInt(),
    // Background gradient mode defaults - using stops instead of start/end
    var gradientStops: MutableList<GradientStop> = mutableListOf(
        GradientStop(0.0f, 0x20FFFFFF.toInt()), // White 12.5% at start
        GradientStop(1.0f, 0x05FFFFFF.toInt())  // White 2% at end
    ),
    var backgroundMode: BackgroundMode = BackgroundMode.SOLID,
    var gradientAngle: Int = 90, // 0=vertical (end at top), 90=horizontal (end at right), 180=vertical (end at bottom), 270=horizontal (end at left)
    var enableBackground: Boolean = false,
    // Animate the highlight (border and background) when the caret moves it to another block.
    var enableAnimation: Boolean = true,
    // Animation speed multiplier; higher is faster. Snapped to 0.1 steps in 0.1..3.
    var animationSpeedScale: Float = 1f,
    // Easing curve applied to the glide progress.
    var animationCurve: AnimationCurve = AnimationCurve.EASE_OUT,
    var excludeBracesFromHighlight: Boolean = false,
    var excludeIndentWhenBracesTrimmed: Boolean = false,
    // Highlight filters: decide whether a matched pair gets a highlight at all.
    // Off by default, so every matched pair is highlighted as before.
    var onlyMultilineHighlight: Boolean = false,
    var removeHighlightWhenEmpty: Boolean = false,
    // Persist one enabled flag per symbol category: languageId -> categoryId -> enabled
    var languageSymbolsEnabled: MutableMap<String, MutableMap<String, Boolean>> = mutableMapOf()
) {
    // Backward compatibility properties for backgroundColor/backgroundEndColor
    // These delegate to solidBackgroundColor/first-last gradientStops
    var backgroundColor: Int
        get() = when (backgroundMode) {
            BackgroundMode.SOLID -> solidBackgroundColor
            BackgroundMode.GRADIENT -> gradientStops.firstOrNull()?.color ?: 0
        }
        set(value) {
            when (backgroundMode) {
                BackgroundMode.SOLID -> solidBackgroundColor = value
                BackgroundMode.GRADIENT -> {
                    if (gradientStops.isNotEmpty()) {
                        gradientStops[0] = gradientStops[0].copy(color = value)
                    }
                }
            }
        }

    var backgroundEndColor: Int
        get() = gradientStops.lastOrNull()?.color ?: 0
        set(value) {
            if (gradientStops.isNotEmpty()) {
                gradientStops[gradientStops.lastIndex] = gradientStops.last().copy(color = value)
            }
        }

    // Backward compatibility for borderColor - delegates to solidBorderColor/borderGradientStops
    var borderColor: Int
        get() = when (borderMode) {
            BorderMode.SOLID -> solidBorderColor
            BorderMode.GRADIENT -> borderGradientStops.firstOrNull()?.color ?: 0
        }
        set(value) {
            when (borderMode) {
                BorderMode.SOLID -> solidBorderColor = value
                BorderMode.GRADIENT -> {
                    if (borderGradientStops.isNotEmpty()) {
                        borderGradientStops[0] = borderGradientStops[0].copy(color = value)
                    }
                }
            }
        }

    /** A category is enabled unless the user explicitly turned it off. */
    fun isCategoryEnabled(settings: LanguageSymbolSettings, categoryId: String): Boolean {
        return languageSymbolsEnabled[settings.languageId]?.get(categoryId) ?: true
    }

    /**
     * Whether a matched pair may be highlighted at all.
     *
     * [startLine] and [endLine] are the document lines of the opening and closing
     * braces; [bodyEmpty] says nothing at all sits between them (whitespace counts as
     * content). Both filters are off by default, so this only ever rejects a pair when
     * the user asked for it.
     */
    fun allowsHighlight(startLine: Int, endLine: Int, bodyEmpty: Boolean): Boolean {
        if (onlyMultilineHighlight && startLine == endLine) return false
        if (removeHighlightWhenEmpty && bodyEmpty) return false
        return true
    }

    fun setCategoryEnabled(languageId: String, categoryId: String, enabled: Boolean) {
        languageSymbolsEnabled.getOrPut(languageId) { mutableMapOf() }[categoryId] = enabled
    }

    /** Ids of every category the user has left enabled for this language. */
    fun getEnabledCategoryIds(settings: LanguageSymbolSettings): Set<String> {
        return settings.symbolCategories.asSequence()
            .filter { isCategoryEnabled(settings, it.id) }
            .map { it.id }
            .toHashSet()
    }

    companion object {
        const val MIN_ANIMATION_SPEED_SCALE = 0.1f
        const val MAX_ANIMATION_SPEED_SCALE = 3f

        /** Slider positions per 1x, i.e. one step per 0.1x. */
        const val ANIMATION_SPEED_STEPS_PER_UNIT = 10

        /** Slider position range: 1 = 0.1x, 30 = 3x. */
        val MIN_ANIMATION_SPEED_STEPS = (MIN_ANIMATION_SPEED_SCALE * ANIMATION_SPEED_STEPS_PER_UNIT).roundToInt()
        val MAX_ANIMATION_SPEED_STEPS = (MAX_ANIMATION_SPEED_SCALE * ANIMATION_SPEED_STEPS_PER_UNIT).roundToInt()

        /** Every selectable animation speed: 0.1x, 0.2x, ... 3x. */
        val ANIMATION_SPEED_SCALES: List<Float> by lazy {
            (MIN_ANIMATION_SPEED_STEPS..MAX_ANIMATION_SPEED_STEPS)
                .map { it / ANIMATION_SPEED_STEPS_PER_UNIT.toFloat() }
        }

        /** Clamps [scale] to 0.1x..3x and snaps it to the nearest 0.1 step. */
        fun snapAnimationSpeedScale(scale: Float): Float {
            if (scale.isNaN()) return 1f
            val steps = (scale.coerceIn(MIN_ANIMATION_SPEED_SCALE, MAX_ANIMATION_SPEED_SCALE) *
                ANIMATION_SPEED_STEPS_PER_UNIT).roundToInt()
            return steps.coerceIn(MIN_ANIMATION_SPEED_STEPS, MAX_ANIMATION_SPEED_STEPS) /
                ANIMATION_SPEED_STEPS_PER_UNIT.toFloat()
        }

        /** Slider position for [scale], snapped to the nearest 0.1x step. */
        fun animationSpeedSteps(scale: Float): Int =
            (snapAnimationSpeedScale(scale) * ANIMATION_SPEED_STEPS_PER_UNIT).roundToInt()

        /** Speed for a slider position, snapped into range. */
        fun animationSpeedFromSteps(steps: Int): Float =
            snapAnimationSpeedScale(steps / ANIMATION_SPEED_STEPS_PER_UNIT.toFloat())
    }
}
