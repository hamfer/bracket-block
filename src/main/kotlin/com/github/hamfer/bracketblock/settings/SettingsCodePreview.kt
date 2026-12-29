package com.github.hamfer.bracketblock.settings

import com.github.hamfer.bracketblock.brace.bracketCategoryId
import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BraceListener
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.PREVIEW_DOCUMENT_KEY
import com.github.hamfer.bracketblock.listeners.StrategyBraceListener
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.fileTypes.UnknownFileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.nio.charset.StandardCharsets
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.ScrollPaneConstants

/** One sample shown in the settings code preview. */
data class PreviewSample(
    val displayName: String,
    val fileName: String,
    val languageIds: Set<String> = emptySet()
) {
    override fun toString(): String = displayName

    companion object {
        val ALL: List<PreviewSample> = listOf(
            PreviewSample("Java", "Sample.java", setOf("java")),
            PreviewSample("Kotlin", "Sample.kt", setOf("kotlin")),
            PreviewSample("JavaScript", "Sample.js", setOf("javascript")),
            PreviewSample("TypeScript", "Sample.ts", setOf("typescript")),
            PreviewSample("HTML", "Sample.html", setOf("html", "xhtml")),
            PreviewSample("Vue", "Sample.vue", setOf("vue", "vuejs", "vue.js")),
            PreviewSample("XML", "Sample.xml", setOf("xml")),
            PreviewSample("JSON", "Sample.json", setOf("json")),
            PreviewSample("Yaml", "Sample.yaml", setOf("yaml", "yml")),
            PreviewSample("TOML", "Sample.toml", setOf("toml")),
            PreviewSample("Python", "Sample.py", setOf("python")),
            PreviewSample("React", "Sample.jsx", setOf("react", "jsx", "tsx", "javascript", "typescript")),
            PreviewSample("PHP", "Sample.php", setOf("php")),
            PreviewSample("SQL", "Sample.sql", setOf("sql")),
            PreviewSample("C", "Sample.c", setOf("c")),
            PreviewSample("C++", "Sample.cpp", setOf("cpp", "c++")),
            PreviewSample("C#", "Sample.cs", setOf("csharp", "C#")),
            PreviewSample("Rust", "Sample.rs", setOf("rust")),
            PreviewSample("Ruby", "Sample.rb", setOf("ruby")),
            PreviewSample("Scala", "Sample.scala", setOf("scala")),
            PreviewSample("CSS", "Sample.css", setOf("css")),
            PreviewSample("Go", "Sample.go", setOf("go")),
            PreviewSample("Groovy", "Sample.groovy", setOf("groovy")),
            PreviewSample("Markdown", "Sample.md", setOf("markdown", "md")),
            PreviewSample("Plain Text", "Sample.txt")
        )

        /** Samples whose language plugin is installed; plain text is always available. */
        val installed: List<PreviewSample>
            get() = ALL.filter { it.languageIds.isEmpty() || BraceListenerFactory.isInstalled(it.languageIds) }

        /** Fixed sample for a language settings tab. */
        fun forLanguage(languageId: String): PreviewSample = when (languageId) {
            "default" -> ALL.first { it.fileName == "Sample.txt" }
            "javascript_typescript" -> ALL.first { it.fileName == "Sample.js" }
            "html" -> ALL.first { it.fileName == "Sample.html" }
            "vue" -> ALL.first { it.fileName == "Sample.vue" }
            else -> ALL.firstOrNull { languageId in it.languageIds } ?: ALL.last()
        }
    }
}

/**
 * Live code preview shown next to the settings.
 *
 * It owns its editor and its own scroll bars. Its text is editable but never saved:
 * each time the settings are opened the preview starts from the sample again.
 * Highlighting reads the draft state supplied by [stateProvider], so it follows
 * control changes before Apply is pressed.
 */
class SettingsCodePreview(
    private val stateProvider: () -> PluginSettingsState,
    private val sample: PreviewSample? = null
) : Disposable {

    private val languageCombo = ComboBox(PreviewSample.installed.toTypedArray())

    private val editorContainer = JPanel(BorderLayout())
    private val panel: JPanel = object : JPanel(BorderLayout()) {
        // Never let the preview force the settings dialog to grow or scroll.
        override fun getMinimumSize(): Dimension = Dimension(0, 0)
    }

    private var editor: Editor? = null
    private var listener: BraceListener? = null
    private var currentHighlighter: RangeHighlighter? = null
    private var caretListener: CaretListener? = null
    private var documentListenerDisposable: Disposable? = null
    private var ghostHighlighter: RangeHighlighter? = null
    private var ghostRendererSource: HighlightRenderer? = null
    private val ghostRenderer = CustomHighlighterRenderer { ed, _, g -> paintGhost(ed, g) }
    private var disposed = false

    val component: JComponent get() = panel

    /** The preview editor, or null when no preview editor could be created. */
    fun getEditor(): Editor? {
        ensureEditor()
        return editor
    }

    /** Sample for this preview; fixed for language tabs, combo-driven otherwise. */
    private fun getCurrentSample(): PreviewSample? =
        sample ?: (languageCombo.selectedItem as? PreviewSample)

    init {
        panel.border = JBUI.Borders.compound(
            JBUI.Borders.customLine(JBColor.border(), 0, 1, 0, 0),
            JBUI.Borders.empty()
        )
        editorContainer.preferredSize = Dimension(JBUI.scale(520), JBUI.scale(560))
        editorContainer.minimumSize = Dimension(0, 0)

        val topBar = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            border = JBUI.Borders.empty(6, 8)
        }
        languageCombo.maximumSize = Dimension(JBUI.scale(180), JBUI.scale(28))
        languageCombo.preferredSize = Dimension(JBUI.scale(180), JBUI.scale(28))
        languageCombo.minimumSize = Dimension(JBUI.scale(120), JBUI.scale(28))
        if (sample != null) {
            topBar.add(JBLabel("Preview — ${sample.displayName}"))
            topBar.add(Box.createHorizontalStrut(JBUI.scale(8)))
            topBar.add(JBLabel("Edit the sample to test highlighting; changes are not saved."))
            topBar.add(Box.createHorizontalGlue())
        } else {
            topBar.add(JBLabel("Sample language:"))
            topBar.add(Box.createHorizontalStrut(JBUI.scale(8)))
            topBar.add(languageCombo)
            topBar.add(Box.createHorizontalGlue())
        }

        panel.add(topBar, BorderLayout.NORTH)
        panel.add(editorContainer, BorderLayout.CENTER)

        languageCombo.addActionListener {
            if (disposed || editor == null || sample != null) return@addActionListener
            (languageCombo.selectedItem as? PreviewSample)?.let { openSample(it) }
        }
        languageCombo.selectedIndex = 0
    }

    private fun ensureEditor() {
        if (disposed || editor != null) return
        val sample = getCurrentSample() ?: PreviewSample.installed.firstOrNull() ?: return
        openSample(sample)
    }

    /** Reloads the sample for the selected language, discarding preview edits. */
    fun resetToSample() {
        if (editor == null) return
        getCurrentSample()?.let { openSample(it) }
    }

    /** Rebuilds the highlight with the latest draft settings. */
    fun refresh() {
        val ed = editor ?: return
        if (disposed || ed.isDisposed) return
        HighlightAnimator.forEditor(ed).reset()
        removeGhostHighlighter()
        highlight(snap = true)
        ed.contentComponent.repaint()
    }

    private fun openSample(sample: PreviewSample) {
        if (disposed) return
        releaseEditor()

        val text = loadSample(sample)
        val project = resolveProject()
        val fileType = resolveFileType(sample)

        var psi: PsiFile? = null
        var document: Document? = null
        if (project != null) {
            try {
                val created = ApplicationManager.getApplication()
                    .runReadAction<Pair<PsiFile, Document?>, RuntimeException> {
                    val file = PsiFileFactory.getInstance(project)
                        .createFileFromText(sample.fileName, fileType, text)
                    file to PsiDocumentManager.getInstance(project).getDocument(file)
                }
                psi = created.first
                document = created.second
            } catch (_: Throwable) {
                // Fall back to a plain document/editor below.
            }
        }
        val doc = document ?: EditorFactory.getInstance().createDocument(text)
        doc.putUserData(PREVIEW_DOCUMENT_KEY, true)

        val ed = try {
            if (project != null) {
                EditorFactory.getInstance().createEditor(doc, project, fileType, false)
            } else {
                EditorFactory.getInstance().createEditor(doc)
            }
        } catch (_: Throwable) {
            EditorFactory.getInstance().createEditor(doc)
        }
        configureEditor(ed)

        val createdListener = BraceListenerFactory.createListener(ed, psi)
        (createdListener as? StrategyBraceListener)?.previewStateProvider = stateProvider

        val caret = object : CaretListener {
            override fun caretPositionChanged(event: CaretEvent) {
                if (editor === ed && !ed.isDisposed) highlight()
            }
        }
        val docListener = object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                ApplicationManager.getApplication().invokeLater {
                    if (editor === ed && !ed.isDisposed) {
                        HighlightAnimator.forEditor(ed).reset()
                        highlight(snap = true)
                    }
                }
            }
        }
        val docDisposable = Disposer.newDisposable("bracketblock.preview.document")
        ed.caretModel.addCaretListener(caret)
        doc.addDocumentListener(docListener, docDisposable)

        editor = ed
        listener = createdListener
        caretListener = caret
        documentListenerDisposable = docDisposable

        val scroll = (ed as? EditorEx)?.scrollPane ?: JBScrollPane(ed.component)
        scroll.verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
        scroll.horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED
        editorContainer.removeAll()
        editorContainer.add(scroll, BorderLayout.CENTER)
        editorContainer.revalidate()
        editorContainer.repaint()

        val initialOffset = findInitialCaretOffset(createdListener, doc.immutableCharSequence)
        ed.caretModel.moveToOffset(initialOffset)
        highlight(snap = true)
    }

    private fun configureEditor(ed: Editor) {
        val settings = ed.settings
        settings.isLineMarkerAreaShown = false
        settings.isFoldingOutlineShown = false
        settings.isIndentGuidesShown = false
        settings.isRightMarginShown = false
        settings.isWhitespacesShown = false
        settings.isCaretRowShown = true
        settings.additionalLinesCount = 0
    }

    private fun releaseEditor() {
        val ed = editor ?: return
        clearHighlighter(ed)
        removeGhostHighlighter()
        caretListener?.let { runCatching { ed.caretModel.removeCaretListener(it) } }
        documentListenerDisposable?.let { runCatching { Disposer.dispose(it) } }
        runCatching { HighlightAnimator.forget(ed) }
        runCatching { EditorFactory.getInstance().releaseEditor(ed) }
        editor = null
        listener = null
        caretListener = null
        documentListenerDisposable = null
    }

    /**
     * Highlights the block at the caret. With [snap] the highlight is placed at its
     * geometry at once (sample loaded, settings refreshed, document edited); only
     * caret moves in the preview animate.
     */
    private fun highlight(snap: Boolean = false) {
        val ed = editor ?: return
        if (ed.isDisposed) return
        val previous = currentHighlighter
        val previousRenderer = previous?.customRenderer as? HighlightRenderer
        clearHighlighter(ed)
        val animator = HighlightAnimator.forEditor(ed)
        val l = listener ?: return
        val pair = l.findClosestBracePair(ed.caretModel.offset)
        if (pair == null) {
            if (snap) {
                animator.reset()
                removeGhostHighlighter()
            } else if (previous != null && previousRenderer != null) {
                // The caret left all blocks: fade the old highlight out.
                ghostRendererSource = previousRenderer
                startEmptyTransition(ed)
            } else if (previous != null) {
                animator.reset()
                removeGhostHighlighter()
            }
            return
        }
        val highlighter = l.highlight(pair) ?: return
        currentHighlighter = highlighter
        if (snap) {
            val state = stateProvider()
            val start = highlighter.startOffset.coerceIn(0, ed.document.textLength)
            val end = highlighter.endOffset.coerceIn(start, ed.document.textLength)
            val rects = HighlightRenderer.targetRects(ed, start, end, state, highlighter.bracketCategoryId)
            animator.snapTo(start to end, rects)
            removeGhostHighlighter()
            ed.contentComponent.repaint()
            ed.component.repaint()
            return
        }
        // A new block replaces any fading ghost; prepare() already ran inside
        // l.highlight() and turns a running fade into an entrance or a glide.
        if (!animator.isGhosting) removeGhostHighlighter()
        ed.contentComponent.repaint()
        ed.component.repaint()
    }

    private fun clearHighlighter(ed: Editor) {
        val highlighter = currentHighlighter ?: return
        currentHighlighter = null
        runCatching { ed.markupModel.removeHighlighter(highlighter) }
    }

    private fun startEmptyTransition(ed: Editor) {
        val state = stateProvider()
        val animator = HighlightAnimator.forEditor(ed)
        animator.presentEmpty(
            enabled = state.enableAnimation,
            speedScale = state.animationSpeedScale,
            curve = state.animationCurve,
            onEnd = { removeGhostHighlighter() }
        )
        if (animator.isGhosting) {
            ensureGhostHighlighter(ed)
            ed.contentComponent.repaint()
            ed.component.repaint()
        } else {
            removeGhostHighlighter()
        }
    }

    private fun paintGhost(ed: Editor, g: Graphics) {
        if (disposed || ed.isDisposed) return
        val shape = HighlightAnimator.forEditor(ed).ghostShape() ?: return
        if (shape.alpha <= 0f) {
            removeGhostHighlighter()
            return
        }
        val renderer = ghostRendererSource ?: HighlightRenderer.fromState(stateProvider())
            .also { ghostRendererSource = it }
        val g2 = g.create() as Graphics2D
        try {
            renderer.paintShape(g2, shape)
        } finally {
            g2.dispose()
        }
    }

    private fun ensureGhostHighlighter(ed: Editor) {
        if (ghostHighlighter != null || disposed || ed.isDisposed) return
        if (ed.document.textLength <= 0) return
        val highlighter = ed.markupModel.addRangeHighlighter(
            0,
            ed.document.textLength,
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
        val ed = editor
        if (ed != null && !ed.isDisposed) {
            runCatching { ed.markupModel.removeHighlighter(highlighter) }
        }
    }

    /**
     * First delimiter that yields a highlightable pair. Scanning the delimiters
     * (instead of every character) skips braces that live inside comments.
     */
    private fun findInitialCaretOffset(l: BraceListener, text: CharSequence): Int {
        for (i in text.indices) {
            if (text[i] == '{' || text[i] == '(' || text[i] == '[' || text[i] == '<') {
                val offset = (i + 1).coerceAtMost(text.length)
                if (l.findClosestBracePair(offset) != null) return offset
            }
        }
        return 0
    }

    private fun loadSample(sample: PreviewSample): String {
        val stream = javaClass.getResourceAsStream("/sample/${sample.fileName}") ?: return ""
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun resolveProject(): Project? {
        val manager = ProjectManager.getInstance()
        return manager.openProjects.lastOrNull { !it.isDisposed }
            ?: runCatching { manager.defaultProject }.getOrNull()
    }

    private fun resolveFileType(sample: PreviewSample): FileType {
        val fileType = FileTypeManager.getInstance().getFileTypeByFileName(sample.fileName)
        return if (fileType == UnknownFileType.INSTANCE) PlainTextFileType.INSTANCE else fileType
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        releaseEditor()
        editorContainer.removeAll()
    }
}
