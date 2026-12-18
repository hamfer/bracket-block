package com.github.hamfer.bracketblock.highlighter.render

/** One visual-line rectangle to paint. */
data class HighlightPaintLine(val visualLine: Int, val leftX: Int, val rightX: Int)

/**
 * One highlight rectangle in editor pixels. Floats so a moving highlight can be
 * interpolated between the block it leaves and the block it arrives at.
 */
data class HighlightRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}
