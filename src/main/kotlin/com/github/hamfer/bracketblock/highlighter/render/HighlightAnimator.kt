package com.github.hamfer.bracketblock.highlighter.render

import com.github.hamfer.bracketblock.settings.AnimationCurve
import com.intellij.openapi.editor.Editor
import java.awt.GraphicsEnvironment
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Per-editor animation state for a moving highlight.
 *
 * The renderer is rebuilt every time the caret moves, so the geometry of the block
 * that is leaving cannot live on a renderer. This object keeps the last painted
 * geometry per editor as a [HighlightShape], morphs it toward the target block
 * (or out of the editor viewport), and repaints the editor on a frame thread until
 * the transition is done.
 *
 * State is keyed by the highlighted range, so repainting the same block (scroll,
 * settings apply) never restarts a move.
 */
class HighlightAnimator(private val editorRef: WeakReference<Editor>) {

    companion object {
        /** Length of a full move at 1x, before the user's speed scale divides it. */
        const val BASE_DURATION_MS = 160f

        /** Length of a ghost fade-out at 1x, before the speed scale divides it. */
        const val GHOST_DURATION_MS = 320f

        /**
         * Expansion (0 = block shape) below which a ghost fade that a new block
         * interrupts has not visibly left the block: the transition then continues as
         * a glide from that block instead of an entrance from the screen.
         */
        private const val GHOST_CONTINUATION_THRESHOLD = 0.02f

        /** Used when the monitor does not report a usable refresh rate. */
        private const val FALLBACK_FRAME_DELAY_MS = 16

        private val animators = WeakHashMap<Editor, HighlightAnimator>()

        fun forEditor(editor: Editor): HighlightAnimator = synchronized(animators) {
            animators.getOrPut(editor) { HighlightAnimator(WeakReference(editor)) }
        }

        /** Drops the animation state of a closed editor. */
        fun forget(editor: Editor) {
            synchronized(animators) {
                animators.remove(editor)?.stop()
            }
        }

        /** Stops and drops every animator, used when the plugin unloads. */
        internal fun clearAll() {
            synchronized(animators) {
                animators.values.forEach { it.stop() }
                animators.clear()
            }
        }

        /**
         * One frame of the monitor the editor is shown on, so the glide runs at the
         * display's own refresh rate. Falls back to ~60 Hz when the device reports no
         * rate (headless tests, remote sessions).
         */
        internal fun frameDelayMs(editor: Editor): Int {
            val rate = runCatching {
                editor.contentComponent.graphicsConfiguration?.device?.displayMode?.refreshRate
                    ?: GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .defaultScreenDevice.displayMode.refreshRate
            }.getOrDefault(0)
            return if (rate > 0) (1000.0 / rate).roundToInt().coerceAtLeast(1) else FALLBACK_FRAME_DELAY_MS
        }
    }

    private var from: List<HighlightRect> = emptyList()
    private var to: List<HighlightRect> = emptyList()
    private var current: List<HighlightRect> = emptyList()
    private var lastKey: Any? = null
    private var startNanos = 0L
    private var durationNanos = 0L
    private var moving = false
    private var curve: AnimationCurve = AnimationCurve.EASE_OUT

    /** Geometry the ghost highlight currently paints at (empty once it has fully faded out). */
    private var ghostRects: List<HighlightRect> = emptyList()

    /** True while the active animation is a ghost fade-out rather than a move. */
    private var ghosting = false

    /** True while the active animation is an entrance fade-in (a block from empty). */
    private var ghostsTarget = false

    /** Opacity the ghost fade starts at (0..1); 1 for a fresh fade, lower when continuing an entrance. */
    private var ghostAlphaStart = 1f

    /** Shape expansion (0 = block shape, 1 = screen) the ghost fade starts at; 0 for a fresh fade. */
    private var ghostExpandStart = 0f

    /**
     * Opacity the running glide starts at when it takes over an empty transition, so a
     * block arriving mid-fade glides in from the opacity the fade had reached. 1 for a
     * plain move between two blocks.
     */
    private var moveAlphaStart = 1f

    /** Invoked once a ghost finishes or is cancelled, so the owner can drop its marker. */
    private var onGhostEnd: (() -> Unit)? = null

    /** Time source; injectable so tests can advance the move without sleeping. */
    internal var clock: () -> Long = { System.nanoTime() }

    /** True while a highlight is gliding or a removed highlight is fading out. */
    val isAnimating: Boolean get() = moving

    /** True while the ghost of a removed highlight is fading out. */
    val isGhosting: Boolean get() = ghosting && ghostRects.isNotEmpty()

    /** Rectangles of the ghost currently fading out, or empty when nothing fades. */
    val fadingRects: List<HighlightRect> get() = ghostRects

    /**
     * Drops the remembered geometry and any running animation. The next block
     * enters from empty instead of gliding from a stale one; callers that apply
     * changes in place (settings, document edits) call [snapTo] afterwards so their
     * re-laid block does not replay the entrance.
     */
    fun reset() {
        stop()
        from = emptyList()
        to = emptyList()
        current = emptyList()
        lastKey = null
        ghostRects = emptyList()
        ghosting = false
        ghostAlphaStart = 1f
        ghostExpandStart = 0f
        onGhostEnd = null
    }

    /**
     * Shows [target] immediately with no transition and remembers it as the current
     * geometry, so the next caret move glides from it. Used by in-place updates
     * (settings apply, document edits) that must not replay an entrance.
     */
    fun snapTo(key: Any?, target: List<HighlightRect>) {
        stop()
        ghostRects = emptyList()
        ghosting = false
        ghostAlphaStart = 1f
        ghostExpandStart = 0f
        onGhostEnd = null
        lastKey = key
        from = target
        to = target
        current = target
    }

    /**
     * Ends a running ghost fade at once and tells its owner to drop the marker.
     * Does nothing when no ghost is fading.
     */
    fun cancelGhost() {
        if (!ghosting) return
        finishGhost()
    }

    /**
     * Tells the animator that a highlight with [key] was just created and now
     * covers [target]. Call this before the first paint so a moved highlight starts
     * gliding right away instead of first appearing in its new place.
     *
     * When a ghost is still fading out and a block arrives, the phase continues
     * instead of restarting or snapping: the shape the ghost is painting right now
     * glides to the new block at the opacity the fade had reached.
     */
    fun prepare(
        key: Any?,
        target: List<HighlightRect>,
        enabled: Boolean,
        speedScale: Float,
        curve: AnimationCurve = AnimationCurve.EASE_OUT
    ) {
        // Always follow the current curve, also for an in-flight move.
        this.curve = curve
        if (ghosting) {
            if (!enabled || target.isEmpty()) {
                // Ghost is ending or the new block has no geometry: snap to empty.
                ghostRects = emptyList()
                ghosting = false
                triggerGhostEnd()
            } else {
                // A block appeared while the previous one was fading out. Carry the
                // transition on rather than replaying an entrance from the screen.
                continueFromGhost(key, target, speedScale)
                return
            }
        }
        if (!enabled || target.isEmpty()) {
            stop()
            from = target
            to = target
            current = target
            lastKey = key
            return
        }
        // A block that is still entering from empty keeps its entrance when the caret
        // moves to another block: the target is retargeted in place and the phase
        // continues from where it is instead of restarting from the whole screen.
        // A repaint of the same block during its entrance just keeps running.
        if (ghostsTarget && moving && key != lastKey) {
            retargetEntrance(key, target)
            return
        }
        if (key == lastKey) {
            // Same block: keep an in-flight move, otherwise show fresh geometry.
            if (moving) return
            from = target
            to = target
            current = target
            return
        }

        // First highlight in this editor is also a transition from empty: there is no
        // earlier block to glide from, so it enters from the whole screen and fades in.
        if (current.isEmpty() && to.isEmpty() && !ghosting) {
            stop()
            lastKey = key
            from = target
            to = target
            current = target
            startEntrance(speedScale)
            return
        }

        // Start from the geometry on screen at this very moment (not the last painted
        // frame), so retargeting a running glide never jumps back by a frame.
        val startShape = currentRects().ifEmpty { to }
        from = startShape
        to = target
        lastKey = key
        moveAlphaStart = 1f
        durationNanos = duration(speedScale)
        current = startShape
        moving = true
        startTimer()
    }

    /** The editor viewport right now, or null when the editor is already gone. */
    private fun editorViewport(): HighlightRect? = editorRef.get()?.let { HighlightShape.viewportRect(it) }

    /**
     * Starts a glide from [fromRects] (the shape on screen right now) to [target].
     * [alphaStart] is the opacity the shape has right now, so taking over a faded
     * shape keeps its opacity and only fades in the rest of the way while it glides.
     * The phase runs for [durationNanos] from now, on the existing frame loop when
     * one is already ticking.
     */
    private fun startGlide(
        key: Any?,
        fromRects: List<HighlightRect>,
        target: List<HighlightRect>,
        alphaStart: Float,
        durationNanos: Long
    ) {
        ghostsTarget = false
        from = fromRects
        to = target
        current = fromRects
        lastKey = key
        moveAlphaStart = alphaStart.coerceIn(0f, 1f)
        this.durationNanos = durationNanos.coerceAtLeast(1L)
        moving = true
        startTimer()
    }

    /**
     * Retargets a running entrance to [target] without snapping: the shape on screen
     * (the old block's stack morphed partway toward the viewport) is captured as the
     * starting geometry and glides from there to the new block over the time the
     * entrance had left, its opacity continuing from what it had reached.
     */
    private fun retargetEntrance(key: Any?, target: List<HighlightRect>) {
        val elapsed = lazyElapsed()
        val remaining = durationNanos - elapsed
        if (remaining <= 0L) {
            from = target
            to = target
            current = target
            lastKey = key
            finish()
            return
        }
        val viewport = editorViewport()
        val progress = entranceProgress()
        val alpha = entranceAlpha()
        // The same shape the renderer just painted for the old block.
        val startShape = if (viewport != null) HighlightShape.entranceRects(to, viewport, progress) else to
        startGlide(key, startShape, target, alpha, remaining)
    }

    /**
     * A block arrived while the previous block's ghost was fading out. The shape the
     * ghost currently paints is captured and glided to [target] at the opacity the
     * ghost had reached, so the transition carries on instead of snapping to the new
     * block's geometry. If the fade has not visibly left the block's own shape (the
     * caret only passed over a gap between two blocks), this is a plain move and runs
     * for a normal move's duration; otherwise it uses the time the fade had left.
     */
    private fun continueFromGhost(key: Any?, target: List<HighlightRect>, speedScale: Float) {
        val ghostBlockRects = ghostRects
        val rawGhost = rawProgress()
        val expand = ghostExpandProgress()
        val alpha = ghostAlpha()
        val viewport = editorViewport()
        val startShape = if (viewport != null) {
            HighlightShape.ghostRectsAt(ghostBlockRects, viewport, expand)
        } else {
            ghostBlockRects
        }
        ghosting = false
        ghostRects = emptyList()
        triggerGhostEnd()
        val remaining = if (expand <= GHOST_CONTINUATION_THRESHOLD || rawGhost <= 0f) {
            duration(speedScale)
        } else {
            (durationNanos * (1f - rawGhost)).toLong().coerceAtLeast(1L)
        }
        startGlide(key, startShape, target, alpha, remaining)
    }

    /** Starts the fade-in of a block that appeared while no highlight was on screen. */
    private fun startEntrance(speedScale: Float) {
        durationNanos = duration(speedScale)
        moveAlphaStart = 1f
        ghostsTarget = true
        moving = true
        startTimer()
    }

    /**
     * The highlight that was on screen has been removed (caret left the block, the
     * block no longer qualifies). Starts a ghost fading out from its last geometry.
     * With animation off, or when nothing was shown, the ghost is dropped at once.
     * [onEnd] runs when the fade finishes or is cancelled, so the owner can remove
     * the ghost marker that hosts it.
     */
    fun presentEmpty(
        enabled: Boolean,
        speedScale: Float,
        curve: AnimationCurve = AnimationCurve.EASE_OUT,
        onEnd: () -> Unit = {}
    ) {
        this.curve = curve
        if (ghosting) {
            if (!enabled) {
                // Fade is being stopped (animation disabled): end it at once.
                val previousEnd = onGhostEnd
                finishGhost(notify = false)
                previousEnd?.invoke()
                onEnd()
                return
            }
            // Already fading: restart the fade with the new timing on the same ghost.
            onGhostEnd = onEnd
            durationNanos = duration(speedScale, GHOST_DURATION_MS)
            ghostAlphaStart = 1f
            ghostExpandStart = 0f
            moving = true
            startTimer()
            return
        }
        val ghostDuration = duration(speedScale, GHOST_DURATION_MS)
        // An entrance in flight turns into the fade-out of the very same block,
        // continuing from the expansion and opacity it has already reached instead
        // of snapping back to the block and replaying the fade from full opacity.
        if (ghostsTarget && moving && enabled) {
            val rawEntrance = rawProgress()
            val expand = 1f - entranceProgress()
            val alpha = entranceAlpha()
            val blockRects = to
            // The fade-out runs for the part of its own duration the entrance had
            // not reached yet, so the whole empty cycle keeps its pace.
            val remaining = if (rawEntrance >= 1f) {
                ghostDuration
            } else {
                (ghostDuration * (1f - rawEntrance)).toLong().coerceAtLeast(1L)
            }
            beginGhost(blockRects, alpha, expand, remaining, onEnd)
            return
        }
        // A glide that took over an empty transition (it is still fading in) turns into
        // the fade-out of the shape on screen, keeping its opacity instead of snapping
        // back to full and replaying the fade from the old block's own geometry.
        if (moving && !ghostsTarget && moveAlphaStart < 1f && enabled) {
            val raw = rawProgress()
            val liveShape = currentRects()
            val alpha = entranceAlpha()
            // If the glide finished on the way to this frame, the fade runs its full
            // duration from the target shape at full opacity.
            val remaining = if (moving) {
                (ghostDuration * (1f - raw)).toLong().coerceAtLeast(1L)
            } else {
                ghostDuration
            }
            if (liveShape.isNotEmpty()) {
                beginGhost(liveShape, alpha, 0f, remaining, onEnd)
                return
            }
        }
        // Capture the shape on screen at this moment (a running plain glide may have
        // advanced since the last frame) so the fade starts without a step.
        val previous = if (moving) currentRects().ifEmpty { to } else current.ifEmpty { to }
        if (!enabled || previous.isEmpty()) {
            reset()
            onEnd()
            return
        }
        // The clock is rebased when the frame loop actually starts ticking, so a
        // busy EDT right after the caret move cannot make the first fade expire
        // before its first frame is painted.
        beginGhost(previous, 1f, 0f, ghostDuration, onEnd)
    }

    /**
     * Switches to a ghost fade-out of [rects], starting at [expandStart] (0 = block
     * shape) and [alphaStart], running for [durationNanos]. Works whether the old
     * phase's loop is still ticking or not: [startTimer] rebases the clock and paints
     * the first fade frame at once.
     */
    private fun beginGhost(
        rects: List<HighlightRect>,
        alphaStart: Float,
        expandStart: Float,
        durationNanos: Long,
        onEnd: () -> Unit
    ) {
        from = emptyList()
        to = emptyList()
        current = emptyList()
        lastKey = null
        moveAlphaStart = 1f
        ghostsTarget = false
        ghostRects = rects
        ghosting = true
        ghostAlphaStart = alphaStart.coerceIn(0f, 1f)
        ghostExpandStart = expandStart.coerceIn(0f, 1f)
        onGhostEnd = onEnd
        this.durationNanos = durationNanos.coerceAtLeast(1L)
        moving = true
        startTimer()
    }

    /**
     * Advances the animation for [key]/[target] and returns the complete [HighlightShape]
     * to paint right now: the geometry (already morphed for an entrance) and its opacity.
     */
    fun shapeFor(
        key: Any?,
        target: List<HighlightRect>,
        enabled: Boolean,
        speedScale: Float,
        curve: AnimationCurve = AnimationCurve.EASE_OUT
    ): HighlightShape {
        prepare(key, target, enabled, speedScale, curve)
        if (!enabled || target.isEmpty()) return HighlightShape(target)
        if (!moving) {
            from = target
            to = target
            current = target
            return HighlightShape(target)
        }
        if (!ghostsTarget) {
            return HighlightShape(currentRects(), entranceAlpha())
        }
        if (lazyElapsed() >= durationNanos) {
            // Paint caught up with the clock before the timer tick settled the entrance.
            finish()
            return HighlightShape(to)
        }
        // While appearing from empty the block grows out of the full editor area line
        // by line, at the same time as it fades in. progress is 1 when no entrance
        // runs, so the block is painted as-is.
        val viewport = editorViewport()
        val progress = entranceProgress().coerceIn(0f, 1f)
        val rects = if (progress >= 1f || viewport == null) {
            to
        } else {
            HighlightShape.entranceRects(to, viewport, progress)
        }
        return HighlightShape(rects, entranceAlpha())
    }

    /**
     * Returns the geometry to paint right now: the target itself when animation
     * is off or no move is running, otherwise the current frame of the glide or
     * entrance toward [target].
     */
    fun rectsFor(
        key: Any?,
        target: List<HighlightRect>,
        enabled: Boolean,
        speedScale: Float,
        curve: AnimationCurve = AnimationCurve.EASE_OUT
    ): List<HighlightRect> = shapeFor(key, target, enabled, speedScale, curve).rects

    /**
     * The complete shape of the fading ghost at this moment, or null when nothing
     * is fading. Already expanded toward the viewport and carrying the current alpha.
     */
    fun ghostShape(): HighlightShape? {
        if (!ghosting || ghostRects.isEmpty()) return null
        val expand = ghostExpandProgress()
        val alpha = ghostAlpha()
        val viewport = editorViewport()
        val rects = if (viewport != null) {
            HighlightShape.ghostRectsAt(ghostRects, viewport, expand)
        } else {
            ghostRects
        }
        return HighlightShape(rects, alpha)
    }

    /** Opacity of the fading ghost, 1 at the start and 0 at the end. */
    fun ghostAlpha(): Float {
        if (!ghosting || ghostRects.isEmpty()) return 0f
        val elapsed = lazyElapsed()
        if (elapsed >= durationNanos) return 0f
        val t = (elapsed.toDouble() / durationNanos).coerceIn(0.0, 1.0)
        val start = ghostAlphaStart.coerceIn(0f, 1f)
        return (start * curve.transform(1.0 - t).toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Progress of a ghost fade-out (0 = block shape, 1 = full editor screen). The
     * shape expands toward the whole screen at the same time the opacity drops.
     * A fade that took over from an entrance starts partway expanded.
     */
    fun ghostExpandProgress(): Float {
        if (!ghosting || ghostRects.isEmpty()) return 1f
        val elapsed = lazyElapsed()
        if (elapsed >= durationNanos) return 1f
        val t = (elapsed.toDouble() / durationNanos).coerceIn(0.0, 1.0)
        val start = ghostExpandStart.coerceIn(0f, 1f)
        // Ease-out expansion aligned with the fade: shape leads opacity slightly.
        return (start + (1f - start) * curve.transform(t).toFloat()).coerceIn(0f, 1f)
    }

    /** Raw linear progress (0..1) of the running phase against its own clock. */
    private fun rawProgress(): Float {
        val elapsed = lazyElapsed()
        if (elapsed <= 0L) return 0f
        if (elapsed >= durationNanos) return 1f
        return (elapsed.toDouble() / durationNanos).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Progress of an entrance from empty: 0 at the start (geometry is the whole editor
     * screen) and 1 at the end (geometry is the target block). Always 1 when no entrance
     * is running.
     */
    fun entranceProgress(): Float {
        if (!ghostsTarget || !moving) return 1f
        val raw = rawProgress()
        if (raw >= 1f) return 1f
        return curve.transform(raw.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Opacity of a highlight that is appearing from empty: 0 at the start and 1 at
     * the end. A glide taking over an empty transition fades in from the opacity the
     * previous phase had reached. With animation off, or for a plain move between two
     * blocks, it is always 1.
     */
    fun entranceAlpha(): Float {
        if (!moving) return 1f
        val raw = rawProgress()
        if (raw >= 1f) return 1f
        val start = if (ghostsTarget) 0f else moveAlphaStart
        return lerpFromStart(start, raw)
    }

    /** Eases [raw] from the value the phase started with up to 1. */
    private fun lerpFromStart(start: Float, raw: Float): Float {
        val carried = start.coerceIn(0f, 1f)
        val eased = curve.transform(raw.toDouble()).toFloat()
        return (carried + (1f - carried) * eased).coerceIn(0f, 1f)
    }

    /** Elapsed nanoseconds, starting the clock on first use so the first frame is t=0. */
    private fun lazyElapsed(): Long = (clock() - startNanos).coerceAtLeast(0L)

    private fun duration(speedScale: Float, baseMs: Float = BASE_DURATION_MS): Long {
        val scale = speedScale.coerceIn(0.05f, 100f)
        return ((baseMs / scale) * 1_000_000f).toLong().coerceAtLeast(1L)
    }

    private fun currentRects(): List<HighlightRect> {
        if (!moving) return to
        val elapsed = lazyElapsed()
        if (elapsed >= durationNanos) {
            // Paint caught up with the clock before the timer tick did.
            finish()
            return to
        }
        if (ghostsTarget) return to
        val t = (elapsed.toDouble() / durationNanos).coerceIn(0.0, 1.0)
        current = HighlightShape.interpolateLists(from, to, curve.transform(t).toFloat())
        return current
    }

    private var frameThread: Thread? = null
    @Volatile private var frameLoopRunning = false
    @Volatile private var framePending = false

    private fun startTimer() {
        val running = frameThread != null
        if (!running) {
            val editor = editorRef.get() ?: return
            // Start the clock when the frame loop actually starts, not when the
            // caret moved: a busy EDT must not eat the first frames.
            startNanos = clock()
            val delay = frameDelayMs(editor).coerceAtLeast(1)
            frameLoopRunning = true
            framePending = false
            // A Swing Timer is clamped to the ~15ms Windows timer resolution, so on a
            // 144/180 Hz display it only ticks ~60 times a second and the glide looks
            // choppy. A dedicated daemon thread sleeps the real frame delay (Thread.sleep
            // has ~1ms precision here) and hands each frame to the EDT, skipping a frame
            // while the previous one is still queued so a slow paint cannot build a backlog.
            frameThread = Thread({
                while (frameLoopRunning) {
                    try {
                        Thread.sleep(delay.toLong())
                    } catch (_: InterruptedException) {
                        break
                    }
                    if (!frameLoopRunning) break
                    if (framePending) continue
                    framePending = true
                    javax.swing.SwingUtilities.invokeLater {
                        framePending = false
                        if (frameLoopRunning) tick()
                    }
                }
            }, "bracket-block-animation").apply {
                isDaemon = true
                start()
            }
        } else if (moving) {
            // Restarting a phase on a running loop: show its start state at once
            // and re-base the clock so the phase gets its full duration.
            startNanos = clock()
        }
        tick()
    }

    private fun tick() {
        val editor = editorRef.get()
        if (editor == null || editor.isDisposed) {
            stop()
            return
        }
        settle()
        repaintEditor(editor)
    }

    /**
     * Advances the running phase against the clock: settles a ghost or entrance
     * whose duration has passed, or refreshes the in-flight glide geometry.
     * [tick] calls this on the frame loop; tests call it to step the clock
     * without waiting for real frames.
     */
    internal fun settle() {
        if (ghosting) {
            if (ghostAlpha() <= 0f) finishGhost()
        } else if (ghostsTarget) {
            if (lazyElapsed() >= durationNanos) finish()
        } else if (moving) {
            currentRects()
        }
    }

    private fun finish() {
        from = to
        current = to
        ghostsTarget = false
        stop()
    }

    private fun finishGhost(notify: Boolean = true) {
        ghostRects = emptyList()
        ghosting = false
        stop()
        if (notify) triggerGhostEnd() else onGhostEnd = null
    }

    private fun triggerGhostEnd() {
        val callback = onGhostEnd
        onGhostEnd = null
        callback?.invoke()
    }

    private fun stop() {
        moving = false
        ghostsTarget = false
        moveAlphaStart = 1f
        frameLoopRunning = false
        framePending = false
        frameThread?.interrupt()
        frameThread = null
    }

    /** Repaints the editor content component (where custom renderers and the ghost paint). */
    private fun repaintEditor(editor: Editor) {
        editor.contentComponent.repaint()
    }
}
