package com.github.hamfer.bracketblock.highlighter.render

import com.intellij.openapi.editor.Editor
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import kotlin.math.round

/**
 * One frame of a highlight: the stack of per-line rectangles and the opacity they
 * are painted at. Background and border both come from [outline], a single contour
 * around [rects], so they always move and reshape together as one object.
 *
 * Instances are immutable snapshots. The companion builds morphed shapes (entrance
 * from empty, ghost fade-out, glide between blocks); the animator hands the renderer
 * the exact shape it computed, so a hand-over between phases never recomputes
 * geometry differently from what was last painted.
 */
data class HighlightShape(
    val rects: List<HighlightRect>,
    val alpha: Float = 1f
) {
    val isEmpty: Boolean get() = rects.isEmpty()
    val isVisible: Boolean get() = rects.isNotEmpty() && alpha > 0f

    /** Bounding box of the painted rectangles, in editor pixels. */
    val bounds: Bounds by lazy {
        Bounds(
            left = rects.minOf { it.left },
            top = rects.minOf { it.top },
            right = rects.maxOf { it.right },
            bottom = rects.maxOf { it.bottom }
        )
    }

    /**
     * Sub-shape containing only the rectangles that intersect [viewport], clipped to
     * its vertical bounds. Used to paint huge highlights without feeding thousands of
     * off-screen contour segments to Java2D on every scroll frame.
     */
    fun clippedTo(viewport: HighlightRect): HighlightShape {
        if (rects.isEmpty()) return this
        val clipped = ArrayList<HighlightRect>(minOf(rects.size, 64))
        for ((left, rectTop, right, rectBottom) in rects) {
            if (rectBottom <= viewport.top || rectTop >= viewport.bottom) continue
            val top = maxOf(rectTop, viewport.top)
            val bottom = minOf(rectBottom, viewport.bottom)
            if (bottom <= top) continue
            clipped.add(HighlightRect(left, top, right, bottom))
        }
        return HighlightShape(clipped, alpha)
    }

    /**
     * Closed contour around the line stack: the right edge is the widest line and
     * the left edge follows each line's own left, which is what makes indent
     * exclusion and brace-only-line trimming show up in the border too. A single
     * rectangle comes out as a rounded rectangle with radius [cornerArc] / 2.
     */
    fun outline(cornerArc: Float): Path2D.Float {
        if (isEmpty) return Path2D.Float()
        return multiLineBorder(rects, cornerArc)
    }

    private var cachedOutlineArc: Float = Float.NaN
    private var cachedOutlineRef: Path2D.Float? = null

    /** Cached [outline]; the same shape paints its contour many times (one per frame). */
    internal fun outlineCached(cornerArc: Float): Path2D.Float {
        val cached = cachedOutlineRef
        if (cached != null && cachedOutlineArc == cornerArc) return cached
        val path = outline(cornerArc)
        cachedOutlineArc = cornerArc
        cachedOutlineRef = path
        return path
    }

    /** Bounding box of one painted shape, used to place its gradients. */
    class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
        val halfWidth: Float get() = (right - left) / 2f
        val halfHeight: Float get() = (bottom - top) / 2f
    }

    companion object {
        /**
         * Geometry of an entrance from empty at [t] (0 = the whole editor screen,
         * 1 = the block itself): the block's line stack grows out of the viewport.
         *
         * Every line keeps its own left/right edge (so the stepped indent outline and
         * the closing line's notch survive mid-morph) while its top/bottom slide onto
         * the matching band of the viewport. The bands share their boundaries — line
         * i's bottom is line i+1's top at every t — so the stack stays contiguous the
         * way the block's own lines do during a glide, instead of each line growing
         * from one identical viewport rectangle (which made them overlap and the
         * border fold back on itself).
         */
        fun entranceRects(blockRects: List<HighlightRect>, viewport: HighlightRect, t: Float): List<HighlightRect> {
            if (blockRects.isEmpty()) return emptyList()
            val p = t.coerceIn(0f, 1f)
            if (p >= 1f) return blockRects
            // The viewport is split into the same number of bands as the block, in the
            // block's own vertical proportions, so a tall first line of the block also
            // starts as a tall first band of the viewport. A zero-height folded line
            // shares its neighbour's band edge and stays collapsed throughout.
            val blockTop = blockRects.first().top
            val blockBottom = blockRects.last().bottom
            val blockHeight = blockBottom - blockTop
            val viewportHeight = viewport.bottom - viewport.top
            // Fraction of the block stack at which each line boundary sits.
            val boundaries = FloatArray(blockRects.size + 1)
            for (i in blockRects.indices) {
                val fraction = if (blockHeight > 0.01f) {
                    (blockRects[i].top - blockTop) / blockHeight
                } else {
                    i.toFloat() / blockRects.size
                }
                boundaries[i] = fraction.coerceIn(0f, 1f)
            }
            boundaries[blockRects.size] = 1f
            // Source boundary y for each line edge: the viewport band at the same fraction.
            fun sourceY(edge: Int): Float = when (edge) {
                0 -> viewport.top
                blockRects.size -> viewport.bottom
                else -> viewport.top + viewportHeight * boundaries[edge]
            }
            fun lerpY(source: Float, target: Float): Float = snapPixel(source + (target - source) * p)
            return blockRects.mapIndexed { i, rect ->
                HighlightRect(
                    snapPixel(viewport.left + (rect.left - viewport.left) * p),
                    lerpY(sourceY(i), rect.top),
                    snapPixel(viewport.right + (rect.right - viewport.right) * p),
                    lerpY(sourceY(i + 1), rect.bottom)
                )
            }
        }

        /**
         * Geometry of a ghost fade-out at [expand] (0 = the block's own contour,
         * 1 = the whole editor screen): the block's contiguous line stack grows toward
         * the viewport bands and fades out over that shape. The reverse of [entranceRects].
         */
        fun ghostRectsAt(ghostRects: List<HighlightRect>, viewport: HighlightRect, expand: Float): List<HighlightRect> {
            return entranceRects(ghostRects, viewport, 1f - expand.coerceIn(0f, 1f))
        }

        /**
         * The editor's visible canvas as one rectangle in content coordinates: the
         * shape empty transitions grow out of and fade toward. Uses the visible part
         * of the content component (the scrolled viewport), not the component's whole
         * bounds — a long document's component is as tall as the file, so growing to
         * it ran the animation from line 0 to the document end instead of across the
         * screen the user sees. Falls back to the full component size when no laid-out
         * view exists (headless tests, detached editors).
         */
        fun viewportRect(editor: Editor): HighlightRect {
            val component = editor.contentComponent
            val visible = component.visibleRect
            if (visible != null && visible.width > 0 && visible.height > 0) {
                return HighlightRect(
                    visible.x.toFloat(),
                    visible.y.toFloat(),
                    (visible.x + visible.width).toFloat(),
                    (visible.y + visible.height).toFloat()
                )
            }
            return HighlightRect(
                0f,
                0f,
                component.width.coerceAtLeast(1).toFloat(),
                component.height.coerceAtLeast(1).toFloat()
            )
        }

        /**
         * Morphs one block's line rectangles into another's.
         *
         * The last line of each block is the closing line, and the border's bottom-right
         * notch is drawn from it. So it is kept as the last rectangle and glides straight
         * into the target's closing line. Extra lines of the taller block are inserted
         * just before it: they shrink to, or grow out of, the closing line instead of
         * becoming the last line themselves, which is what made the notch sit at the old
         * bottom and jump up a line height when the move ended.
         */
        fun interpolateLists(from: List<HighlightRect>, to: List<HighlightRect>, t: Float): List<HighlightRect> {
            if (t >= 1f) return to
            if (t <= 0f) return from
            val fromClosing = from.last()
            val toClosing = to.last()
            val bodyCount = minOf(from.size, to.size) - 1
            val result = ArrayList<HighlightRect>(maxOf(from.size, to.size))
            for (i in 0 until bodyCount) {
                result.add(lerp(from[i], to[i], t))
            }
            if (from.size > to.size) {
                val collapsed = HighlightRect(toClosing.left, toClosing.top, toClosing.right, toClosing.top)
                for (i in bodyCount until from.size - 1) {
                    result.add(lerp(from[i], collapsed, t))
                }
            } else if (to.size > from.size) {
                val collapsed = HighlightRect(fromClosing.left, fromClosing.top, fromClosing.right, fromClosing.top)
                for (i in bodyCount until to.size - 1) {
                    result.add(lerp(collapsed, to[i], t))
                }
            }
            result.add(lerp(fromClosing, toClosing, t))
            return result
        }

        /**
         * Outline of [blockRects] grown toward the editor viewport by [t] (0 = the
         * block's own contour, 1 = the whole editor). Every line rectangle grows
         * toward the viewport, so a multiline block keeps its stepped outline the whole
         * way instead of collapsing into a bounding-box rectangle.
         */
        fun morphedOutline(
            editor: Editor,
            blockRects: List<HighlightRect>,
            t: Float,
            cornerArc: Float
        ): Path2D.Float {
            val visible = blockRects.filter { it.height > 0.5f && it.width > 0.5f }.ifEmpty { blockRects }
            if (visible.isEmpty()) return Path2D.Float()
            val p = t.coerceIn(0f, 1f)
            if (p <= 0f) return multiLineBorder(visible, cornerArc)
            // At full expansion the stack has become the viewport: a plain rectangle, not
            // the band-split stack that a stepped block outline would otherwise trace.
            if (p >= 1f) return roundedPolygon(viewportRect(editor).corners(), 0f)
            val expanded = entranceRects(visible, viewportRect(editor), 1f - p)
            return if (expanded.distinct().size == 1) {
                roundedPolygon(expanded.first().corners(), 0f)
            } else {
                multiLineBorder(expanded, cornerArc)
            }
        }

        private fun lerp(from: HighlightRect, to: HighlightRect, t: Float): HighlightRect = HighlightRect(
            snapPixel(from.left + (to.left - from.left) * t),
            snapPixel(from.top + (to.top - from.top) * t),
            snapPixel(from.right + (to.right - from.right) * t),
            snapPixel(from.bottom + (to.bottom - from.bottom) * t)
        )

        private fun snapPixel(value: Float): Float = round(value)
    }
}

private fun HighlightRect.corners(): List<Point2D.Float> = listOf(
    Point2D.Float(left, top),
    Point2D.Float(right, top),
    Point2D.Float(right, bottom),
    Point2D.Float(left, bottom)
)

/**
 * Contour around a stack of per-line rectangles. The right edge is the widest line;
 * the left edge follows each line's own left. A single rectangle comes out as a
 * rounded rectangle.
 */
private fun multiLineBorder(rects: List<HighlightRect>, cornerArc: Float): Path2D.Float {
    // During a move, the leftover lines of a shrinking block converge onto the
    // target's last line. Those near-zero-height duplicates would fold the
    // contour back on itself at sub-pixel scale, making the edge jitter and then
    // snap when the move ends. Only lines that still have area shape the border.
    val visible = rects.filter { it.height > 0.5f && it.width > 0.5f }.ifEmpty { rects }
    val maxRight = visible.maxOf { it.right }
    val first = visible.first()
    val last = visible.last()

    // Collect the contour as a polygon; corners are rounded once the shape is known.
    val points = ArrayList<Point2D.Float>(16)
    fun add(x: Float, y: Float) {
        val previous = points.lastOrNull()
        if (previous == null || kotlin.math.abs(previous.x - x) > 0.01f || kotlin.math.abs(previous.y - y) > 0.01f) {
            points.add(Point2D.Float(x, y))
        }
    }

    // Clockwise: top edge, right edge, bottom edge, then up the stepped left edge.
    add(first.left, first.top)
    add(maxRight, first.top)
    add(maxRight, last.top)
    add(last.right, last.top)
    add(last.right, last.bottom)
    add(last.left, last.bottom)
    for (i in visible.indices.reversed()) {
        val rect = visible[i]
        add(rect.left, rect.bottom)
        // The first rectangle's top is the polygon's own start; adding it again
        // would make the closing edge zero-length, which collapses the corner
        // radius at the top-left corner.
        if (i > 0) add(rect.left, rect.top)
    }

    return roundedPolygon(points, cornerArc / 2f)
}

/**
 * Closed polygon whose corners are arcs of radius [radius] (clamped to half the
 * adjoining edge so short steps never fold back on themselves).
 */
private fun roundedPolygon(points: List<Point2D.Float>, radius: Float): Path2D.Float {
    val path = Path2D.Float()
    val n = points.size
    if (n == 0) return path
    if (radius <= 0f || n < 3) {
        path.moveTo(points[0].x.toDouble(), points[0].y.toDouble())
        for (i in 1 until n) path.lineTo(points[i].x.toDouble(), points[i].y.toDouble())
        path.closePath()
        return path
    }
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val cur = points[i]
        val next = points[(i + 1) % n]
        val inLen = distance(prev, cur)
        val outLen = distance(cur, next)
        val r = minOf(radius, inLen / 2f, outLen / 2f)
        if (r <= 0f) {
            if (i == 0) path.moveTo(cur.x.toDouble(), cur.y.toDouble())
            else path.lineTo(cur.x.toDouble(), cur.y.toDouble())
            continue
        }
        val beforeX = cur.x + (prev.x - cur.x) / inLen * r
        val beforeY = cur.y + (prev.y - cur.y) / inLen * r
        val afterX = cur.x + (next.x - cur.x) / outLen * r
        val afterY = cur.y + (next.y - cur.y) / outLen * r
        if (i == 0) path.moveTo(beforeX.toDouble(), beforeY.toDouble())
        else path.lineTo(beforeX.toDouble(), beforeY.toDouble())
        path.quadTo(cur.x.toDouble(), cur.y.toDouble(), afterX.toDouble(), afterY.toDouble())
    }
    path.closePath()
    return path
}

private fun distance(a: Point2D.Float, b: Point2D.Float): Float {
    val dx = a.x - b.x
    val dy = a.y - b.y
    return kotlin.math.sqrt(dx * dx + dy * dy)
}
