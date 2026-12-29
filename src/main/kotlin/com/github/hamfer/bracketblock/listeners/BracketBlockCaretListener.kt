package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.bracketCategoryId
import com.github.hamfer.bracketblock.highlighter.BracketBlockHighlighter
import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.settings.PluginSettings
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.util.Disposer
import java.awt.Graphics
import java.awt.Graphics2D
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Keeps the block highlight in sync with the caret and document of one editor.
 *
 * Caret moves animate: moving between blocks glides, and going to/from no block
 * fades the old highlight out and the new one in. Settings and document edits
 * snap to the new geometry.
 */
class BracketBlockCaretListener(private val editor: Editor) : CaretListener, Disposable {
    private val highlighterList: ArrayList<RangeHighlighter> = ArrayList()
    private val bracketBlockHighlighter = BracketBlockHighlighter(editor)
    private var documentChangeInProgress = false
    private var refreshScheduled = false
    private var disposed = false

    /**
     * Marker highlighter that hosts the fade-out painter. It is added on demand and
     * removed as soon as the fade ends, so while nothing is fading there is no extra
     * markup. A range highlighter over the whole document is used (instead of a
     * gutter line marker) so the ghost is painted in the editor content component
     * and can grow across the entire editor, not clipped to the gutter.
     */
    private var ghostHighlighter: RangeHighlighter? = null

    private val ghostRenderer = CustomHighlighterRenderer { editor, _, g ->
        paintGhost(editor, g)
    }

    /** Renderer of the block that left, so the fade-out uses the same colours and border. */
    private var ghostRendererSource: HighlightRenderer? = null

    private fun paintGhost(editor: Editor, g: Graphics) {
        if (disposed || editor.isDisposed) return
        val animator = HighlightAnimator.forEditor(editor)
        val shape = animator.ghostShape() ?: return
        // Fade finished between the last tick and this repaint: clear the marker. The
        // animator itself also ends the fade on its next tick.
        if (shape.alpha <= 0f) {
            removeGhostHighlighter()
            return
        }
        val renderer = ghostRendererSource ?: createGhostRenderer()
        val g2 = g.create() as Graphics2D
        try {
            // Custom highlighters are painted in content-component coordinates, the
            // same space the highlight rects use, already translated by the editor.
            renderer.paintShape(g2, shape)
        } finally {
            g2.dispose()
        }
    }

    private fun createGhostRenderer(): HighlightRenderer {
        return HighlightRenderer.fromState(PluginSettings.getInstance().state).also { ghostRendererSource = it }
    }

    private fun ensureGhostHighlighter() {
        if (ghostHighlighter != null || disposed || editor.isDisposed) return
        if (editor.document.textLength <= 0) return
        val highlighter = editor.markupModel.addRangeHighlighter(
            0,
            editor.document.textLength,
            HighlighterLayer.LAST,
            null,
            HighlighterTargetArea.EXACT_RANGE
        )
        highlighter.customRenderer = ghostRenderer
        ghostHighlighter = highlighter
    }

    private fun removeGhostHighlighter() {
        val highlighter = ghostHighlighter ?: return
        ghostHighlighter = null
        ghostRendererSource = null
        if (!editor.isDisposed) {
            runCatching { editor.markupModel.removeHighlighter(highlighter) }
        }
    }

    companion object {
        /** Listeners of every open editor, so a settings change can repaint them all. */
        private val activeListeners = CopyOnWriteArraySet<BracketBlockCaretListener>()

        /** Rebuilds the highlight with the current settings in every live editor. */
        fun refreshAll() {
            val application = ApplicationManager.getApplication()
            if (application.isDispatchThread) {
                activeListeners.forEach { it.refresh() }
            } else {
                application.invokeLater { activeListeners.forEach { it.refresh() } }
            }
        }

        /** Detaches every live editor listener, used when the plugin unloads/updates. */
        internal fun disposeAllListeners() {
            activeListeners.toList().forEach { listener ->
                runCatching { listener.disposeInternal(forgetAnimator = true) }
            }
            activeListeners.clear()
            HighlightAnimator.clearAll()
        }
    }

    private val documentListener = object : DocumentListener {
        override fun beforeDocumentChange(event: DocumentEvent) {
            documentChangeInProgress = true
        }

        override fun documentChanged(event: DocumentEvent) {
            documentChangeInProgress = false
            scheduleRefresh()
        }
    }

    private val documentListenerDisposable = Disposer.newDisposable("bracketblock.caret.document")

    init {
        // A second listener for the same editor would create duplicate highlighters and
        // drive the same animator twice; the newest listener takes over.
        activeListeners.filter { it.editor === editor && it !== this }.forEach { it.disposeForReplacement() }
        editor.caretModel.addCaretListener(this)
        editor.document.addDocumentListener(documentListener, documentListenerDisposable)
        activeListeners.add(this)
    }

    override fun caretPositionChanged(event: CaretEvent) {
        if (!disposed && !editor.isDisposed && !documentChangeInProgress && !refreshScheduled) {
            highlightBracketBlock()
        }
    }

    /** Re-creates the highlight so a settings change takes effect immediately. */
    fun refresh() {
        if (disposed || editor.isDisposed) return
        removeGhostHighlighter()
        highlightBracketBlock(snap = true)
    }

    private fun scheduleRefresh() {
        if (refreshScheduled || disposed) return
        refreshScheduled = true
        ApplicationManager.getApplication().invokeLater {
            refreshScheduled = false
            if (!disposed && !editor.isDisposed) {
                // A document edit re-lays the same block; only caret moves animate.
                removeGhostHighlighter()
                highlightBracketBlock(snap = true)
            }
        }
    }

    /**
     * Rebuilds the highlight for the caret. With [snap] the highlight is placed at
     * its geometry at once and no transition runs: settings apply and document
     * edits re-lay the block in place, only caret moves animate.
     */
    private fun highlightBracketBlock(snap: Boolean = false) {
        val bracePair = bracketBlockHighlighter.findClosetBracePair(editor.caretModel.offset)
        val previous = highlighterList.firstOrNull()
        val previousRenderer = previous?.customRenderer as? HighlightRenderer
        bracketBlockHighlighter.clearHighlight(highlighterList)

        // Keep the animator's memory of the last block: moving the caret between two
        // blocks can pass through positions with no block, and the glide should still
        // start from the block the highlight is leaving.
        val newHighlighter = bracketBlockHighlighter.highlightBracketBlock(bracePair)
        val animator = HighlightAnimator.forEditor(editor)
        if (newHighlighter == null) {
            if (snap) {
                animator.reset()
                removeGhostHighlighter()
            } else {
                // The highlight went away (caret left all blocks): fade it out instead of
                // popping. Only do this when a highlight was actually visible before.
                if (previous != null && previousRenderer != null) {
                    ghostRendererSource = previousRenderer
                    startEmptyTransition()
                } else if (previous != null) {
                    // The previous highlight was removed and no ghost is kept: snap.
                    animator.reset()
                    removeGhostHighlighter()
                }
            }
            return
        }
        highlighterList.add(newHighlighter)
        val key = newHighlighter.startOffset to newHighlighter.endOffset
        if (snap) {
            val state = PluginSettings.getInstance().state
            val rects = HighlightRenderer.targetRects(
                editor, newHighlighter.startOffset, newHighlighter.endOffset, state,
                newHighlighter.bracketCategoryId
            )
            animator.snapTo(key, rects)
            removeGhostHighlighter()
            editor.contentComponent.repaint()
            editor.component.repaint()
            return
        }
        // A new block replaces any fading ghost; prepare() turns a running fade into
        // an entrance from empty and also seeds the geometry for a move.
        val state = PluginSettings.getInstance().state
        val rects = HighlightRenderer.targetRects(
            editor, newHighlighter.startOffset, newHighlighter.endOffset, state,
            newHighlighter.bracketCategoryId
        )
        animator.prepare(key, rects, state.enableAnimation, state.animationSpeedScale, state.animationCurve)
        // Ghost ending inside prepare() may already have called removeGhostHighlighter;
        // make sure no stale marker survives when the new block has no geometry.
        if (!animator.isGhosting) {
            removeGhostHighlighter()
        }
        editor.contentComponent.repaint()
        editor.component.repaint()
    }

    private fun startEmptyTransition() {
        val state = PluginSettings.getInstance().state
        val animator = HighlightAnimator.forEditor(editor)
        animator.presentEmpty(
            enabled = state.enableAnimation,
            speedScale = state.animationSpeedScale,
            curve = state.animationCurve,
            onEnd = { removeGhostHighlighter() }
        )
        if (animator.isGhosting) {
            ensureGhostHighlighter()
            editor.contentComponent.repaint()
            editor.component.repaint()
        } else {
            removeGhostHighlighter()
        }
    }

    override fun dispose() {
        disposeInternal(forgetAnimator = true)
    }

    /** Detaches this listener while keeping the shared animator for its replacement. */
    private fun disposeForReplacement() {
        disposeInternal(forgetAnimator = false)
    }

    private fun disposeInternal(forgetAnimator: Boolean) {
        if (disposed) return
        disposed = true
        activeListeners.remove(this)
        editor.caretModel.removeCaretListener(this)
        Disposer.dispose(documentListenerDisposable)
        if (forgetAnimator) {
            HighlightAnimator.forget(editor)
        }
        removeGhostHighlighter()
        if (!editor.isDisposed) {
            bracketBlockHighlighter.clearHighlight(highlighterList)
        }
    }
}
