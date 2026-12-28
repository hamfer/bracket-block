package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.settings.BackgroundMode
import com.github.hamfer.bracketblock.settings.BorderMode
import com.github.hamfer.bracketblock.settings.GradientStop
import com.github.hamfer.bracketblock.settings.BorderStyle
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsConfigurable
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import java.awt.Color
import java.awt.Container
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import javax.swing.JTextField

/** Border enable/width/corner-arc/stroke-style settings and their rendering effect. */
class BorderSettingsTests : BasePlatformTestCase() {

    private val delta = 0.0001f

    fun testBorderDefaults() {
        val state = PluginSettingsState()
        assertTrue("border is drawn by default", state.enableBorder)
        assertEquals("default border width", 1.5f, state.borderWidth, delta)
        assertEquals("default corner arc", 6f, state.cornerArc, delta)
        assertEquals("default stroke style", BorderStyle.SOLID, state.borderStyle)
        assertEquals("default dash gap", 4f, state.borderDashGap, delta)
        assertEquals("default dot gap", 4f, state.borderDotGap, delta)
    }

    fun testBorderStylesIncludeRequestedAndExtras() {
        assertEquals(
            setOf("SOLID", "DASHED", "DOTTED", "DASH_DOT", "LONG_DASH"),
            BorderStyle.entries.map { it.name }.toSet()
        )
    }

    fun testConfigurableAppliesAndResetsBorderSettings() {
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

            state.enableBorder = true
            state.borderWidth = 1.5f
            state.cornerArc = 6f
            state.borderStyle = BorderStyle.SOLID
            state.borderDashGap = 4f
            state.borderDotGap = 4f
            configurable.reset()

            assertTrue("reset reflects stored enable flag", component.enableBorder.isSelected)
            assertEquals("1.5", component.borderWidthField?.text)
            assertEquals("6", component.cornerArcField?.text)
            assertEquals("4", component.borderDashGapField?.text)
            assertEquals("4", component.borderDotGapField?.text)

            // Edit every border control and make sure the Configurable notices.
            component.enableBorder.isSelected = false
            component.borderStyleCombo.setSelectedItem(BorderStyle.DASH_DOT)
            component.borderWidthField?.text = "3.5"
            component.cornerArcField?.text = "12"
            component.borderDashGapField?.text = "2"
            component.borderDotGapField?.text = "7"
            assertTrue("changes to border controls mark the configurable modified", configurable.isModified())

            configurable.apply()
            assertFalse("border is disabled after apply", state.enableBorder)
            assertEquals(3.5f, state.borderWidth, delta)
            assertEquals(12f, state.cornerArc, delta)
            assertEquals(BorderStyle.DASH_DOT, state.borderStyle)
            assertEquals(2f, state.borderDashGap, delta)
            assertEquals(7f, state.borderDotGap, delta)

            // Reset reads the applied values back into the fields.
            component.borderWidthField?.text = "9"
            configurable.reset()
            assertFalse("reset restores enable state", component.enableBorder.isSelected)
            assertEquals("3.5", component.borderWidthField?.text)
            assertEquals("12", component.cornerArcField?.text)
            assertEquals("2", component.borderDashGapField?.text)
            assertEquals("7", component.borderDotGapField?.text)
            assertEquals(BorderStyle.DASH_DOT, component.borderStyleCombo.selectedItem)
            assertFalse("no pending changes after reset", configurable.isModified())
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testBorderGapFieldsOnlyVisibleForStylesThatUseThem() {
        val configurable = PluginSettingsConfigurable()
        configurable.createComponent()
        val component = configurable.pluginSettingsComponent!!
        val dashGap = gapRow(component.borderDashGapField!!)
        val dotGap = gapRow(component.borderDotGapField!!)

        fun select(style: BorderStyle) {
            component.borderStyleCombo.setSelectedItem(style)
            UIUtil.dispatchAllInvocationEvents()
        }

        select(BorderStyle.SOLID)
        assertFalse("solid has no dash gap", dashGap.isVisible)
        assertFalse("solid has no dot gap", dotGap.isVisible)

        select(BorderStyle.DASHED)
        assertTrue("dashed uses dash gap", dashGap.isVisible)
        assertFalse("dashed does not use dot gap", dotGap.isVisible)

        select(BorderStyle.DOTTED)
        assertFalse("dotted does not use dash gap", dashGap.isVisible)
        assertTrue("dotted uses dot gap", dotGap.isVisible)

        select(BorderStyle.DASH_DOT)
        assertTrue("dash-dot uses dash gap", dashGap.isVisible)
        assertTrue("dash-dot uses dot gap", dotGap.isVisible)

        select(BorderStyle.LONG_DASH)
        assertTrue("long dash uses dash gap", dashGap.isVisible)
        assertFalse("long dash does not use dot gap", dotGap.isVisible)
    }

    /** The gap row is the field's own parent panel. */
    private fun gapRow(field: JTextField): Container = field.parent

    fun testBorderWidthAndCornerArcFieldsRejectOutOfRangeInput() {
        val configurable = PluginSettingsConfigurable()
        configurable.createComponent()
        val component = configurable.pluginSettingsComponent!!
        fun typeInto(field: JTextField, value: String) {
            // Simulate replacing the whole content, the way a user selects-all then types.
            field.document.remove(0, field.document.length)
            field.document.insertString(0, value, null)
        }

        val width = component.borderWidthField!!
        typeInto(width, "abc")
        assertEquals("letters are rejected", "", width.text)
        typeInto(width, "0")
        assertEquals("zero width is rejected", "", width.text)
        typeInto(width, "25")
        assertEquals("width above 20 is rejected", "", width.text)
        typeInto(width, "2.5")
        assertEquals("2.5", width.text)
        typeInto(width, "0.1")
        assertEquals("minimum width is accepted", "0.1", width.text)

        val arc = component.cornerArcField!!
        typeInto(arc, "51")
        assertEquals("corner arc above 50 is rejected", "", arc.text)
        typeInto(arc, "0")
        assertEquals("0 is a valid corner arc", "0", arc.text)
    }

    fun testBorderStyleSelectsExpectedStroke() {
        // Gaps are read from the renderer's own settings, so build one per style.
        fun renderer(
            style: BorderStyle,
            width: Float = 2f,
            dashGap: Float = 5f,
            dotGap: Float = 3f,
            enable: Boolean = true
        ) = HighlightRenderer(
            gradientStops = emptyList(),
            borderStart = Color.WHITE,
            borderEnd = Color.GRAY,
            borderWidth = width,
            borderMode = BorderMode.SOLID,
            enableBorder = enable,
            borderStyle = style,
            borderDashGap = dashGap,
            borderDotGap = dotGap
        )

        assertNull("solid has no dash pattern", renderer(BorderStyle.SOLID).borderStroke().dashArray)
        assertDashArray(floatArrayOf(6f, 5f), renderer(BorderStyle.DASHED).borderStroke().dashArray!!)
        val dotted = renderer(BorderStyle.DOTTED).borderStroke().dashArray!!
        assertEquals(2, dotted.size)
        assertTrue("dot segment is tiny", dotted[0] < 0.1f)
        assertEquals(3f, dotted[1], delta)
        val dashDot = renderer(BorderStyle.DASH_DOT).borderStroke().dashArray!!
        assertEquals(4, dashDot.size)
        assertEquals(6f, dashDot[0], delta)
        assertEquals(5f, dashDot[1], delta)
        assertTrue("dash-dot dot segment is tiny", dashDot[2] < 0.1f)
        assertEquals(3f, dashDot[3], delta)
        assertDashArray(floatArrayOf(16f, 5f), renderer(BorderStyle.LONG_DASH).borderStroke().dashArray!!)
    }

    fun testRenderWithBorderSettingsDoesNotThrowForEveryStyleAndToggle() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            state.enableBorder = true
            state.borderWidth = 2f
            state.cornerArc = 8f
            for (style in BorderStyle.entries) {
                state.borderStyle = style
                paintBothLayouts()
            }
            state.enableBorder = false
            state.borderStyle = BorderStyle.DASHED
            paintBothLayouts()
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    private fun paintBothLayouts() {
        listOf("(value)", "{\n  a long body line\n}").forEach { text ->
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val highlighter = BracketBlockHighlighter(editor)
            val caret = text.indexOfFirst { it == '(' || it == '{' } + 1
            val pair = highlighter.findClosetBracePair(caret)
                ?: throw AssertionError("Expected a brace pair in $text")
            val rangeHighlighter = highlighter.highlightBracketBlock(pair)
                ?: throw AssertionError("Expected a highlighter for $text")
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics() as Graphics2D
            try {
                (rangeHighlighter.customRenderer as HighlightRenderer).paint(editor, rangeHighlighter, graphics)
            } finally {
                graphics.dispose()
            }
        }
    }

    fun testBorderDisabledLeavesEverythingUnpainted() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            state.enableBorder = false
            state.enableBackground = false
            state.borderWidth = 4f
            state.cornerArc = 8f
            state.borderStyle = BorderStyle.SOLID
            val text = "(value)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val highlighter = BracketBlockHighlighter(editor)
            val pair = highlighter.findClosetBracePair(text.indexOf("value"))!!
            val rangeHighlighter = highlighter.highlightBracketBlock(pair)!!
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics() as Graphics2D
            try {
                (rangeHighlighter.customRenderer as HighlightRenderer).paint(editor, rangeHighlighter, graphics)
            } finally {
                graphics.dispose()
            }
            for (y in 0 until image.height) {
                for (x in 0 until image.width) {
                    val alpha = (image.getRGB(x, y) ushr 24) and 0xFF
                    assertEquals(
                        "no pixels should be painted when border and background are off at ($x,$y)",
                        0, alpha
                    )
                }
            }
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testApplyRefreshesHighlightWithNewSettings() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        val text = "(value)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val caretListener = BracketBlockCaretListener(editor)
        val configurable = PluginSettingsConfigurable()
        try {
            editor.caretModel.moveToOffset(text.indexOf("value"))
            val before = bracketHighlighters(editor)
            assertTrue("caret in the block creates a highlight", before.isNotEmpty())
            assertTrue("default border paints pixels", paintedMaxAlpha(editor, before.first()) > 0)

            // Turn the border off through the settings UI and Apply.
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            component.enableBorder.isSelected = false
            component.enableBackground.isSelected = false
            assertTrue(configurable.isModified())
            configurable.apply()
            UIUtil.dispatchAllInvocationEvents()

            val after = bracketHighlighters(editor)
            assertTrue("highlight still exists after apply", after.isNotEmpty())
            assertTrue(
                "apply must rebuild the highlighter, not keep the old renderer",
                after.none { fresh -> before.any { old -> old === fresh } }
            )
            assertEquals(
                "the rebuilt highlight uses the new settings (nothing painted)",
                0, paintedMaxAlpha(editor, after.first())
            )
        } finally {
            caretListener.dispose()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    private fun bracketHighlighters(editor: com.intellij.openapi.editor.Editor) =
        editor.markupModel.allHighlighters.filter { it.customRenderer is HighlightRenderer }

    private fun paintedMaxAlpha(
        editor: com.intellij.openapi.editor.Editor,
        highlighter: com.intellij.openapi.editor.markup.RangeHighlighter
    ): Int {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics() as Graphics2D
        try {
            (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
        } finally {
            graphics.dispose()
        }
        var max = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                max = maxOf(max, (image.getRGB(x, y) ushr 24) and 0xFF)
            }
        }
        return max
    }
    fun testSolidBackgroundPaintsTheConfiguredColour() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            state.enableBackground = true
            state.backgroundMode = BackgroundMode.SOLID
            state.solidBackgroundColor = 0xFF3366CC.toInt()
            state.enableBorder = false
            state.enableAnimation = false
            val text = "(value)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val highlighter = BracketBlockHighlighter(editor)
            val pair = highlighter.findClosetBracePair(text.indexOf("value"))!!
            val rangeHighlighter = highlighter.highlightBracketBlock(pair)!!

            // Sample a pixel well inside the block body, past the antialiased edges.
            val x = editor.visualPositionToXY(com.intellij.openapi.editor.VisualPosition(0, 2)).x + 3
            val y = editor.visualLineToY(0) + editor.lineHeight / 2
            val rgb = paintedRgb(editor, rangeHighlighter, x, y)

            assertEquals("solid background must paint the configured colour", 0x3366CC, rgb)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testGradientModeStillPaintsGradientStops() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            state.enableBackground = true
            state.backgroundMode = BackgroundMode.GRADIENT
            state.gradientStops = mutableListOf(
                GradientStop(0f, 0xFF000000.toInt()),
                GradientStop(1f, 0xFF000000.toInt())
            )
            state.solidBackgroundColor = 0xFF00FF00.toInt()
            state.enableBorder = false
            state.enableAnimation = false
            val text = "(value)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val highlighter = BracketBlockHighlighter(editor)
            val pair = highlighter.findClosetBracePair(text.indexOf("value"))!!
            val rangeHighlighter = highlighter.highlightBracketBlock(pair)!!

            val x = editor.visualPositionToXY(com.intellij.openapi.editor.VisualPosition(0, 2)).x + 3
            val y = editor.visualLineToY(0) + editor.lineHeight / 2
            val rgb = paintedRgb(editor, rangeHighlighter, x, y)

            assertEquals("gradient mode must ignore the solid colour", 0x000000, rgb)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testSolidBackgroundColourSurvivesApply() {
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
            component.backgroundModeCombo.setSelectedItem(BackgroundMode.SOLID)
            component.setBackgroundStartColor(java.awt.Color(0x33, 0x66, 0xCC))
            assertTrue("solid colour edit marks the configurable modified", configurable.isModified())
            configurable.apply()
            assertEquals(
                "apply must persist the solid background colour, not a gradient stop",
                0xFF3366CC.toInt(), state.solidBackgroundColor
            )
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testTopLeftCornerIsRoundedByTheCornerArc() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        val text = "(value)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val block = BracketBlockHighlighter(editor)
        val pair = block.findClosetBracePair(text.indexOf("value"))!!
        try {
            state.enableBorder = true
            state.enableBackground = false
            state.borderWidth = 2f
            state.borderStyle = BorderStyle.SOLID
            state.enableAnimation = false

            val highlighter = block.highlightBracketBlock(pair)!!
            val rect = HighlightRenderer.targetRects(editor, highlighter.startOffset, highlighter.endOffset).single()
            val cornerX = rect.left.toInt()
            val cornerY = rect.top.toInt()

            fun renderer(arc: Float) = HighlightRenderer(
                gradientStops = emptyList(),
                borderStart = Color.WHITE,
                borderEnd = Color.WHITE,
                borderWidth = 2f,
                cornerArc = arc,
                borderStyle = BorderStyle.SOLID
            )

            highlighter.customRenderer = renderer(0f)
            assertTrue(
                "with no corner arc the border runs through the top-left corner",
                paintedPixels(editor, highlighter, cornerX, cornerY, 6) > 0
            )

            // Radius 10 pulls the outline about 3px away from the corner on the diagonal,
            // so the 2x2 square at the very corner is left unpainted by a rounded corner.
            highlighter.customRenderer = renderer(20f)
            assertEquals(
                "the corner arc must pull the top-left border away from the corner",
                0, paintedPixels(editor, highlighter, cornerX, cornerY, 2)
            )
            // The arc still has to reach both edges just past the corner radius.
            assertTrue(
                "top edge is painted past the arc",
                paintedPixels(editor, highlighter, cornerX + 14, cornerY, 3) > 0
            )
            assertTrue(
                "left edge is painted past the arc",
                paintedPixels(editor, highlighter, cornerX, cornerY + 14, 2) > 0
            )
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testStickyLineClipOutsideViewportStillPaintsBackgroundAndBorder() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            val text = "\n".repeat(60) + "(value)"
            myFixture.configureByText(PlainTextFileType.INSTANCE, text)
            val editor = myFixture.editor
            val lineHeight = editor.lineHeight
            val component = editor.contentComponent
            component.setSize(600, 300)
            component.doLayout()
            state.backgroundMode = BackgroundMode.SOLID
            state.solidBackgroundColor = 0xFF3366CC.toInt()
            state.enableBackground = true
            state.enableBorder = false
            state.enableAnimation = false
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(text.indexOf("value"))!!
            val highlighter = block.highlightBracketBlock(pair)!!
            val rect = HighlightRenderer.targetRects(editor, highlighter.startOffset, highlighter.endOffset).single()
            val viewport = component.visibleRect
            assertTrue(
                "block must sit below the visible viewport for the sticky-line case (top=${rect.top}, viewport.bottom=${viewport.y + viewport.height})",
                rect.top >= viewport.y + viewport.height
            )

            // Sticky-line painting translates contents so the stuck line (content y
            // = rect.top) lands at panel y=0, then clips to that one line in content
            // coordinates. The device pixels land in 0..lineHeight, far outside the
            // viewport rect the renderer used to clip against.
            val stuckY = rect.top.toInt()
            fun paintStuckLine(target: com.intellij.openapi.editor.markup.RangeHighlighter = highlighter): BufferedImage {
                val image = BufferedImage(600, lineHeight, BufferedImage.TYPE_INT_ARGB)
                val graphics = image.createGraphics() as Graphics2D
                try {
                    graphics.translate(0, -stuckY)
                    graphics.clip = java.awt.Rectangle(0, stuckY, 600, lineHeight)
                    (target.customRenderer as HighlightRenderer).paint(editor, target, graphics)
                    graphics.clip = null
                    graphics.translate(0, stuckY)
                } finally {
                    graphics.dispose()
                }
                return image
            }

            val withBackground = paintStuckLine()
            assertEquals(
                "sticky line must paint its background outside the viewport",
                0x3366CC, withBackground.getRGB(((rect.left + rect.right) / 2f).toInt(), lineHeight / 2) and 0xFFFFFF
            )

            state.enableBackground = false
            state.enableBorder = true
            state.borderWidth = 2f
            state.borderStyle = BorderStyle.SOLID
            state.cornerArc = 0f
            val borderHighlighter = block.highlightBracketBlock(pair)!!
            val withBorder = paintStuckLine(borderHighlighter)
            val leftEdgeColoured = colouredPixels(withBorder, (rect.left.toInt() - 2).coerceAtLeast(0), 0, 5, lineHeight)
            assertTrue("sticky line must paint its border outside the viewport", leftEdgeColoured > 0)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testStickyLineClippedRowPaintsNoBorderThroughTheMiddle() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            val blockText = "{\n  first\n  second\n  third\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, blockText)
            val editor = myFixture.editor
            val lineHeight = editor.lineHeight
            state.enableBackground = false
            state.enableBorder = true
            state.borderWidth = 2f
            state.borderStyle = BorderStyle.SOLID
            state.cornerArc = 0f
            state.enableAnimation = false
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(blockText.indexOf("first"))!!
            val highlighter = block.highlightBracketBlock(pair)!!
            val rects = HighlightRenderer.targetRects(editor, highlighter.startOffset, highlighter.endOffset)
            assertTrue("fixture block must span several lines", rects.size >= 3)

            // A clip that ends right above the closing line is a real horizontal border
            // (the closing line's own top edge, where its border turns into the notch):
            // that row already intentionally paints a horizontal border through the middle.
            for (index in 1 until rects.size - 2) {
                val row = rects[index]
                val originY = row.top.toInt()
                val image = BufferedImage(600, lineHeight, BufferedImage.TYPE_INT_ARGB)
                val graphics = image.createGraphics() as Graphics2D
                try {
                    graphics.translate(0, -originY)
                    graphics.clip = java.awt.Rectangle(0, originY, 600, lineHeight)
                    (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
                    graphics.clip = null
                    graphics.translate(0, originY)
                } finally {
                    graphics.dispose()
                }
                val sidePixels = colouredPixels(
                    image,
                    (row.left.toInt() - 3).coerceAtLeast(0),
                    0,
                    6,
                    lineHeight
                )
                assertTrue("clipped row must keep its side border (row $index)", sidePixels > 0)
                val interiorX = ((row.left + row.right) / 2f).toInt()
                val topEdge = (0 until 3).count { y -> alphaAt(image, interiorX, y) > 0 }
                val bottomEdge = (lineHeight - 3 until lineHeight).count { y -> alphaAt(image, interiorX, y) > 0 }
                assertEquals(
                    "no horizontal border at the top of a clipped row (row $index)",
                    0, topEdge
                )
                assertEquals(
                    "no horizontal border at the bottom of a clipped row (row $index)",
                    0, bottomEdge
                )
            }
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testPartialBandRepaintMatchesFullPaint() {
        val state = PluginSettings.getInstance().state
        val previous = state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        try {
            val blockText = "{\n  first\n  second\n  third\n}"
            myFixture.configureByText(PlainTextFileType.INSTANCE, blockText)
            val editor = myFixture.editor
            val component = editor.contentComponent
            component.setSize(600, 400)
            component.doLayout()
            state.enableBackground = false
            state.enableBorder = true
            state.borderWidth = 2f
            state.borderStyle = BorderStyle.SOLID
            state.cornerArc = 0f
            state.enableAnimation = false
            val block = BracketBlockHighlighter(editor)
            val pair = block.findClosetBracePair(blockText.indexOf("second"))!!
            val highlighter = block.highlightBracketBlock(pair)!!
            val renderer = highlighter.customRenderer as HighlightRenderer
            val rects = HighlightRenderer.targetRects(editor, highlighter.startOffset, highlighter.endOffset)

            fun paint(clip: java.awt.Rectangle?): BufferedImage {
                val image = BufferedImage(600, 400, BufferedImage.TYPE_INT_ARGB)
                val graphics = image.createGraphics() as Graphics2D
                try {
                    if (clip != null) graphics.clip = clip
                    renderer.paint(editor, highlighter, graphics)
                } finally {
                    graphics.dispose()
                }
                return image
            }

            val full = paint(null)
            val bottom = rects.last().bottom.toInt()
            // Selection drags repaint vertical bands (whole lines at a time); each band's
            // pixels must match the full repaint exactly, or the border flickers as the
            // band boundary moves across rows and their indent steps/notch.
            for (index in 0 until rects.size) {
                val row = rects[index]
                val band = java.awt.Rectangle(0, row.top.toInt(), 600, (row.bottom - row.top).toInt())
                val partial = paint(band)
                var differing = 0
                for (y in band.y until minOf(band.y + band.height, bottom)) {
                    for (x in 0 until 600) {
                        val a = full.getRGB(x, y)
                        val b = partial.getRGB(x, y)
                        if (a != b && Math.abs(((a ushr 24) and 0xFF) - ((b ushr 24) and 0xFF)) > 2) differing++
                    }
                }
                assertEquals("band repaint of row $index must match full paint", 0, differing)
            }
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    private fun alphaAt(image: BufferedImage, x: Int, y: Int): Int =
        (image.getRGB(x, y) ushr 24) and 0xFF

    private fun colouredPixels(image: BufferedImage, x: Int, y0: Int, width: Int, height: Int): Int {
        var count = 0
        for (y in y0 until y0 + height) {
            for (dx in 0 until width) {
                if (((image.getRGB(x + dx, y) ushr 24) and 0xFF) > 0) count++
            }
        }
        return count
    }

    /**
     * Painted pixels in a [size]x[size] square whose top-left is ([x], [y]). */
    private fun paintedPixels(
        editor: com.intellij.openapi.editor.Editor,
        highlighter: com.intellij.openapi.editor.markup.RangeHighlighter,
        x: Int,
        y: Int,
        size: Int
    ): Int {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics() as Graphics2D
        try {
            (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
        } finally {
            graphics.dispose()
        }
        var painted = 0
        for (dy in 0 until size) {
            for (dx in 0 until size) {
                if (((image.getRGB(x + dx, y + dy) ushr 24) and 0xFF) > 0) painted++
            }
        }
        return painted
    }

    /** Paints the highlighter onto an image and returns the RGB of one pixel. */
    private fun paintedRgb(
        editor: com.intellij.openapi.editor.Editor,
        highlighter: com.intellij.openapi.editor.markup.RangeHighlighter,
        x: Int,
        y: Int
    ): Int {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics() as Graphics2D
        try {
            (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
        } finally {
            graphics.dispose()
        }
        return image.getRGB(x, y) and 0xFFFFFF
    }
    private fun assertDashArray(expected: FloatArray, actual: FloatArray) {
        assertEquals("dash array length", expected.size, actual.size)
        for (i in expected.indices) {
            assertEquals("dash[$i]", expected[i], actual[i], delta)
        }
    }
}
