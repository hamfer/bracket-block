package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.settings.BorderMode
import com.github.hamfer.bracketblock.settings.BorderStyle
import com.github.hamfer.bracketblock.settings.GradientStop
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Color
import java.awt.Graphics2D
import java.awt.image.BufferedImage

/**
 * Render benchmark for huge highlights. Uses a 10,000-line rectangle stack (the
 * shape a large Java block produces) and checks that one clipped paint frame stays
 * fast enough to keep editor scrolling responsive.
 */
class HighlightRenderLoadTest : BasePlatformTestCase() {

    private val lineCount = 10_000
    private val lineHeight = 18f
    private val viewport = HighlightRect(0f, 0f, 1000f, 800f)

    private fun hugeRects(): List<HighlightRect> = List(lineCount) { i ->
        val top = i * lineHeight
        HighlightRect(40f, top, 900f, top + lineHeight)
    }

    private fun renderer() = HighlightRenderer(
        gradientStops = listOf(GradientStop(0f, 0x20FFFFFF), GradientStop(1f, 0x05FFFFFF)),
        borderStart = Color.WHITE,
        borderEnd = Color.WHITE,
        borderWidth = 1.5f,
        enableBorder = true,
        borderStyle = BorderStyle.SOLID,
        borderMode = BorderMode.SOLID
    )

    private fun newGraphics(): Graphics2D {
        val image = BufferedImage(viewport.right.toInt(), viewport.bottom.toInt(), BufferedImage.TYPE_INT_ARGB)
        return image.createGraphics()
    }

    fun testClippedHugeShapePaintsWithoutFullStackContour() {
        val rects = hugeRects()
        val shape = HighlightShape(rects)
        val renderer = renderer()
        val g = newGraphics()
        try {
            // Warm the first outline build.
            renderer.paintShape(g, shape)
            val start = System.nanoTime()
            repeat(20) {
                renderer.paintShape(g, shape)
            }
            val fullMs = (System.nanoTime() - start) / 1_000_000.0
            println("RENDER_LOAD full_10k_paint_20_frames_ms=$fullMs")

            // Unclipped paints carry ~10k contour segments; clipped-to-viewport paints
            // only the ~viewport rows that scroll actually needs.
            val clipped = shape.clippedTo(viewport)
            assertTrue("clipped shape should keep only viewport rows", clipped.rects.size < 100)

            val shapeStart = System.nanoTime()
            repeat(20) {
                val visible = shape.clippedTo(viewport)
                g.clip = java.awt.Rectangle(150, 300, 400, 300)
                renderer.paintShape(g, visible)
                g.clip = null
            }
            val clippedMs = (System.nanoTime() - shapeStart) / 1_000_000.0
            println("RENDER_LOAD clipped_viewport_paint_20_frames_ms=$clippedMs")

            assertTrue(
                "20 clipped frames on a 10k-line highlight took ${clippedMs}ms; expected under 1000ms",
                clippedMs < 1000
            )
        } finally {
            g.dispose()
        }
    }

    fun testClippedToKeepsRowsCoveringViewport() {
        val rects = hugeRects()
        val shape = HighlightShape(rects)
        val visible = shape.clippedTo(viewport)
        assertTrue(visible.rects.isNotEmpty())
        assertTrue(visible.rects.all { it.top < viewport.bottom && it.bottom > viewport.top })
        assertTrue("full bounds should stay off the clipped shape", visible.bounds.bottom <= viewport.bottom + 1f)
    }
}
