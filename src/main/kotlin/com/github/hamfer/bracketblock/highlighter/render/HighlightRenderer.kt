package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.brace.BraceTokenTypes
import com.github.hamfer.bracketblock.settings.AnimationCurve
import com.github.hamfer.bracketblock.settings.BackgroundMode
import com.github.hamfer.bracketblock.settings.BorderMode
import com.github.hamfer.bracketblock.settings.BorderStyle
import com.github.hamfer.bracketblock.settings.GradientStop
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.RangeHighlighter
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.LinearGradientPaint
import java.awt.MultipleGradientPaint
import java.awt.RenderingHints
import java.awt.geom.Path2D

/** Renders the gradient scope highlight using paint lines from HighlightGeometryCalculator. */
class HighlightRenderer(
    private val gradientStops: List<GradientStop>,
    private val borderStart: Color,
    private val borderEnd: Color,
    private val borderWidth: Float,
    private val gradientAngle: Int = 0, // 0=vertical (end at top), 90=horizontal (end at right), 180=vertical (end at bottom), 270=horizontal (end at left)
    private val cornerArc: Float = 6f,
    private val borderGradientStops: List<GradientStop> = emptyList(),
    private val borderMode: BorderMode = BorderMode.SOLID,
    private val borderGradientAngle: Int = 90, // 0=vertical (end at top), 90=horizontal (end at right), 180=vertical (end at bottom), 270=horizontal (end at left)
    private val enableBorder: Boolean = true,
    private val borderStyle: BorderStyle = BorderStyle.SOLID,
    private val borderDashGap: Float = 4f,
    private val borderDotGap: Float = 4f,
    private val enableAnimation: Boolean = true,
    private val animationSpeedScale: Float = 1f,
    private val animationCurve: AnimationCurve = AnimationCurve.EASE_OUT,
    private val stateProvider: () -> PluginSettingsState = { PluginSettings.getInstance().state }
) : CustomHighlighterRenderer {

    private fun intToColor(argb: Int): Color {
        return Color(
            (argb shr 16) and 0xFF,
            (argb shr 8) and 0xFF,
            argb and 0xFF,
            (argb shr 24) and 0xFF
        )
    }

    companion object {
        /**
         * Pixel rectangles a highlight over [startOffset, endOffset) covers right now,
         * one per visual line. Empty when the range holds no highlightable block.
         */
        fun targetRects(
            editor: Editor,
            startOffset: Int,
            endOffset: Int
        ): List<HighlightRect> = targetRects(editor, startOffset, endOffset, PluginSettings.getInstance().state)

        fun targetRects(
            editor: Editor,
            startOffset: Int,
            endOffset: Int,
            settings: PluginSettingsState
        ): List<HighlightRect> {
            val text = editor.document.immutableCharSequence
            val start = startOffset.coerceIn(0, text.length)
            val end = endOffset.coerceIn(start, text.length)
            if (start >= end) return emptyList()
            val bracePair = BracePair(
                BraceTokenTypes.DOUBLE_QUOTE,
                BraceTokenTypes.DOUBLE_QUOTE,
                text.subSequence(start, start + 1).toString(),
                text.subSequence(end - 1, end).toString(),
                start,
                end
            )
            val paintLines = HighlightGeometryCalculator.calculate(editor, bracePair, settings)
            if (paintLines.isEmpty()) return emptyList()
            val lineHeight = editor.lineHeight
            return paintLines.map { line ->
                val y = editor.visualLineToY(line.visualLine).toFloat()
                HighlightRect(line.leftX.toFloat(), y, line.rightX.toFloat(), y + lineHeight)
            }
        }

        /**
         * Builds a renderer from [state]'s colours, border and animation settings.
         * Shared by the block listener and the ghost fade-out so both paint the same
         * style. [stateProvider] is only consulted by [paint] on later repaints.
         */
        fun fromState(
            state: PluginSettingsState,
            stateProvider: () -> PluginSettingsState = { PluginSettings.getInstance().state }
        ): HighlightRenderer {
            val borderColor = Color(state.borderColor, true)
            // Solid mode paints one colour; gradient mode paints the stop list.
            val backgroundStops: List<GradientStop> = when {
                !state.enableBackground -> emptyList()
                state.backgroundMode == BackgroundMode.SOLID ->
                    listOf(GradientStop(0f, state.solidBackgroundColor))
                else -> state.gradientStops.toList()
            }
            val borderGradientStops: List<GradientStop> =
                if (state.borderMode == BorderMode.GRADIENT) state.borderGradientStops.toList() else emptyList()
            return HighlightRenderer(
                gradientStops = backgroundStops,
                borderStart = borderColor,
                borderEnd = borderColor.darker(),
                borderWidth = state.borderWidth,
                gradientAngle = state.gradientAngle,
                cornerArc = state.cornerArc,
                borderGradientStops = borderGradientStops,
                borderMode = state.borderMode,
                borderGradientAngle = state.borderGradientAngle,
                enableBorder = state.enableBorder,
                borderStyle = state.borderStyle,
                borderDashGap = state.borderDashGap,
                borderDotGap = state.borderDotGap,
                enableAnimation = state.enableAnimation,
                animationSpeedScale = state.animationSpeedScale,
                animationCurve = state.animationCurve,
                stateProvider = stateProvider
            )
        }
    }

    override fun paint(editor: Editor, highlighter: RangeHighlighter, g: Graphics) {
        val graphics = g as? Graphics2D ?: return
        val targetRects = targetRects(editor, highlighter.startOffset, highlighter.endOffset, stateProvider())
        if (targetRects.isEmpty()) return

        // Glide from the previously highlighted block when the highlight moves.
        val animator = HighlightAnimator.forEditor(editor)
        val shape = animator.shapeFor(
            key = highlighter.startOffset to highlighter.endOffset,
            target = targetRects,
            enabled = enableAnimation,
            speedScale = animationSpeedScale,
            curve = animationCurve
        )
        paintShape(graphics, shape)
    }

    /**
     * Paints one [HighlightShape]: its background fill and border stroke both follow
     * the contour of the same shape, at its own opacity.
     */
    fun paintShape(graphics: Graphics2D, shape: HighlightShape) {
        if (!shape.isVisible) return
        paintContour(graphics, shape.outline(cornerArc), shape.bounds, shape.alpha)
    }

    /**
     * Paints a highlight shape at [ghostRects] with [alpha] on top of the editor,
     * used while a removed highlight is fading out. The ghost is drawn in the editor
     * content component because no range highlighter exists for it anymore. At
     * [expand] < 1 the shape is morphed part-way from the block toward the editor screen.
     */
    internal fun paintGhost(
        editor: Editor,
        g: Graphics,
        ghostRects: List<HighlightRect>,
        alpha: Float,
        expand: Float = 1f
    ) {
        if (ghostRects.isEmpty() || alpha <= 0f) return
        val graphics = g as? Graphics2D ?: return
        val rects = HighlightShape.ghostRectsAt(ghostRects, HighlightShape.viewportRect(editor), expand)
        paintShape(graphics, HighlightShape(rects, alpha))
    }

    /**
     * Outline of [blockRects] grown toward the editor viewport by [t] (0 = the block's
     * own contour, 1 = the whole editor). Every line rectangle grows toward the
     * viewport, so a multiline block keeps its stepped outline the whole way instead
     * of collapsing into a bounding-box rectangle.
     */
    internal fun morphedContour(editor: Editor, blockRects: List<HighlightRect>, t: Float): Path2D.Float =
        HighlightShape.morphedOutline(editor, blockRects, t, cornerArc)

    /**
     * Paints the frame [contour] filled with the background and stroked with the
     * border, using the shape's [bounds] to place the gradients.
     */
    private fun paintContour(
        graphics: Graphics2D,
        contour: Path2D.Float,
        bounds: HighlightShape.Bounds,
        alpha: Float = 1f
    ) {
        val previousComposite = graphics.composite
        if (alpha < 1f) {
            graphics.composite = java.awt.AlphaComposite.getInstance(
                java.awt.AlphaComposite.SRC_OVER,
                alpha.coerceIn(0f, 1f)
            )
        }
        val oldAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING)
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        try {
            paintBackground(graphics, bounds, contour)
            if (enableBorder) {
                paintBorder(graphics, bounds, contour)
            }
        } finally {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAntialias)
            if (alpha < 1f) graphics.composite = previousComposite
        }
    }

    private fun createGradientPaint(startX: Float, startY: Float, endX: Float, endY: Float): java.awt.Paint {
        if (gradientStops.size >= 2) {
            val fractions = FloatArray(gradientStops.size)
            val colors = arrayOfNulls<Color>(gradientStops.size)
            for (i in gradientStops.indices) {
                fractions[i] = gradientStops[i].position
                colors[i] = intToColor(gradientStops[i].color)
            }
            return LinearGradientPaint(startX, startY, endX, endY, fractions, colors, MultipleGradientPaint.CycleMethod.NO_CYCLE)
        } else if (gradientStops.size == 1) {
            val color = intToColor(gradientStops[0].color)
            return GradientPaint(startX, startY, color, endX, endY, color)
        } else {
            val transparent = Color(0, 0, 0, 0)
            return GradientPaint(startX, startY, transparent, endX, endY, transparent)
        }
    }

    private fun paintBackground(graphics: Graphics2D, bounds: HighlightShape.Bounds, contour: Path2D.Float) {
        val (startX, startY, endX, endY) = gradientEndpoints(bounds, gradientAngle)
        graphics.paint = createGradientPaint(startX, startY, endX, endY)
        graphics.fill(contour)
    }

    private fun paintBorder(graphics: Graphics2D, bounds: HighlightShape.Bounds, contour: Path2D.Float) {
        graphics.stroke = borderStroke()

        val (startX, startY, endX, endY) = gradientEndpoints(bounds, borderGradientAngle)

        // Create border paint based on border mode
        graphics.paint = when (borderMode) {
            BorderMode.GRADIENT -> createBorderGradientPaint(startX, startY, endX, endY)
            BorderMode.SOLID -> GradientPaint(startX, startY, borderStart, endX, endY, borderEnd)
        }

        graphics.draw(contour)
    }

    /**
     * Gradient endpoints across [bounds] along [angle], matching CircularAnglePicker:
     * start colour at the negative direction, end colour at the arrowhead direction.
     * 0° points up, 90° points right.
     */
    private fun gradientEndpoints(bounds: HighlightShape.Bounds, angle: Int): FloatArray {
        val angleRad = Math.toRadians((angle - 90).toDouble())
        val dx = bounds.halfWidth * Math.cos(angleRad)
        val dy = bounds.halfHeight * Math.sin(angleRad)
        return floatArrayOf(
            (bounds.centerX - dx).toFloat(),
            (bounds.centerY - dy).toFloat(),
            (bounds.centerX + dx).toFloat(),
            (bounds.centerY + dy).toFloat()
        )
    }

    /**
     * Stroke for the border contour. Dash lengths grow with [borderWidth] so a pattern
     * stays proportional when the border is made thicker. Gaps are user settings.
     */
    internal fun borderStroke(): BasicStroke {
        val width = borderWidth.coerceAtLeast(0.1f)
        val gaps = floatArrayOf(borderDashGap.coerceAtLeast(0.5f), borderDotGap.coerceAtLeast(0.5f))
        // BasicStroke rejects zero-length dash segments, so a "dot" is a hair-length
        // dash whose round cap turns it into a circle of diameter [width].
        val dot = width * 0.01f
        val dash = when (borderStyle) {
            BorderStyle.SOLID -> null
            // One dash, one gap.
            BorderStyle.DASHED -> floatArrayOf(width * 3f, gaps[0])
            BorderStyle.DOTTED -> floatArrayOf(dot, gaps[1])
            // Dash, gap, dot, gap.
            BorderStyle.DASH_DOT -> floatArrayOf(width * 3f, gaps[0], dot, gaps[1])
            // Longer dashes for a more pronounced broken line.
            BorderStyle.LONG_DASH -> floatArrayOf(width * 8f, gaps[0])
        }
        return if (dash == null) {
            BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        } else {
            BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, dash, 0f)
        }
    }

    private fun createBorderGradientPaint(startX: Float, startY: Float, endX: Float, endY: Float): java.awt.Paint {
        if (borderGradientStops.size >= 2) {
            val fractions = FloatArray(borderGradientStops.size)
            val colors = arrayOfNulls<Color>(borderGradientStops.size)
            for (i in borderGradientStops.indices) {
                fractions[i] = borderGradientStops[i].position
                colors[i] = intToColor(borderGradientStops[i].color)
            }
            return LinearGradientPaint(startX, startY, endX, endY, fractions, colors, MultipleGradientPaint.CycleMethod.NO_CYCLE)
        } else if (borderGradientStops.size == 1) {
            val color = intToColor(borderGradientStops[0].color)
            return GradientPaint(startX, startY, color, endX, endY, color)
        } else {
            val transparent = Color(0, 0, 0, 0)
            return GradientPaint(startX, startY, transparent, endX, endY, transparent)
        }
    }
}
