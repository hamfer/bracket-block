package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRect
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.highlighter.render.HighlightShape
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.settings.AnimationCurve
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsConfigurable
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import java.awt.Graphics2D
import java.awt.image.BufferedImage

/** Animation toggle, speed scale (0.1x..3x in 0.1 steps) and the moving-highlight glide. */
class AnimationSettingsTests : BasePlatformTestCase() {

    private val delta = 0.0001f

    private fun snapshot(): PluginSettingsState {
        val state = PluginSettings.getInstance().state
        return state.copy(
            borderGradientStops = state.borderGradientStops.toMutableList(),
            gradientStops = state.gradientStops.toMutableList(),
            languageSymbolsEnabled = state.languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
    }

    fun testAnimationDefaults() {
        val state = PluginSettingsState()
        assertTrue("animation is on by default", state.enableAnimation)
        assertEquals("default speed scale", 1f, state.animationSpeedScale, delta)
        assertEquals("default curve", AnimationCurve.EASE_OUT, state.animationCurve)
    }

    fun testAnimationCurvesMapProgressFromZeroToOne() {
        for (curve in AnimationCurve.entries) {
            assertEquals("$curve starts at 0", 0.0, curve.transform(0.0), 1e-9)
            assertEquals("$curve ends at 1", 1.0, curve.transform(1.0), 1e-9)
            var previous = -1.0
            for (step in 0..100) {
                val eased = curve.transform(step / 100.0)
                assertTrue("$curve is monotonic at step $step", eased >= previous)
                assertTrue("$curve stays in 0..1 at step $step", eased in 0.0..1.0)
                previous = eased
            }
        }
        assertEquals("linear is the identity", 0.5, AnimationCurve.LINEAR.transform(0.5), 1e-9)
        assertEquals("ease-in starts slowly", 0.125, AnimationCurve.EASE_IN.transform(0.5), 1e-9)
        assertEquals("ease-out arrives gently", 0.875, AnimationCurve.EASE_OUT.transform(0.5), 1e-9)
        assertEquals("ease-in-out midpoint", 0.5, AnimationCurve.EASE_IN_OUT.transform(0.5), 1e-9)
        assertTrue(
            "ease-in-out starts slowly",
            AnimationCurve.EASE_IN_OUT.transform(0.25) < AnimationCurve.LINEAR.transform(0.25)
        )
        assertTrue(
            "ease-in-out ends gently",
            AnimationCurve.EASE_IN_OUT.transform(0.75) > AnimationCurve.LINEAR.transform(0.75)
        )
    }

    fun testAnimatorFollowsSelectedCurve() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        fun leftAtHalf(curve: AnimationCurve): Float {
            val (animator, advance) = controllableAnimator(myFixture.editor)
            animator.reset()
            seedSettledBlock(animator, advance, "a", first)
            animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = curve)
            advance(80_000_000)
            return animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = curve).first().left
        }

        // Half of 160ms: linear is exactly midway, ease-out is already far along.
        assertEquals("linear is midway at 50%", 105f, leftAtHalf(AnimationCurve.LINEAR), 1f)
        assertEquals("ease-out is 87.5% along at 50%", 176f, leftAtHalf(AnimationCurve.EASE_OUT), 1f)
        assertEquals("ease-in is 12.5% along at 50%", 34f, leftAtHalf(AnimationCurve.EASE_IN), 1f)
        assertEquals("ease-in-out is midway at 50%", 105f, leftAtHalf(AnimationCurve.EASE_IN_OUT), 1f)
    }

    fun testConfigurableAppliesAndResetsAnimationCurve() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val configurable = PluginSettingsConfigurable()
        try {
            state.animationCurve = AnimationCurve.EASE_OUT
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            configurable.reset()
            assertEquals(AnimationCurve.EASE_OUT, component.getAnimationCurve())
            assertFalse("no pending changes right after reset", configurable.isModified())

            component.animationCurveCombo.setSelectedItem(AnimationCurve.LINEAR)
            assertTrue("curve edit marks the configurable modified", configurable.isModified())
            configurable.apply()
            assertEquals("curve is persisted", AnimationCurve.LINEAR, state.animationCurve)

            component.setAnimationCurve(AnimationCurve.EASE_IN_OUT)
            configurable.reset()
            assertEquals("reset restores the applied curve", AnimationCurve.LINEAR, component.getAnimationCurve())
            assertFalse("no pending changes after reset", configurable.isModified())
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testAnimationSpeedScalesSnapInTenthSteps() {
        val scales = PluginSettingsState.ANIMATION_SPEED_SCALES
        assertEquals("0.1x through 3x in 0.1 steps", 30, scales.size)
        assertEquals(0.1f, scales.first(), delta)
        assertEquals(3f, scales.last(), delta)
        for (i in 0 until scales.size - 1) {
            assertEquals("step ${i}", 0.1f, scales[i + 1] - scales[i], delta)
        }

        assertEquals("0.05 clamps to the minimum", 0.1f, PluginSettingsState.snapAnimationSpeedScale(0.05f), delta)
        assertEquals("5 clamps to the maximum", 3f, PluginSettingsState.snapAnimationSpeedScale(5f), delta)
        assertEquals("0.34 snaps to 0.3", 0.3f, PluginSettingsState.snapAnimationSpeedScale(0.34f), delta)
        assertEquals("1.13 snaps to 1.1", 1.1f, PluginSettingsState.snapAnimationSpeedScale(1.13f), delta)
        assertEquals("2.44 snaps to 2.4", 2.4f, PluginSettingsState.snapAnimationSpeedScale(2.44f), delta)
        assertEquals("NaN falls back to 1x", 1f, PluginSettingsState.snapAnimationSpeedScale(Float.NaN), delta)
    }

    fun testConfigurableAppliesAndResetsAnimationSettings() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val configurable = PluginSettingsConfigurable()
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 1f
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            configurable.reset()

            assertTrue("reset reflects stored toggle", component.enableAnimation.isSelected)
            assertEquals(1f, component.getAnimationSpeedScale(), delta)
            assertFalse("no pending changes right after reset", configurable.isModified())

            component.enableAnimation.isSelected = false
            assertTrue("toggle edit marks the configurable modified", configurable.isModified())
            configurable.apply()
            assertFalse("toggle is persisted", state.enableAnimation)
            assertEquals("speed is persisted", 1f, state.animationSpeedScale, delta)

            component.enableAnimation.isSelected = true
            component.setAnimationSpeedScale(2.2f)
            assertTrue("speed edit marks the configurable modified", configurable.isModified())
            configurable.apply()
            assertTrue(state.enableAnimation)
            assertEquals(2.2f, state.animationSpeedScale, delta)

            component.setAnimationSpeedScale(0.1f)
            configurable.reset()
            assertEquals("reset restores the applied speed", 2.2f, component.getAnimationSpeedScale(), delta)
            assertFalse("no pending changes after reset", configurable.isModified())
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testSpeedControlHiddenWhenAnimationDisabled() {
        val previous = snapshot()
        val configurable = PluginSettingsConfigurable()
        try {
            configurable.createComponent()
            val component = configurable.pluginSettingsComponent!!
            component.enableAnimation.isSelected = true
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("speed row visible while animation is on", component.animationSpeedSlider.parent.isVisible)

            component.enableAnimation.isSelected = false
            UIUtil.dispatchAllInvocationEvents()
            assertFalse("speed row hidden while animation is off", component.animationSpeedSlider.parent.isVisible)
        } finally {
            PluginSettings.getInstance().loadState(previous)
        }
    }

    /** Animator whose clock the test advances by hand. */
    private fun controllableAnimator(editor: com.intellij.openapi.editor.Editor): Pair<HighlightAnimator, (Long) -> Unit> {
        val animator = HighlightAnimator.forEditor(editor)
        animator.reset()
        var now = 0L
        animator.clock = { now }
        return animator to { advance -> now += advance }
    }

    /**
     * Seeds the geometry of a block as an already-settled highlight, so the next
     * block glides from it instead of entering from empty. Advances the animator
     * clock past the entrance and steps it once, like a frame tick would.
     */
    private fun seedSettledBlock(
        animator: HighlightAnimator,
        advance: (Long) -> Unit,
        key: Any,
        rects: List<HighlightRect>,
        enabled: Boolean = true
    ) {
        animator.rectsFor(key, rects, enabled = enabled, speedScale = 1f)
        advance(200_000_000)
        animator.settle()
        animator.rectsFor(key, rects, enabled = enabled, speedScale = 1f)
    }

    fun testFirstBlockInEditorEntersFromEmptyThenGlidesToNextBlock() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        // First highlight appears from empty: it fades in and collapses from the whole screen.
        animator.rectsFor("a", first, enabled = true, speedScale = 1f)
        assertTrue("first block enters with an animation", animator.isAnimating)
        assertTrue("first block is transparent at the start of the entrance", animator.entranceAlpha() < 0.05f)
        assertTrue("first block starts as the whole screen", animator.entranceProgress() < 0.05f)

        // Once the entrance finishes the first block rests at its own place.
        advance(160_000_000)
        val settledFirst = animator.rectsFor("a", first, enabled = true, speedScale = 1f)
        assertEquals("entrance settles on the first block", first, settledFirst)
        assertFalse("entrance stops when it finishes", animator.isAnimating)
        assertEquals("entrance is fully opaque when done", 1f, animator.entranceAlpha(), delta)

        // Moving to another block starts a glide from the old geometry.
        val moving = animator.rectsFor("b", second, enabled = true, speedScale = 1f)
        assertTrue("a move starts the animation", animator.isAnimating)
        assertEquals("glide starts at the old block", 10f, moving.first().left, delta)

        // Half way through the 160ms move at 1x the highlight is between the blocks.
        advance(80_000_000)
        val midway = animator.rectsFor("b", second, enabled = true, speedScale = 1f)
        assertTrue("midway the left edge is between the blocks", midway.first().left in 10f..200f)
        assertTrue("midway the top edge is between the lines", midway.first().top in 0f..40f)

        // Once the duration has passed it rests exactly on the target and stops.
        advance(100_000_000)
        val settled = animator.rectsFor("b", second, enabled = true, speedScale = 1f)
        assertEquals("animation rests on the target", second, settled)
        assertFalse("animation stops once it arrives", animator.isAnimating)
    }

    fun testHigherSpeedScaleFinishesTheSameMoveSooner() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        seedSettledBlock(animator, advance, "a", first)
        animator.rectsFor("b", second, enabled = true, speedScale = 3f)
        // 160ms / 3x ≈ 54ms; 60ms is enough for the fast move but not for a 1x one.
        advance(60_000_000)
        val fast = animator.rectsFor("b", second, enabled = true, speedScale = 3f)
        assertEquals("3x finishes the move in about a third of the time", second, fast)
        assertFalse(animator.isAnimating)
    }

    fun testShrinkingBlockEndsExactlyOnTheTargetGeometry() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val tall = listOf(
            HighlightRect(0f, 0f, 200f, 20f),
            HighlightRect(0f, 20f, 200f, 40f),
            HighlightRect(0f, 40f, 200f, 60f)
        )
        val single = listOf(HighlightRect(0f, 100f, 60f, 120f))

        seedSettledBlock(animator, advance, "a", tall)
        animator.rectsFor("b", single, enabled = true, speedScale = 1f)

        // Just before the move finishes, the outline has already converged on the
        // target's closing line, so the border lands without a final-frame snap.
        advance(158_000_000)
        val almostDone = animator.rectsFor("b", single, enabled = true, speedScale = 1f)
        assertTrue("move is still running just before the end", animator.isAnimating)
        assertEquals("all three old lines are still in flight", tall.size, almostDone.size)
        val closing = almostDone.last()
        assertEquals("the closing line rests on the target left", single[0].left, closing.left, 2f)
        assertEquals("the closing line rests on the target right", single[0].right, closing.right, 2f)
        assertEquals("the closing line rests on the target top", single[0].top, closing.top, 2f)
        assertEquals("the closing line rests on the target bottom", single[0].bottom, closing.bottom, 2f)

        // Once the duration has passed the resting geometry is exactly the target.
        advance(10_000_000)
        assertEquals("animation rests on the target", single, animator.rectsFor("b", single, enabled = true, speedScale = 1f))
    }

    fun testBorderDoesNotJumpWhenAShrinkingMoveEnds() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = """
            {
              one
              two
              three
            }
            {
              x
            }
        """.trimIndent()
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val block = com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter(editor)
        val bigPair = block.findClosetBracePair(text.indexOf("two"))!!
        val smallPair = block.findClosetBracePair(text.indexOf("x"))!!
        val animator = HighlightAnimator.forEditor(editor)
        try {
            state.enableBorder = true
            state.enableBackground = false
            state.animationSpeedScale = 1f
            animator.reset()
            var now = 0L
            animator.clock = { now }

            // Seed the geometry of the block the caret is leaving, as the caret
            // listener does, then create the highlighter of the block it enters.
            val bigRects = HighlightRenderer.targetRects(editor, bigPair.leftBrace.offset, bigPair.rightBrace.offset)
            animator.rectsFor(
                bigPair.leftBrace.offset to bigPair.rightBrace.offset,
                bigRects, enabled = true, speedScale = 1f
            )
            now = 200_000_000
            animator.settle()
            animator.rectsFor(
                bigPair.leftBrace.offset to bigPair.rightBrace.offset,
                bigRects, enabled = true, speedScale = 1f
            )
            val highlighter = block.highlightBracketBlock(smallPair)!!

            // One frame before the end the border must already be where the settled
            // border is; a difference there is the visible snap at the end of a move.
            // The move started at clock 200ms, so 158ms later is 358ms.
            now = 358_000_000
            val almostDone = paintFrame(editor, highlighter)
            now = 370_000_000
            val settled = paintFrame(editor, highlighter)

            var differing = 0
            for (y in 0 until settled.height) {
                for (x in 0 until settled.width) {
                    if (almostDone.getRGB(x, y) != settled.getRGB(x, y)) differing++
                }
            }
            assertEquals("the border must not change on the final frame of a move", 0, differing)
        } finally {
            animator.reset()
            animator.clock = { System.nanoTime() }
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testBackgroundFollowsBorderContourDuringAnimation() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = """
            {
              x
            }
            {
              one
              two
              three
            }
        """.trimIndent()
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val block = com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter(editor)
        val smallPair = block.findClosetBracePair(text.indexOf("x"))!!
        val bigPair = block.findClosetBracePair(text.indexOf("two"))!!
        val animator = HighlightAnimator.forEditor(editor)
        try {
            state.enableBorder = true
            state.enableBackground = true
            state.backgroundMode = com.github.hamfer.bracketblock.settings.BackgroundMode.SOLID
            state.solidBackgroundColor = 0xFFFF8000.toInt()
            state.animationSpeedScale = 1f
            animator.reset()
            var now = 0L
            animator.clock = { now }

            val smallRects = HighlightRenderer.targetRects(editor, smallPair.leftBrace.offset, smallPair.rightBrace.offset)
            animator.rectsFor(
                smallPair.leftBrace.offset to smallPair.rightBrace.offset,
                smallRects, enabled = true, speedScale = 1f
            )
            now = 200_000_000
            animator.settle()
            animator.rectsFor(
                smallPair.leftBrace.offset to smallPair.rightBrace.offset,
                smallRects, enabled = true, speedScale = 1f
            )
            val highlighter = block.highlightBracketBlock(bigPair)!!
            val key = highlighter.startOffset to highlighter.endOffset
            val target = HighlightRenderer.targetRects(editor, key.first, key.second)

            // The move started when the block was highlighted (clock 200ms); 60ms later
            // it is still in flight and the contour is wider than the growing lines.
            now = 260_000_000
            val inFlight = animator.rectsFor(key, target, enabled = true, speedScale = 1f)
            val closing = inFlight.last()
            val widest = inFlight.maxOf { it.right }
            // Mid-move the lines growing out of the old closing line are still narrower
            // than the widest body line, while the border contour already spans the full
            // width down to the closing line's top.
            val narrow = inFlight.dropLast(1).firstOrNull { it.right < widest - 2f && it.height > 1f }
            assertNotNull("mid-move a growing line is narrower than the widest line", narrow)

            val frame = paintFrame(editor, highlighter)
            val background = 0xFFFF8000.toInt()
            val gapX = ((narrow!!.right + widest) / 2f).toInt()
            val gapY = ((narrow.top + narrow.bottom) / 2f).toInt()
            assertEquals("background fills the contour beside a narrower growing line", background, frame.getRGB(gapX, gapY))

            // Below the closing line's top the outline steps in to the closing line, so the
            // area to the right of it is outside the border and must stay unpainted.
            val notchX = closing.right.toInt() + 3
            val notchY = closing.top.toInt() + 4
            assertTrue("notch sample sits right of the closing line", notchX < widest - 1)
            assertEquals("outside the contour stays transparent", 0, frame.getRGB(notchX, notchY))
            assertEquals(
                "inside the closing line is filled",
                background,
                frame.getRGB((closing.left + closing.right).toInt() / 2, notchY)
            )
        } finally {
            animator.reset()
            animator.clock = { System.nanoTime() }
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testEmptyTransitionsMorphGeometryTowardAndFromTheWholeScreen() {
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val (animator, advance) = controllableAnimator(editor)
        val block = listOf(HighlightRect(10f, 0f, 80f, 20f))

        // Fade-out: geometry expands from the block toward the whole editor content area.
        seedSettledBlock(animator, advance, "a", block)
        animator.presentEmpty(enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("fade-out starts at the block shape", 0f, animator.ghostExpandProgress(), 0.01f)
        advance(160_000_000)
        val halfExpand = animator.ghostExpandProgress()
        assertTrue("fade-out expands midway (was $halfExpand)", halfExpand in 0.3f..0.7f)

        // A block arriving mid-fade takes over the shape the ghost is painting right
        // now and its opacity, then glides from there to the block, instead of
        // snapping to the new block's stack or replaying the entrance from the screen.
        val viewport = HighlightShape.viewportRect(editor)
        val ghostShape = HighlightShape.ghostRectsAt(block, viewport, halfExpand)
        val ghostAlpha = animator.ghostAlpha()
        val target = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val arriving = animator.rectsFor("b", target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("the new block starts from the ghost shape on screen", ghostShape, arriving)
        assertEquals("opacity carries on from the fade", ghostAlpha, animator.entranceAlpha(), 0.02f)
        assertTrue("the transition is still animating toward the block", animator.isAnimating)
        advance(80_000_000)
        val laterRects = animator.rectsFor("b", target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertTrue("the shape keeps moving toward the block", laterRects != arriving)
        val laterAlpha = animator.entranceAlpha()
        assertTrue("opacity rises toward full (was $ghostAlpha, now $laterAlpha)",
            laterAlpha > ghostAlpha && laterAlpha <= 1f)
        advance(80_000_000)
        val settled = animator.rectsFor("b", target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("the empty cycle ends on the block itself", target, settled)
        assertFalse("the transition ends", animator.isAnimating)
        assertEquals("and at full opacity", 1f, animator.entranceAlpha(), delta)

        // The expansion reshapes the border and background toward the editor's
        // rectangular viewport: the block sits inside the editor, so every edge of the
        // morphed contour moves outward and the outline fills the editor at the end.
        val renderer = HighlightRenderer(
            gradientStops = emptyList(),
            borderStart = java.awt.Color.BLACK,
            borderEnd = java.awt.Color.BLACK,
            borderWidth = 1f
        )
        val probeBlock = listOf(
            HighlightRect(10f, 20f, 80f, 40f),
            HighlightRect(10f, 40f, 60f, 60f)
        )
        val blockHull = renderer.morphedContour(editor, probeBlock, 0f)
        val halfHull = renderer.morphedContour(editor, probeBlock, 0.5f)
        val fullHull = renderer.morphedContour(editor, probeBlock, 1f)
        val halfBounds = halfHull.bounds
        val blockBounds = blockHull.bounds
        assertTrue("half expansion moves the contour toward the viewport edges: block=$blockBounds half=$halfBounds",
            halfBounds.x < blockBounds.x &&
                halfBounds.y < blockBounds.y &&
                halfBounds.maxX > blockBounds.maxX &&
                halfBounds.maxY > blockBounds.maxY)
        val fullBounds = fullHull.bounds
        assertEquals("full expansion reaches the editor left edge", 0f, fullBounds.minX.toFloat(), 0.01f)
        assertEquals("full expansion reaches the editor top edge", 0f, fullBounds.minY.toFloat(), 0.01f)
        assertEquals("full expansion reaches the editor right edge", 560f, fullBounds.maxX.toFloat(), 0.01f)
        assertEquals("full expansion reaches the editor bottom edge", 280f, fullBounds.maxY.toFloat(), 0.01f)
        assertEquals("full expansion is a plain rectangle, not a stepped outline", 4, pathPointCount(fullHull))
    }

    fun testEntranceKeepsGoingWhenCaretMovesToAnotherBlock() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val (animator, advance) = controllableAnimator(editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))
        val viewport = HighlightShape.viewportRect(editor)

        // The first block appears from empty: its entrance clock starts at 0.
        animator.rectsFor("a", first, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertTrue("entrance is running", animator.isAnimating)
        assertTrue("entrance starts as the whole screen", animator.entranceProgress() < 0.05f)

        // Half-way through the entrance the caret moves to another block.
        advance(80_000_000)
        val halfway = animator.entranceProgress()
        assertTrue("entrance is half-way at 80ms (was $halfway)", halfway in 0.4f..0.6f)
        val alphaHalfway = animator.entranceAlpha()
        val shapeHalfway = HighlightShape.entranceRects(first, viewport, halfway)

        // Retargeting to the new block must not snap: the shape on screen is the
        // starting geometry and it glides from there to the new block over the time
        // the entrance had left, with opacity carrying on from what it reached.
        val retargeted = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("the retarget starts from the shape on screen, not the new block's stack", shapeHalfway, retargeted)
        assertEquals("opacity carries on at the retarget", alphaHalfway, animator.entranceAlpha(), delta)
        assertTrue("the new block is still entering", animator.isAnimating)
        assertFalse("the new block is not at its place yet", retargeted == second)

        // Half of the remaining time: the shape is on its way between the entrance
        // shape and the new block.
        advance(40_000_000)
        val midway = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        val midwayLeft = midway.first().left
        assertTrue(
            "midway the shape is between the entrance shape and the new block (was $midwayLeft)",
            midwayLeft > shapeHalfway.first().left && midwayLeft < second.first().left
        )
        assertTrue("midway opacity rises toward full", animator.entranceAlpha() > alphaHalfway)

        // The remaining time settles exactly on the new block, not the old one.
        advance(40_000_000)
        val settled = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("entrance settles on the block the caret moved to", second, settled)
        assertFalse("entrance stops once done", animator.isAnimating)
        assertEquals("entrance reaches full opacity", 1f, animator.entranceAlpha(), delta)
    }

    fun testEntranceReshapesMultilineContourInsteadOfCollapsingToBoundingBox() {
        val text = "func {\n    a\n} tail"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val renderer = HighlightRenderer(
            gradientStops = emptyList(),
            borderStart = java.awt.Color.BLACK,
            borderEnd = java.awt.Color.BLACK,
            borderWidth = 1f
        )
        // A multiline block with a step in the outline: the first line starts
        // indent-right (x 40), the body line spans the full width (x 10). Half-way the
        // first line spans x 20..320 (row y 10..90) and the body spans x 5..320
        // (row y 90..170), so the stepped outline must leave the left notch (left of
        // x=20 in the first line's row) unfilled, unlike a bounding-box rectangle.
        val stepBlock = listOf(
            HighlightRect(40f, 20f, 80f, 40f),
            HighlightRect(10f, 40f, 80f, 60f)
        )
        val half = renderer.morphedContour(editor, stepBlock, 0.5f)
        assertTrue("half-way the contour still has the stepped multiline outline", pathPointCount(half) > 4)
        val halfBounds = half.bounds
        assertTrue("stepped outline spans the viewport width at half-way", halfBounds.maxX > 300.0)
        // Top-left notch: left of the first line's stepped left edge (20) at its own row.
        assertFalse("area left of the first line's step stays outside the contour", half.contains(12.0, 15.0))
        assertTrue("the first line's row is painted at its own left edge", half.contains(30.0, 15.0))
        // Body row: the body line reaches further left than the first line.
        assertTrue("the body row is painted at its own left edge", half.contains(12.0, 120.0))
        // The contour is one connected stack: the body row is not detached from the first row.
        assertTrue("the body row connects to the first line's row", half.contains(30.0, 80.0))
    }

    fun testEntranceMorphKeepsTheLineStackContiguousAtEveryStep() {
        myFixture.configureByText(PlainTextFileType.INSTANCE, "func { a b c }")
        val viewport = HighlightRect(0f, 0f, 560f, 280f)
        val block = listOf(
            HighlightRect(40f, 20f, 80f, 40f),
            HighlightRect(10f, 40f, 80f, 60f),
            HighlightRect(10f, 60f, 60f, 80f)
        )
        for (step in 1..19) {
            val t = step / 20f
            val rects = HighlightShape.entranceRects(block, viewport, t)
            assertEquals("one rect per line at t=$t", block.size, rects.size)
            for (i in 0 until rects.size - 1) {
                assertEquals(
                    "line ${i + 1} starts where line $i ends at t=$t (no gap or overlap)",
                    rects[i].bottom, rects[i + 1].top, 0.01f
                )
            }
            assertTrue("first line starts below or at the viewport top at t=$t", rects.first().top >= -0.01f)
            assertTrue("last line ends at or above the viewport bottom at t=$t", rects.last().bottom <= viewport.bottom + 0.01f)
            assertTrue("lines stay top-to-bottom ordered at t=$t",
                (0 until rects.size - 1).all { rects[it].top <= rects[it + 1].top })
        }
        // The block's own left/right steps are lerped toward the viewport's edges and
        // land exactly on the block's own geometry at the end.
        assertEquals("entrance ends at the block's own geometry", block, HighlightShape.entranceRects(block, viewport, 1f + 1f))
        val nearEnd = HighlightShape.entranceRects(block, viewport, 0.95f)
        assertEquals("entrance approaches the block's geometry continuously", block[0].left, nearEnd[0].left, 2f)
        // The closing line's right edge is 5% of the way from the block back to the viewport.
        assertEquals("entrance approaches the block's geometry continuously",
            block.last().right + (viewport.right - block.last().right) * 0.05f, nearEnd.last().right, 1f)
    }

    fun testGhostMorphGrowsTheContiguousBlockShapeTowardTheViewport() {
        myFixture.configureByText(PlainTextFileType.INSTANCE, "func { a b c }")
        val viewport = HighlightRect(0f, 0f, 560f, 280f)
        val block = listOf(
            HighlightRect(40f, 20f, 80f, 40f),
            HighlightRect(10f, 40f, 80f, 60f),
            HighlightRect(10f, 60f, 60f, 80f)
        )
        var previousBounds: java.awt.Rectangle? = null
        for (step in 0..10) {
            val expand = step / 10f
            val rects = HighlightShape.ghostRectsAt(block, viewport, expand)
            for (i in 0 until rects.size - 1) {
                assertEquals("ghost keeps the line stack contiguous at expand=$expand",
                    rects[i].bottom, rects[i + 1].top, 0.01f)
            }
            val bounds = java.awt.Rectangle(
                rects.minOf { r -> r.left }.toInt(),
                rects.minOf { r -> r.top }.toInt(),
                (rects.maxOf { r -> r.right } - rects.minOf { r -> r.left }).toInt(),
                (rects.maxOf { r -> r.bottom } - rects.minOf { r -> r.top }).toInt()
            )
            val previous = previousBounds
            if (previous != null && expand > 0f) {
                assertTrue("ghost outline grows toward the viewport (was $previous, now $bounds at expand=$expand)",
                    bounds.x <= previous.x && bounds.y <= previous.y &&
                        bounds.maxX >= previous.maxX && bounds.maxY >= previous.maxY)
            }
            previousBounds = bounds
        }
        val full = HighlightShape.ghostRectsAt(block, viewport, 1f)
        assertEquals("fully expanded ghost starts at the viewport left", 0f, full.minOf { it.left }, 0.01f)
        assertEquals("fully expanded ghost ends at the viewport right", 560f, full.maxOf { it.right }, 0.01f)
        assertEquals("fully expanded ghost starts at the viewport top", 0f, full.first().top, 0.01f)
        assertEquals("fully expanded ghost ends at the viewport bottom", 280f, full.last().bottom, 0.01f)
        assertEquals("fade-out starts at the block's own contour", block, HighlightShape.ghostRectsAt(block, viewport, 0f))
    }

    fun testCaretMovingAcrossAGapMidEntranceContinuesInsteadOfRestarting() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first) middle (second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val animator = HighlightAnimator.forEditor(editor)
        animator.reset()
        var now = 0L
        animator.clock = { now }
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 1f
            state.animationCurve = AnimationCurve.LINEAR
            // A caret in the first block starts the entrance from empty.
            editor.caretModel.moveToOffset(text.indexOf("first") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("first block enters from empty", animator.isAnimating)
            val firstHighlighter = bracketHighlighters(editor).first()
            val firstTarget = HighlightRenderer.targetRects(
                editor, firstHighlighter.startOffset, firstHighlighter.endOffset
            )
            now += 80_000_000
            val midEntrance = animator.entranceProgress()
            assertTrue("entrance is half-way at 80ms (was $midEntrance)", midEntrance in 0.4f..0.6f)

            // The caret steps over the gap between the two blocks (what arrow keys do).
            editor.caretModel.moveToOffset(text.indexOf("middle") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("leaving to a gap starts the fade-out", animator.isGhosting)
            assertFalse("no highlight remains in the gap", bracketHighlighters(editor).any { it.startOffset != 0 })

            // The fade-out continues from the entrance's level: the shape expands on from
            // where the entrance had got to, at the entrance's opacity.
            val expandAfterGap = animator.ghostExpandProgress()
            val ghostAlpha = animator.ghostAlpha()
            assertEquals("fade-out continues from the entrance's expansion level", 1f - midEntrance, expandAfterGap, 0.05f)
            assertEquals("fade-out continues from the entrance's opacity", midEntrance, ghostAlpha, 0.05f)

            now += 40_000_000
            val expandLater = animator.ghostExpandProgress()
            assertTrue("fade-out keeps expanding after the gap (was $expandAfterGap, now $expandLater)",
                expandLater > expandAfterGap)

            // The caret lands in the second block: the transition continues from the shape
            // and opacity the fade had reached instead of snapping or restarting.
            val beforeArrival = animator.ghostExpandProgress()
            val alphaBeforeArrival = animator.ghostAlpha()
            val shapeBeforeArrival = HighlightShape.ghostRectsAt(
                firstTarget, HighlightShape.viewportRect(editor), beforeArrival
            )
            editor.caretModel.moveToOffset(text.indexOf("second") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertFalse("ghost ended when the new block arrived", animator.isGhosting)
            assertTrue("a highlight is active in the second block", bracketHighlighters(editor).isNotEmpty())
            assertTrue("the transition is still running", animator.isAnimating)
            val secondHighlighter = bracketHighlighters(editor).first()
            val secondTarget = HighlightRenderer.targetRects(
                editor, secondHighlighter.startOffset, secondHighlighter.endOffset
            )
            val secondKey = secondHighlighter.startOffset to secondHighlighter.endOffset
            val arrivalShape = animator.rectsFor(
                secondKey, secondTarget, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertEquals("the arriving block starts from the shape the ghost was painting", shapeBeforeArrival, arrivalShape)
            assertTrue("the arriving block keeps the opacity the fade had reached (was $alphaBeforeArrival, now ${animator.entranceAlpha()})",
                animator.entranceAlpha() >= alphaBeforeArrival - 0.05f)

            // It finishes within what was left of the transition, not a fresh full duration.
            now += 200_000_000
            animator.settle()
            val settled = animator.rectsFor(
                secondKey, secondTarget, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertEquals("the transition settles on the second block", secondTarget, settled)
            assertEquals("entrance settles at full opacity", 1f, animator.entranceAlpha(), delta)
            assertFalse("entrance finishes", animator.isAnimating)
        } finally {
            listener.dispose()
            animator.reset()
            animator.clock = { System.nanoTime() }
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testCaretJumpingToAnotherPairMidEntranceGlidesFromTheShapeOnScreen() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first) middle (second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val animator = HighlightAnimator.forEditor(editor)
        animator.reset()
        var now = 0L
        animator.clock = { now }
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 1f
            state.animationCurve = AnimationCurve.LINEAR
            editor.caretModel.moveToOffset(text.indexOf("first") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("first block enters from empty", animator.isAnimating)
            val firstHighlighter = bracketHighlighters(editor).first()
            val firstTarget = HighlightRenderer.targetRects(
                editor, firstHighlighter.startOffset, firstHighlighter.endOffset
            )
            now += 80_000_000
            val midEntrance = animator.entranceProgress()
            val midAlpha = animator.entranceAlpha()
            assertTrue("entrance is half-way at 80ms (was $midEntrance)", midEntrance in 0.4f..0.6f)
            val shapeBefore = HighlightShape.entranceRects(
                firstTarget, HighlightShape.viewportRect(editor), midEntrance
            )

            // Jump straight to the other pair (a click or word move), skipping the gap.
            editor.caretModel.moveToOffset(text.indexOf("second") + 1)
            UIUtil.dispatchAllInvocationEvents()
            val secondHighlighter = bracketHighlighters(editor).first()
            val secondTarget = HighlightRenderer.targetRects(
                editor, secondHighlighter.startOffset, secondHighlighter.endOffset
            )
            val secondKey = secondHighlighter.startOffset to secondHighlighter.endOffset
            val arrived = animator.rectsFor(
                secondKey, secondTarget, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertEquals("the highlight starts from the shape on screen at the jump", shapeBefore, arrived)
            assertEquals("opacity carries on from the entrance", midAlpha, animator.entranceAlpha(), 0.02f)
            assertTrue("the transition continues", animator.isAnimating)

            now += 40_000_000
            val midway = animator.rectsFor(
                secondKey, secondTarget, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertTrue(
                "midway the shape is on its way to the new block (was ${midway.first().left})",
                midway.first().left > shapeBefore.first().left && midway.first().left < secondTarget.first().left
            )
            assertTrue("opacity keeps rising", animator.entranceAlpha() > midAlpha)

            now += 40_000_000
            val settled = animator.rectsFor(
                secondKey, secondTarget, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertEquals("the glide settles on the new block", secondTarget, settled)
            assertFalse("the transition ends", animator.isAnimating)
            assertEquals("full opacity at the end", 1f, animator.entranceAlpha(), delta)
        } finally {
            listener.dispose()
            animator.reset()
            animator.clock = { System.nanoTime() }
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testCaretPassingASettledBlockAcrossAGapGlidesInsteadOfRestarting() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first) middle (second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val animator = HighlightAnimator.forEditor(editor)
        animator.reset()
        var now = 0L
        animator.clock = { now }
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 1f
            state.animationCurve = AnimationCurve.LINEAR
            editor.caretModel.moveToOffset(text.indexOf("first") + 1)
            UIUtil.dispatchAllInvocationEvents()
            now += 200_000_000
            animator.settle()
            val firstHighlighter = bracketHighlighters(editor).first()
            animator.rectsFor(
                firstHighlighter.startOffset to firstHighlighter.endOffset,
                HighlightRenderer.targetRects(editor, firstHighlighter.startOffset, firstHighlighter.endOffset),
                enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR
            )
            assertFalse("the first block is settled", animator.isAnimating)

            // The caret crosses the gap and lands in the second block before a frame is
            // painted: no fade is started, the highlight glides from the first block.
            editor.caretModel.moveToOffset(text.indexOf("middle") + 1)
            UIUtil.dispatchAllInvocationEvents()
            editor.caretModel.moveToOffset(text.indexOf("second") + 1)
            UIUtil.dispatchAllInvocationEvents()
            assertFalse("no ghost is left to fade", animator.isGhosting)
            assertTrue("a move is running", animator.isAnimating)
            assertEquals("the move is a glide, not an entrance from empty", 1f, animator.entranceProgress(), delta)
            val secondHighlighter = bracketHighlighters(editor).first()
            val target = HighlightRenderer.targetRects(editor, secondHighlighter.startOffset, secondHighlighter.endOffset)
            val start = animator.rectsFor(secondHighlighter.startOffset to secondHighlighter.endOffset, target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
            val firstRects = HighlightRenderer.targetRects(editor, firstHighlighter.startOffset, firstHighlighter.endOffset)
            assertEquals("the glide starts from the first block's geometry", firstRects.first().left, start.first().left, 0.01f)
            now += 80_000_000
            val midway = animator.rectsFor(secondHighlighter.startOffset to secondHighlighter.endOffset, target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
            assertTrue("midway the glide is between the two blocks", midway.first().left > firstRects.first().left)
            now += 80_000_000
            val settled = animator.rectsFor(secondHighlighter.startOffset to secondHighlighter.endOffset, target, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
            assertEquals("the glide settles on the second block", target, settled)
        } finally {
            listener.dispose()
            animator.reset()
            animator.clock = { System.nanoTime() }
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testGhostPaintFramesGrowFromTheBlockShapeToTheViewport() {
        myFixture.configureByText(PlainTextFileType.INSTANCE, "func {\n  a\n  b\n} tail")
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val renderer = HighlightRenderer(
            gradientStops = listOf(com.github.hamfer.bracketblock.settings.GradientStop(0f, 0xFF2244AA.toInt())),
            borderStart = java.awt.Color.BLACK,
            borderEnd = java.awt.Color.BLACK,
            borderWidth = 1f
        )
        val block = listOf(
            HighlightRect(40f, 20f, 80f, 40f),
            HighlightRect(10f, 40f, 80f, 60f)
        )
        fun paintGhostAt(expand: Float): BufferedImage {
            val image = BufferedImage(600, 320, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics() as Graphics2D
            try {
                renderer.paintGhost(editor, graphics, block, alpha = 1f, expand = expand)
            } finally {
                graphics.dispose()
            }
            return image
        }
        val blockFrame = paintGhostAt(0f)
        val halfFrame = paintGhostAt(0.5f)
        val fullFrame = paintGhostAt(1f)
        // expand=0: only the block is painted, the rest of the viewport stays empty.
        assertTrue("block shape is painted at expand=0", blockFrame.getRGB(40, 30) != 0)
        assertEquals("outside the block nothing is painted at expand=0", 0, blockFrame.getRGB(520, 260))
        // expand=0.5: the shape has grown toward the viewport but is not there yet.
        assertTrue("half-expanded ghost paints beyond the original block", halfFrame.getRGB(120, 30) != 0 || halfFrame.getRGB(500, 250) != 0)
        assertTrue("half-expanded ghost covers an interior point", halfFrame.getRGB(40, 30) != 0)
        // expand=1: the whole viewport is filled, corners included.
        for ((x, y) in listOf(2 to 2, 550 to 2, 2 to 270, 550 to 270, 280 to 140)) {
            assertTrue("full-expanded ghost fills the viewport at ($x,$y)", fullFrame.getRGB(x, y) != 0)
        }
        assertTrue("full-expanded ghost does not paint past the viewport",
            fullFrame.getRGB(590, 300) == 0)
    }

    private fun pathPointCount(path: java.awt.geom.Path2D): Int {
        var count = 0
        val iterator = path.getPathIterator(null)
        val coords = FloatArray(6)
        while (!iterator.isDone) {
            val segment = iterator.currentSegment(coords)
            if (segment == java.awt.geom.PathIterator.SEG_MOVETO ||
                segment == java.awt.geom.PathIterator.SEG_LINETO
            ) {
                count++
            }
            iterator.next()
        }
        return count
    }

    private fun paintFrame(
        editor: com.intellij.openapi.editor.Editor,
        highlighter: com.intellij.openapi.editor.markup.RangeHighlighter
    ): BufferedImage {
        val image = BufferedImage(400, 260, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics() as Graphics2D
        try {
            (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
        } finally {
            graphics.dispose()
        }
        return image
    }

    fun testAnimationOffSnapsToTheNewBlock() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        seedSettledBlock(animator, advance, "a", first)
        val moved = animator.rectsFor("b", second, enabled = false, speedScale = 1f)
        assertEquals("with animation off the highlight is at the new block at once", second, moved)
        assertFalse("no animation runs when the toggle is off", animator.isAnimating)
    }

    fun testResetForgetsPreviousGeometry() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        seedSettledBlock(animator, advance, "a", first)
        animator.reset()
        // After a reset there is no previous geometry to glide from: the next block
        // enters from empty instead of moving from the stale block.
        animator.rectsFor("b", second, enabled = true, speedScale = 1f)
        assertTrue("after a reset the next block enters from empty", animator.isAnimating)
        assertTrue("entrance starts transparent", animator.entranceAlpha() < 0.05f)
        assertTrue("entrance starts as the whole screen", animator.entranceProgress() < 0.05f)

        // Resetting during a move cancels it.
        animator.reset()
        animator.rectsFor("b", second, enabled = true, speedScale = 1f)
        animator.rectsFor("a", first, enabled = true, speedScale = 1f)
        assertTrue("a move is in flight", animator.isAnimating)
        animator.reset()
        assertFalse("reset cancels any in-flight move", animator.isAnimating)
    }

    fun testResetDuringAnEntranceCancelsIt() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, _) = controllableAnimator(myFixture.editor)
        val block = listOf(HighlightRect(10f, 0f, 80f, 20f))

        animator.rectsFor("a", block, enabled = true, speedScale = 1f)
        assertTrue("first block starts an entrance", animator.isAnimating)
        animator.reset()
        assertFalse("reset cancels the entrance", animator.isAnimating)
        assertEquals("reset silences the entrance alpha", 1f, animator.entranceAlpha(), delta)
        assertEquals("reset silences the entrance progress", 1f, animator.entranceProgress(), delta)
    }

    fun testCaretListenerAnimatesMovingHighlightAndRespectsToggle() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            // Slowest speed keeps the move in flight while the test dispatches events.
            state.animationSpeedScale = 0.1f

            // First block: highlight appears and enters from empty (fade + geometry from the screen).
            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            val firstHighlighter = bracketHighlighters(editor).firstOrNull()
            assertNotNull("caret in the first block creates a highlight", firstHighlighter)
            val firstAnimator = HighlightAnimator.forEditor(editor)
            assertTrue("first highlight enters from empty", firstAnimator.isAnimating)
            assertTrue("first highlight starts transparent", firstAnimator.entranceAlpha() < 0.05f)
            assertTrue("first highlight starts as the whole screen", firstAnimator.entranceProgress() < 0.05f)

            // Move caret to the second block: the new highlight starts gliding.
            editor.caretModel.moveToOffset(text.indexOf("second"))
            UIUtil.dispatchAllInvocationEvents()
            val secondHighlighter = bracketHighlighters(editor).firstOrNull()
            assertNotNull("caret in the second block creates a highlight", secondHighlighter)
            assertTrue(
                "moving the highlight starts the animation",
                HighlightAnimator.forEditor(editor).isAnimating
            )
            paint(editor, secondHighlighter!!)

            // With animation switched off the next move does not animate.
            state.enableAnimation = false
            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            assertFalse(
                "animation toggle off suppresses the move animation",
                HighlightAnimator.forEditor(editor).isAnimating
            )
        } finally {
            listener.dispose()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testSlowestSpeedTakesTenTimesTheBaseDuration() {
        val text = "(first)\n(second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        seedSettledBlock(animator, advance, "a", first)
        animator.rectsFor("b", second, enabled = true, speedScale = 0.1f)
        // 160ms / 0.1x = 1600ms; still in flight after 800ms.
        advance(800_000_000)
        val slowProgress = animator.rectsFor("b", second, enabled = true, speedScale = 0.1f)
        assertTrue(
            "at 0.1x an 800ms wait has not finished the ~1600ms move",
            slowProgress.first().left < second.first().left
        )
        assertTrue("slow move is still running", animator.isAnimating)
        advance(900_000_000)
        assertEquals(
            "the move finishes once its full duration has passed",
            second, animator.rectsFor("b", second, enabled = true, speedScale = 0.1f)
        )
    }

    fun testEmptyTransitionFadesOutTheRemovedBlock() {
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val block = listOf(HighlightRect(10f, 0f, 80f, 20f))

        seedSettledBlock(animator, advance, "a", block)
        var ended = 0
        animator.presentEmpty(enabled = true, speedScale = 1f, onEnd = { ended++ })

        assertTrue("removing the highlight starts the ghost fade", animator.isGhosting)
        assertEquals("ghost fades from the removed block's geometry", block, animator.fadingRects)
        assertEquals("ghost starts fully opaque", 1f, animator.ghostAlpha(), delta)

        advance(160_000_000)
        val midway = animator.ghostAlpha()
        assertTrue("ghost is partly transparent midway", midway > 0f && midway < 1f)

        advance(160_000_000)
        assertEquals("ghost reaches zero opacity at the 320ms end", 0f, animator.ghostAlpha(), delta)
        // The animator's frame tick ends the ghost; cancelling on demand ends it at once too.
        animator.cancelGhost()
        assertEquals("onEnd tells the owner to drop the marker once", 1, ended)
        assertFalse("the ghost is gone once it faded", animator.isGhosting)
    }

    fun testEmptyTransitionFadeAlphaDecreasesOverTime() {
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val block = listOf(HighlightRect(10f, 0f, 80f, 20f))
        seedSettledBlock(animator, advance, "a", block)
        animator.presentEmpty(enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)

        val start = animator.ghostAlpha()
        advance(160_000_000)
        val mid = animator.ghostAlpha()
        advance(160_000_000)
        val end = animator.ghostAlpha()
        assertEquals("linear fade starts at full opacity", 1f, start, 0.01f)
        assertTrue("linear fade is half faded at the 160ms midpoint", kotlin.math.abs(mid - 0.5f) < 0.05f)
        assertEquals("fade ends at zero after 320ms", 0f, end, 1e-6f)
    }

    fun testEmptyTransitionWithAnimationOffDropsTheGhostAtOnce() {
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val (animator, advance) = controllableAnimator(myFixture.editor)
        val block = listOf(HighlightRect(10f, 0f, 80f, 20f))

        seedSettledBlock(animator, advance, "a", block)
        var ended = 0
        animator.presentEmpty(enabled = false, speedScale = 1f, onEnd = { ended++ })

        assertFalse("no ghost when animation is off", animator.isGhosting)
        assertTrue("no fading geometry when animation is off", animator.fadingRects.isEmpty())
        assertEquals("owner is told at once when animation is off", 1, ended)
    }

    fun testHighlightAppearingWhileGhostFadesContinuesInsteadOfRestarting() {
        val text = "(first) middle (second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val (animator, advance) = controllableAnimator(editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        seedSettledBlock(animator, advance, "a", first)
        var ended = 0
        animator.presentEmpty(enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR, onEnd = { ended++ })
        assertEquals("ghost is fully opaque when it starts", 1f, animator.ghostAlpha(), delta)
        advance(10_000_000)
        val expandAtHandover = animator.ghostExpandProgress()
        val alphaAtHandover = animator.ghostAlpha()
        assertTrue("the fade has visibly left the block's own shape", expandAtHandover > 0.02f)
        val shapeAtHandover = HighlightShape.ghostRectsAt(
            first, HighlightShape.viewportRect(editor), expandAtHandover
        )

        // A new block arrives mid-fade: the ghost ends and the transition glides on
        // from the shape and opacity the fade had reached instead of snapping to the
        // new block or replaying the entrance from the screen at zero opacity.
        val rects = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertFalse("the ghost is replaced by the new block", animator.isGhosting)
        assertEquals("the ghost marker is released", 1, ended)
        assertTrue("the transition still runs", animator.isAnimating)
        assertEquals("the new block starts from the ghost shape on screen", shapeAtHandover, rects)
        assertFalse("the new block is not at its place yet", rects == second)
        assertEquals("the transition keeps the ghost's opacity",
            alphaAtHandover, animator.entranceAlpha(), 0.02f)

        advance(20_000_000)
        val midwayRects = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertTrue("the shape glides from the ghost toward the new block",
            midwayRects.first().left > shapeAtHandover.first().left &&
                midwayRects.first().left < second.first().left)
        val earlyAlpha = animator.entranceAlpha()
        assertTrue("opacity rises from the fade's level (was $alphaAtHandover, now $earlyAlpha)", earlyAlpha > alphaAtHandover)
        assertTrue("opacity stays within bounds", earlyAlpha <= 1f)

        // The transition had only the fade's remaining time to run.
        advance(290_000_000)
        val endRects = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        assertEquals("the transition completes at full opacity", 1f, animator.entranceAlpha(), delta)
        assertEquals("the transition completes at the block's own shape", 1f, animator.entranceProgress(), delta)
        assertFalse("transition stops when done", animator.isAnimating)
        assertEquals("settled block is at its own place", second, endRects)
    }

    fun testFadingInGlideTurnsIntoFadeWithoutSnapping() {
        val text = "(first) middle (second)"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val (animator, advance) = controllableAnimator(editor)
        val first = listOf(HighlightRect(10f, 0f, 80f, 20f))
        val second = listOf(HighlightRect(200f, 40f, 290f, 60f))

        // First block enters, then the caret jumps to the second block mid-entrance: the
        // shape on screen glides to the second block while fading in.
        animator.rectsFor("a", first, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        advance(80_000_000)
        animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        advance(40_000_000)
        val shapeBefore = animator.rectsFor("b", second, enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR)
        val alphaBefore = animator.entranceAlpha()
        assertTrue("the glide is still fading in (was $alphaBefore)", alphaBefore in 0.1f..0.95f)

        // Leaving all blocks mid-glide: the fade-out starts from the very shape on
        // screen at the same opacity, not from full opacity or a jumped geometry.
        animator.presentEmpty(enabled = true, speedScale = 1f, curve = AnimationCurve.LINEAR, onEnd = {})
        assertTrue("the glide turns into a fade", animator.isGhosting)
        assertEquals("fade starts from the shape on screen", shapeBefore, animator.fadingRects)
        assertEquals("fade keeps the opacity the glide had", alphaBefore, animator.ghostAlpha(), 0.02f)
        assertEquals("fade starts at that shape, no expansion jump", 0f, animator.ghostExpandProgress(), 0.02f)

        advance(20_000_000)
        assertTrue("fade keeps expanding", animator.ghostExpandProgress() > 0f)
        assertTrue("fade keeps fading from that opacity", animator.ghostAlpha() < alphaBefore)
    }

    fun testEmptyTransitionFromCaretListenerStartsGhostMarker() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 1f
            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            assertNotNull("caret in the block creates a highlight", bracketHighlighters(editor).firstOrNull())

            editor.caretModel.moveToOffset(text.indexOf("middle"))
            UIUtil.dispatchAllInvocationEvents()
            assertTrue("leaving all blocks clears the highlight", bracketHighlighters(editor).isEmpty())
            val animator = HighlightAnimator.forEditor(editor)
            assertTrue("leaving all blocks starts the fade-out", animator.isGhosting)
        } finally {
            listener.dispose()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testGhostIsPaintedInContentComponentNotClippedToGutter() {
        val previous = snapshot()
        val state = PluginSettings.getInstance().state
        val text = "(first) middle"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val listener = BracketBlockCaretListener(editor)
        try {
            state.enableAnimation = true
            state.animationSpeedScale = 0.1f
            val component = editor.component
            component.setSize(600, 300)
            component.doLayout()
            (editor as com.intellij.openapi.editor.ex.EditorEx).scrollPane?.setSize(600, 300)
            (editor as com.intellij.openapi.editor.ex.EditorEx).scrollPane?.doLayout()
            component.doLayout()
            val content = editor.contentComponent
            content.setSize(560, 280)
            content.doLayout()
            component.doLayout()
            editor.caretModel.moveToOffset(text.indexOf("first"))
            UIUtil.dispatchAllInvocationEvents()
            editor.caretModel.moveToOffset(text.indexOf("middle"))
            UIUtil.dispatchAllInvocationEvents()
            val ghost = editor.markupModel.allHighlighters.firstOrNull { it.customRenderer != null && it.startOffset == 0 }
            assertNotNull("the ghost uses a content range highlighter so it can paint past the gutter", ghost)
            assertEquals(
                "ghost highlighter spans the document, not a single gutter line",
                0 to editor.document.textLength,
                ghost!!.startOffset to ghost.endOffset
            )
        } finally {
            listener.dispose()
            PluginSettings.getInstance().loadState(previous)
        }
    }

    fun testFoldedBlockGeometryExpandsAcrossViewportWithoutCollapsing() {
        val text = "func {\n  a\n  b\n  c\n  d\n  e\n} tail"
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val component = editor.contentComponent
        component.setSize(560, 280)
        component.doLayout()
        val renderer = HighlightRenderer(
            gradientStops = emptyList(),
            borderStart = java.awt.Color.BLACK,
            borderEnd = java.awt.Color.BLACK,
            borderWidth = 1f
        )
        // Folding leaves the visible opening line plus a zero-height rect for folded content.
        val foldedBlock = listOf(
            HighlightRect(0f, 0f, 56f, 22f),
            HighlightRect(0f, 22f, 56f, 22f),
            HighlightRect(0f, 22f, 56f, 22f),
            HighlightRect(0f, 22f, 56f, 22f),
            HighlightRect(0f, 22f, 56f, 22f),
            HighlightRect(0f, 22f, 56f, 44f)
        )
        val half = renderer.morphedContour(editor, foldedBlock, 0.5f).bounds
        assertTrue("folded morph grows toward the editor top (top=${half.minY})", half.minY < 1.0)
        assertTrue("folded morph is not squeezed into a zero-height strip (height=${half.height})", half.height > 22.0)
        assertTrue("folded morph grows horizontally (right=${half.maxX})", half.maxX > 56.0)
        val full = renderer.morphedContour(editor, foldedBlock, 1f).bounds
        assertEquals("full viewport spans the editor width", 560f, full.width.toFloat(), 1f)
        assertEquals("full viewport spans the editor height", 280f, full.height.toFloat(), 1f)
    }

    fun testViewportRectUsesVisibleCanvasNotWholeDocumentHeight() {
        val text = (0 until 200).joinToString("\n") { "  line $it {" }
        myFixture.configureByText(PlainTextFileType.INSTANCE, text)
        val editor = myFixture.editor
        val ex = editor as com.intellij.openapi.editor.ex.EditorEx
        val component = editor.contentComponent
        ex.component.setSize(600, 300)
        ex.component.doLayout()
        ex.scrollPane?.setSize(600, 300)
        ex.scrollPane?.doLayout()
        component.setSize(560, 280)
        component.doLayout()
        ex.component.doLayout()
        val viewport = HighlightShape.viewportRect(editor)
        val expectedHeight = component.visibleRect.height.takeIf { it > 0 } ?: component.height
        assertEquals("viewport spans the visible height, not the document height", expectedHeight.toFloat(), viewport.bottom, 1f)
        assertTrue("viewport is not the whole document height (${viewport.bottom} vs pref=${component.preferredSize.height})",
            viewport.bottom < component.preferredSize.height - 1)
        val renderer = HighlightRenderer(
            gradientStops = emptyList(),
            borderStart = java.awt.Color.BLACK,
            borderEnd = java.awt.Color.BLACK,
            borderWidth = 1f
        )
        val block = listOf(HighlightRect(10f, 20f, 80f, 40f))
        val full = renderer.morphedContour(editor, block, 1f).bounds
        assertEquals("full expansion ends at the visible canvas bottom", expectedHeight.toFloat(), full.maxY.toFloat(), 1f)
    }

    private fun bracketHighlighters(editor: com.intellij.openapi.editor.Editor) =
        editor.markupModel.allHighlighters.filter { it.customRenderer is HighlightRenderer }

    private fun paint(
        editor: com.intellij.openapi.editor.Editor,
        highlighter: com.intellij.openapi.editor.markup.RangeHighlighter
    ) {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics() as Graphics2D
        try {
            (highlighter.customRenderer as HighlightRenderer).paint(editor, highlighter, graphics)
        } finally {
            graphics.dispose()
        }
    }
}
