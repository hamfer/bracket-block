package com.github.hamfer.bracketblock.settings

import com.github.hamfer.bracketblock.highlighter.render.HighlightAnimator
import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BraceListener
import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.BracketBlockEditorFactoryListener
import com.github.hamfer.bracketblock.listeners.DefaultBraceListener
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.fileTypes.UnknownFileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.ComboBox
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.nio.charset.StandardCharsets
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JScrollPane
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
            PreviewSample("Plain Text", "Sample.txt")
        )

        /** Samples whose language plugin is installed; plain text is always available. */
        val installed: List<PreviewSample>
            get() = ALL.filter { it.languageIds.isEmpty() || BraceListenerFactory.isInstalled(it.languageIds) }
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
    private val stateProvider: () -> PluginSettingsState
) : Disposable {

    val languageCombo = ComboBox(PreviewSample.installed.toTypedArray())

    private val editorContainer = JPanel(BorderLayout())
    private val panel: JPanel = object : JPanel(BorderLayout()) {
        override fun addNotify() {
            super.addNotify()
            ensureEditor()
        }

        // Never let the preview force the settings dialog to grow or scroll.
        override fun getMinimumSize(): Dimension = Dimension(0, 0)
    }

    private var editor: Editor? = null
    private var listener: BraceListener? = null
    private var currentHighlighter: RangeHighlighter? = null
    private var caretListener: CaretListener? = null
    private var documentListener: DocumentListener? = null
    private var disposed = false

    val component: JComponent get() = panel

    /** The preview editor, or null when no preview editor could be created. */
    fun getEditor(): Editor? {
        ensureEditor()
        return editor
    }

    /** File name of the sample currently shown. */
    fun getCurrentSample(): PreviewSample? = languageCombo.selectedItem as? PreviewSample

    init {
        panel.border = JBUI.Borders.compound(
            JBUI.Borders.customLine(JBColor.border(), 0, 1, 0, 0),
            JBUI.Borders.empty(0)
        )
        editorContainer.preferredSize = Dimension(JBUI.scale(520), JBUI.scale(560))
        editorContainer.minimumSize = Dimension(0, 0)

        val topBar = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            border = JBUI.Borders.empty(6, 8, 6, 8)
        }
        languageCombo.maximumSize = Dimension(JBUI.scale(180), JBUI.scale(28))
        languageCombo.preferredSize = Dimension(JBUI.scale(180), JBUI.scale(28))
        languageCombo.minimumSize = Dimension(JBUI.scale(120), JBUI.scale(28))
        topBar.add(JBLabel("Sample language:"))
        topBar.add(Box.createHorizontalStrut(JBUI.scale(8)))
        topBar.add(languageCombo)
        topBar.add(Box.createHorizontalGlue())

        panel.add(topBar, BorderLayout.NORTH)
        panel.add(editorContainer, BorderLayout.CENTER)

        languageCombo.addActionListener {
            if (disposed || editor == null) return@addActionListener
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
                val created = ReadAction.compute<Pair<PsiFile, Document?>, RuntimeException> {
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
        doc.putUserData(BracketBlockEditorFactoryListener.PREVIEW_DOCUMENT_KEY, true)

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
        (createdListener as? DefaultBraceListener)?.previewStateProvider = stateProvider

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
        ed.caretModel.addCaretListener(caret)
        doc.addDocumentListener(docListener)

        editor = ed
        listener = createdListener
        caretListener = caret
        documentListener = docListener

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
        caretListener?.let { runCatching { ed.caretModel.removeCaretListener(it) } }
        documentListener?.let { runCatching { ed.document.removeDocumentListener(it) } }
        runCatching { HighlightAnimator.forget(ed) }
        runCatching { EditorFactory.getInstance().releaseEditor(ed) }
        editor = null
        listener = null
        caretListener = null
        documentListener = null
    }

    /**
     * Highlights the block at the caret. With [snap] the highlight is placed at its
     * geometry at once (sample loaded, settings refreshed, document edited); only
     * caret moves in the preview animate.
     */
    private fun highlight(snap: Boolean = false) {
        val ed = editor ?: return
        if (ed.isDisposed) return
        clearHighlighter(ed)
        val l = listener ?: return
        val pair = l.findClosestBracePair(ed.caretModel.offset) ?: return
        val highlighter = l.highlight(pair) ?: return
        currentHighlighter = highlighter
        if (snap) {
            val state = stateProvider()
            val start = highlighter.startOffset.coerceIn(0, ed.document.textLength)
            val end = highlighter.endOffset.coerceIn(start, ed.document.textLength)
            val rects = HighlightRenderer.targetRects(ed, start, end, state)
            HighlightAnimator.forEditor(ed).snapTo(start to end, rects)
        }
    }

    private fun clearHighlighter(ed: Editor) {
        val highlighter = currentHighlighter ?: return
        currentHighlighter = null
        runCatching { ed.markupModel.removeHighlighter(highlighter) }
    }

    /**
     * First delimiter that yields a highlightable pair. Scanning the delimiters
     * (instead of every character) skips braces that live inside comments.
     */
    private fun findInitialCaretOffset(l: BraceListener, text: CharSequence): Int {
        for (i in 0 until text.length) {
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
