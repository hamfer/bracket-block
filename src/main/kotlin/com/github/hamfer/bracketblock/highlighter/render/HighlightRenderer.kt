package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.brace.BracePair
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
import com.intellij.ui.JBColor
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.LinearGradientPaint
import java.awt.MultipleGradientPaint
import java.awt.RenderingHints
import java.awt.geom.Path2D
import kotlin.math.cos
import kotlin.math.sin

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

    /** Category of the pair this renderer paints; set after construction to keep ctor ABI stable. */
    var categoryId: String? = null

    private fun intToColor(argb: Int): Color {
        return JBColor(
            Color((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, (argb shr 24) and 0xFF),
            Color((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, (argb shr 24) and 0xFF)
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

        private var lastRectKey: Any? = null
        private var lastRectValue: List<HighlightRect> = emptyList()
        private var lastBoundsKey: Any? = null
        private var lastBoundsValue: HighlightShape.Bounds? = null

        /**
         * Cached [targetRects]. Highlighting computes the same block geometry several
         * times per caret move (listener prepare + caret listener prepare + repaint);
         * for a huge block each scan walks thousands of visual lines.
         */
        private fun targetRects(editor: Editor, startOffset: Int, endOffset: Int, settings: PluginSettingsState): List<HighlightRect> =
            targetRects(editor, startOffset, endOffset, settings, null as BracePair?)

        fun targetRects(
            editor: Editor,
            startOffset: Int,
            endOffset: Int,
            settings: PluginSettingsState,
            categoryId: String?
        ): List<HighlightRect> {
            val key = listOf(
                editor.document,
                editor.document.modificationStamp,
                startOffset,
                endOffset,
                settings.hashCode(),
                categoryId,
                editor.lineHeight,
                editor.contentComponent.insets.left
            )
            if (key == lastRectKey) return lastRectValue
            val rects = computeTargetRects(editor, startOffset, endOffset, effectiveSettings(settings, categoryId), null)
            lastRectKey = key
            lastRectValue = rects
            return rects
        }

        fun targetRects(
            editor: Editor,
            startOffset: Int,
            endOffset: Int,
            settings: PluginSettingsState,
            bracePair: BracePair?
        ): List<HighlightRect> {
            val key = listOf(
                editor.document,
                editor.document.modificationStamp,
                startOffset,
                endOffset,
                settings.hashCode(),
                bracePair?.categoryId,
                editor.lineHeight,
                editor.contentComponent.insets.left
            )
            if (key == lastRectKey) return lastRectValue
            val rects = computeTargetRects(editor, startOffset, endOffset, settings, bracePair)
            lastRectKey = key
            lastRectValue = rects
            return rects
        }

        /** Cached bounding box of [rects], scanning the list only when it changes. */
        fun boundsOf(rects: List<HighlightRect>): HighlightShape.Bounds? {
            if (rects.isEmpty()) return null
            if (lastBoundsKey === rects) return lastBoundsValue
            val bounds = HighlightShape.Bounds(
                left = rects.minOf { it.left },
                top = rects.minOf { it.top },
                right = rects.maxOf { it.right },
                bottom = rects.maxOf { it.bottom }
            )
            lastBoundsKey = rects
            lastBoundsValue = bounds
            return bounds
        }

        private fun computeTargetRects(
            editor: Editor,
            startOffset: Int,
            endOffset: Int,
            settings: PluginSettingsState,
            bracePair: BracePair?
        ): List<HighlightRect> {
            val text = editor.document.immutableCharSequence
            val start = startOffset.coerceIn(0, text.length)
            val end = endOffset.coerceIn(start, text.length)
            if (start >= end) return emptyList()
            val pair = bracePair ?: BracePair(
                text.subSequence(start, start + 1).toString(),
                text.subSequence(end - 1, end).toString(),
                start,
                end
            )
            val effective = effectiveSettings(settings, pair.categoryId)
            val paintLines = HighlightGeometryCalculator.calculate(
                editor.document, start, end, effective,
                HighlightGeometryCalculator.editorGeometry(editor),
                pair.leftBrace.text, pair.rightBrace.text
            )
            if (paintLines.isEmpty()) return emptyList()
            val lineHeight = editor.lineHeight
            return paintLines.map { line ->
                val y = editor.visualLineToY(line.visualLine).toFloat()
                HighlightRect(line.leftX.toFloat(), y, line.rightX.toFloat(), y + lineHeight)
            }
        }

        /** Effective settings; xml_body follows the user's exclude toggle like any other category. */
        private fun effectiveSettings(settings: PluginSettingsState, categoryId: String?): PluginSettingsState = settings

        /** Drops cached geometry (called on plugin unload so no document references survive). */
        internal fun clearCaches() {
            lastRectKey = null
            lastRectValue = emptyList()
            lastBoundsKey = null
            lastBoundsValue = null
        }

        /**
         * Builds a renderer from [state]'s colours, border and animation settings.
         * Shared by the block listener and the ghost fade-out so both paint the same
         * style. [stateProvider] is only consulted by [paint] on later repaints.
         */
        fun fromState(
            state: PluginSettingsState,
            stateProvider: () -> PluginSettingsState = { PluginSettings.getInstance().state },
            categoryId: String? = null
        ): HighlightRenderer {
            val borderColor = JBColor(Color(state.borderColor, true), Color(state.borderColor, true))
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
            ).also { it.categoryId = categoryId }
        }
    }

    override fun paint(editor: Editor, highlighter: RangeHighlighter, g: Graphics) {
        val graphics = g as? Graphics2D ?: return
        val animator = HighlightAnimator.forEditor(editor)
        val key = highlighter.startOffset to highlighter.endOffset
        // Reuse the cached target geometry when the document/settings/range did not
        // change; scrolling repaints call this method many times per second and a full
        // geometry scan over a 10k-line block on every repaint is what makes scrolling lag.
        val targetRects = targetRects(
            editor, highlighter.startOffset, highlighter.endOffset,
            stateProvider(), categoryId
        )
        if (targetRects.isEmpty()) return

        val shape = animator.shapeFor(
            key = key,
            target = targetRects,
            enabled = enableAnimation,
            speedScale = animationSpeedScale,
            curve = animationCurve
        )
        if (!shape.isVisible) return

        // Paint only the part of the shape that intersects the area being painted.
        // A highlight can span the entire 10k-line file; its contour would otherwise
        // carry thousands of off-screen segments through Java2D on every scroll tick.
        // The graphics clip is the paint region: the viewport while scrolling, and
        // the single line's rect while the IDE paints a sticky line. It is already in
        // content coordinates because the editor translated the canvas by the clip.
        val visible = paintRegion(editor, graphics)
        if (visible != null) {
            val bounds = boundsOfCached(shape)
            if (shape.rects.first().top >= visible.top && shape.rects.last().bottom <= visible.bottom) {
                // Entire shape is on screen: no clipping work or outline split needed.
                paintShape(graphics, shape, bounds)
                return
            }
            val visibleShape = clippedShapeCached(shape, visible, bounds)
            if (!visibleShape.isVisible) return
            val uniform = isUniformContour(visibleShape)
            if (uniform && canSkipBorder(visible, bounds, visibleShape)) {
                paintBackgroundRects(graphics, visibleShape, bounds, visible)
            } else if (uniform) {
                paintUniformBlock(graphics, visibleShape, bounds, visible)
            } else {
                paintShape(graphics, visibleShape, bounds)
            }
        } else {
            paintShape(graphics, shape)
        }
    }

    /** Identity key: the rects list is checked by reference so cache lookups stay O(1) on 10k-row shapes. */
    private class ClipKey(
        val rects: List<HighlightRect>,
        val viewport: HighlightRect,
        val alpha: Float
    ) {
        override fun equals(other: Any?): Boolean =
            other is ClipKey && rects === other.rects && viewport == other.viewport && alpha == other.alpha

        override fun hashCode(): Int {
            var result = System.identityHashCode(rects)
            result = 31 * result + viewport.hashCode()
            result = 31 * result + alpha.hashCode()
            return result
        }
    }

    private class OutlineKey(val rects: List<HighlightRect>, val arc: Float) {
        override fun equals(other: Any?): Boolean =
            other is OutlineKey && rects === other.rects && arc == other.arc

        override fun hashCode(): Int = 31 * System.identityHashCode(rects) + arc.hashCode()
    }

    private val clipCache = object : LinkedHashMap<ClipKey, HighlightShape>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ClipKey, HighlightShape>?) = size > 24
    }
    private val outlineCache = object : LinkedHashMap<OutlineKey, Path2D.Float>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<OutlineKey, Path2D.Float>?) = size > 24
    }

    private fun clippedShapeCached(shape: HighlightShape, viewport: HighlightRect, fullBounds: HighlightShape.Bounds): HighlightShape {
        val key = ClipKey(shape.rects, viewport, shape.alpha)
        clipCache[key]?.let { return it }
        val clipped = clipPreservingContour(shape, viewport, fullBounds)
        clipCache[key] = clipped
        return clipped
    }

    /**
     * Keeps only the rows that intersect [viewport], but preserves the block's real
     * contour at the clip edges. Rows omitted above/below are replaced by one synthetic
     * row taking the neighboring omitted row's left/right edge, so the step border
     * between adjacent lines is still drawn where the clip boundary lands on a row
     * boundary, and no fake horizontal border appears where the block continues.
     * The kept rows keep their full heights (they intersect the viewport) so a clip
     * cutting inside a row cannot move that row's real edge into the painted region.
     */
    private fun clipPreservingContour(
        shape: HighlightShape,
        viewport: HighlightRect,
        fullBounds: HighlightShape.Bounds
    ): HighlightShape {
        val rows = shape.rects
        if (rows.isEmpty()) return shape
        // Rows are ordered by visual line, so their bottoms are non-decreasing:
        // find the first row that reaches into the viewport by binary search instead
        // of scanning the whole (possibly 10k-row) stack on every scroll frame.
        var low = 0
        var high = rows.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (rows[mid].bottom <= viewport.top) low = mid + 1 else high = mid
        }
        var firstIndex = -1
        var lastIndex = -1
        var index = low
        while (index < rows.size) {
            val rect = rows[index]
            if (rect.top >= viewport.bottom) break
            if (rect.height > 0.5f && rect.width > 0.5f) {
                if (firstIndex < 0) firstIndex = index
                lastIndex = index
            }
            index++
        }
        if (firstIndex < 0) {
            // All intersecting rows were degenerate; keep the old fallback behavior
            // only when no valid row exists in the whole stack.
            if (rows.any { it.height > 0.5f && it.width > 0.5f }) {
                return HighlightShape(emptyList(), shape.alpha)
            }
            return clipPreservingContourUnfiltered(shape, viewport, fullBounds)
        }
        val previousIndex = previousValidRow(rows, firstIndex)
        val nextIndex = nextValidRow(rows, lastIndex)
        val result = ArrayList<HighlightRect>(lastIndex - firstIndex + 3)
        if (previousIndex >= 0) {
            val previous = rows[previousIndex]
            result.add(HighlightRect(previous.left, fullBounds.top, previous.right, rows[firstIndex].top))
        }
        for (i in firstIndex..lastIndex) {
            val rect = rows[i]
            if (rect.height > 0.5f && rect.width > 0.5f) result.add(rect)
        }
        if (nextIndex >= 0) {
            val next = rows[nextIndex]
            result.add(HighlightRect(next.left, rows[lastIndex].bottom, next.right, fullBounds.bottom))
        }
        return HighlightShape(result, shape.alpha)
    }

    private fun previousValidRow(rows: List<HighlightRect>, from: Int): Int {
        var i = from - 1
        while (i >= 0) {
            val rect = rows[i]
            if (rect.height > 0.5f && rect.width > 0.5f) return i
            i--
        }
        return -1
    }

    private fun nextValidRow(rows: List<HighlightRect>, from: Int): Int {
        var i = from + 1
        while (i < rows.size) {
            val rect = rows[i]
            if (rect.height > 0.5f && rect.width > 0.5f) return i
            i++
        }
        return -1
    }

    private fun clipPreservingContourUnfiltered(
        shape: HighlightShape,
        viewport: HighlightRect,
        fullBounds: HighlightShape.Bounds
    ): HighlightShape {
        val rows = shape.rects
        var firstIndex = -1
        var lastIndex = -1
        for (index in rows.indices) {
            val rect = rows[index]
            if (rect.bottom <= viewport.top || rect.top >= viewport.bottom) continue
            if (firstIndex < 0) firstIndex = index
            lastIndex = index
        }
        if (firstIndex < 0) return HighlightShape(emptyList(), shape.alpha)
        val result = ArrayList<HighlightRect>(lastIndex - firstIndex + 3)
        if (firstIndex > 0) {
            val previous = rows[firstIndex - 1]
            result.add(HighlightRect(previous.left, fullBounds.top, previous.right, rows[firstIndex].top))
        }
        for (index in firstIndex..lastIndex) result.add(rows[index])
        if (lastIndex < rows.lastIndex) {
            val next = rows[lastIndex + 1]
            result.add(HighlightRect(next.left, rows[lastIndex].bottom, next.right, fullBounds.bottom))
        }
        return HighlightShape(result, shape.alpha)
    }

    private fun boundsOfCached(shape: HighlightShape): HighlightShape.Bounds {
        boundsOf(shape.rects)?.let { return it }
        return shape.bounds
    }

    /**
     * True when the painted clip lies strictly inside a uniform block contour, so the
     * border (side edges at the block's left/right plus top/bottom edges far outside
     * the clip) cannot touch the paint region. Interior indent steps would draw
     * horizontal border segments inside the clip, so a non-uniform left/right keeps
     * the border paint.
     */
    private fun canSkipBorder(visible: HighlightRect, bounds: HighlightShape.Bounds, shape: HighlightShape): Boolean {
        if (!enableBorder) return false
        val margin = borderWidth + 2f
        if (visible.left <= bounds.left + margin || visible.right >= bounds.right - margin) return false
        if (visible.top <= bounds.top + margin || visible.bottom >= bounds.bottom - margin) return false
        val rows = shape.rects
        if (rows.isEmpty()) return false
        val first = rows[0]
        val last = rows[rows.size - 1]
        // Synthetic edge rows stretch to the full bounds; their inner edge is the one
        // that matters. Require every row to share the same left/right edge.
        for (i in 1 until rows.size) {
            val r = rows[i]
            if (r.left != first.left || r.right != first.right) return false
        }
        if (rows.size == 1) return first.left == last.left && first.right == last.right
        return true
    }

    private fun isUniformContour(shape: HighlightShape): Boolean {
        val rows = shape.rects
        if (rows.isEmpty()) return true
        val first = rows[0]
        for (i in 1 until rows.size) {
            val r = rows[i]
            if (r.left != first.left || r.right != first.right) return false
        }
        return true
    }

    private fun paintBackgroundRects(graphics: Graphics2D, shape: HighlightShape, bounds: HighlightShape.Bounds, visible: HighlightRect) {
        if (!shape.isVisible || gradientStops.isEmpty()) return
        val paint = backgroundPaint(bounds)
        val previousComposite = graphics.composite
        if (shape.alpha < 1f) {
            graphics.composite = java.awt.AlphaComposite.getInstance(
                java.awt.AlphaComposite.SRC_OVER,
                shape.alpha.coerceIn(0f, 1f)
            )
        }
        try {
            graphics.paint = paint
            if (isUniformContour(shape)) {
                val rect = shape.rects[0]
                val top = maxOf(shape.rects[0].top, visible.top)
                val bottom = minOf(shape.rects[shape.rects.size - 1].bottom, visible.bottom)
                if (bottom > top) {
                    graphics.fill(java.awt.geom.Rectangle2D.Float(rect.left, top, rect.width, bottom - top))
                }
            } else {
                for (rect in shape.rects) {
                    graphics.fill(java.awt.geom.Rectangle2D.Float(rect.left, rect.top, rect.width, rect.height))
                }
            }
        } finally {
            if (shape.alpha < 1f) graphics.composite = previousComposite
        }
    }

    private fun paintUniformBlock(graphics: Graphics2D, shape: HighlightShape, bounds: HighlightShape.Bounds, visible: HighlightRect) {
        if (!shape.isVisible) return
        if (gradientStops.isNotEmpty()) paintBackgroundRects(graphics, shape, bounds, visible)
        if (enableBorder) {
            val previousComposite = graphics.composite
            if (shape.alpha < 1f) {
                graphics.composite = java.awt.AlphaComposite.getInstance(
                    java.awt.AlphaComposite.SRC_OVER,
                    shape.alpha.coerceIn(0f, 1f)
                )
            }
            val oldAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING)
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            try {
                paintBorder(graphics, bounds, outlineFor(shape))
            } finally {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAntialias)
                if (shape.alpha < 1f) graphics.composite = previousComposite
            }
        }
    }

    private fun paintBackgroundOnly(graphics: Graphics2D, shape: HighlightShape, bounds: HighlightShape.Bounds) {
        if (!shape.isVisible) return
        val contour = outlineFor(shape)
        val previousComposite = graphics.composite
        if (shape.alpha < 1f) {
            graphics.composite = java.awt.AlphaComposite.getInstance(
                java.awt.AlphaComposite.SRC_OVER,
                shape.alpha.coerceIn(0f, 1f)
            )
        }
        try {
            paintBackground(graphics, bounds, contour)
        } finally {
            if (shape.alpha < 1f) graphics.composite = previousComposite
        }
    }

    /**
     * Area this paint call covers: the graphics clip when set, else the viewport.
     * The graphics clip is always the region actually being drawn: the editor sets
     * it to the viewport while scrolling, and StickyLineComponent sets it to the
     * stuck line's content rect (which may lie above the viewport, or overlap it
     * while the line is still visible behind the sticky panel). Preferring the
     * viewport whenever the two overlapped made sticky painting fall back to the
     * viewport rect, so its borders landed inside the sticky-line band.
     */
    private fun paintRegion(editor: Editor, graphics: Graphics2D): HighlightRect? =
        paintRegionFor(visibleViewportRect(editor), graphics.clipBounds)

    private fun paintRegionFor(viewport: HighlightRect?, clipBounds: java.awt.Rectangle?): HighlightRect? {
        if (clipBounds == null || clipBounds.width <= 0 || clipBounds.height <= 0) return viewport
        return HighlightRect(
            clipBounds.x.toFloat(),
            clipBounds.y.toFloat(),
            (clipBounds.x + clipBounds.width).toFloat(),
            (clipBounds.y + clipBounds.height).toFloat()
        )
    }

    private fun visibleViewportRect(editor: Editor): HighlightRect? {
        val visibleArea = editor.contentComponent.visibleRect ?: return null
        if (visibleArea.width <= 0 || visibleArea.height <= 0) return null
        val x = visibleArea.x.coerceAtLeast(0).toFloat()
        val y = visibleArea.y.coerceAtLeast(0).toFloat()
        val w = visibleArea.width.toFloat()
        val h = visibleArea.height.toFloat()
        return HighlightRect(x, y, x + w, y + h)
    }

    /**
     * Paints one [HighlightShape]: its background fill and border stroke both follow
     * the contour of the same shape, at its own opacity.
     */
    fun paintShape(graphics: Graphics2D, shape: HighlightShape) {
        if (!shape.isVisible) return
        paintContour(graphics, shape.outlineCached(cornerArc), shape.bounds, shape.alpha)
    }

    /**
     * Paints [shape] using the bounds of the full (unclipped) shape, so gradients stay
     * anchored to the real block when the painted rectangle stack was clipped to the
     * visible viewport. Caches the contour per [HighlightShape.rects] identity so
     * scrolling a huge highlight does not rebuild a 10k-line Path2D every frame.
     */
    private fun paintShape(graphics: Graphics2D, shape: HighlightShape, fullBounds: HighlightShape.Bounds) {
        if (!shape.isVisible) return
        paintContour(graphics, outlineFor(shape), fullBounds, shape.alpha)
    }

    private fun outlineFor(shape: HighlightShape): Path2D.Float {
        val key = OutlineKey(shape.rects, cornerArc)
        outlineCache[key]?.let { return it }
        val built = shape.outline(cornerArc)
        outlineCache[key] = built
        return built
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
            val transparent = JBColor(Color(0, 0, 0, 0), Color(0, 0, 0, 0))
            return GradientPaint(startX, startY, transparent, endX, endY, transparent)
        }
    }

    private var cachedStroke: BasicStroke? = null
    private var cachedStrokeKey: Any? = null

    private fun strokeCached(): BasicStroke {
        val key = listOf(borderWidth, borderStyle, borderDashGap, borderDotGap)
        if (key == cachedStrokeKey) return cachedStroke!!
        val stroke = borderStroke()
        cachedStrokeKey = key
        cachedStroke = stroke
        return stroke
    }

    private var cachedBackgroundPaint: java.awt.Paint? = null
    private var cachedBackgroundKey: Any? = null
    private var cachedBorderPaint: java.awt.Paint? = null
    private var cachedBorderKey: Any? = null

    private fun backgroundPaint(bounds: HighlightShape.Bounds): java.awt.Paint {
        val key = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom, gradientAngle)
        val cached = cachedBackgroundPaint
        if (cached != null && key == cachedBackgroundKey) return cached
        val paint = if (gradientStops.size == 1) {
            intToColor(gradientStops[0].color)
        } else {
            val (startX, startY, endX, endY) = gradientEndpoints(bounds, gradientAngle)
            createGradientPaint(startX, startY, endX, endY)
        }
        cachedBackgroundKey = key
        cachedBackgroundPaint = paint
        return paint
    }

    private fun borderPaint(bounds: HighlightShape.Bounds): java.awt.Paint {
        val key = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom, borderGradientAngle, borderMode)
        val cached = cachedBorderPaint
        if (cached != null && key == cachedBorderKey) return cached
        val paint = if (borderMode == BorderMode.SOLID && borderStart == borderEnd) {
            borderStart
        } else {
            val (startX, startY, endX, endY) = gradientEndpoints(bounds, borderGradientAngle)
            when (borderMode) {
                BorderMode.GRADIENT -> createBorderGradientPaint(startX, startY, endX, endY)
                BorderMode.SOLID -> GradientPaint(startX, startY, borderStart, endX, endY, borderEnd)
            }
        }
        cachedBorderKey = key
        cachedBorderPaint = paint
        return paint
    }

    private fun paintBackground(graphics: Graphics2D, bounds: HighlightShape.Bounds, contour: Path2D.Float) {
        graphics.paint = backgroundPaint(bounds)
        graphics.fill(contour)
    }

    private fun paintBorder(graphics: Graphics2D, bounds: HighlightShape.Bounds, contour: Path2D.Float) {
        graphics.stroke = strokeCached()
        graphics.paint = borderPaint(bounds)
        graphics.draw(contour)
    }

    /**
     * Gradient endpoints across [bounds] along [angle], matching CircularAnglePicker:
     * start colour at the negative direction, end colour at the arrowhead direction.
     * 0° points up, 90° points right.
     */
    private fun gradientEndpoints(bounds: HighlightShape.Bounds, angle: Int): FloatArray {
        val angleRad = Math.toRadians((angle - 90).toDouble())
        val dx = bounds.halfWidth * cos(angleRad)
        val dy = bounds.halfHeight * sin(angleRad)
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
            val transparent = JBColor(Color(0, 0, 0, 0), Color(0, 0, 0, 0))
            return GradientPaint(startX, startY, transparent, endX, endY, transparent)
        }
    }
}
