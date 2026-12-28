package com.github.hamfer.bracketblock.listeners

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory

/**
 * Owns document/PSI snapshot lookup and common PSI helpers for one listener instance.
 * Strategies share this object so snapshot creation is cached once per document stamp.
 */
class DocumentPsiContext(
    private val editor: Editor,
    private val sourceFile: PsiFile?
) {
    private var snapshotStamp = Long.MIN_VALUE
    private var snapshot: PsiFile? = null

    fun psiFile(): PsiFile? {
        val source = sourceFile ?: return null
        val document = editor.document
        val stamp = document.modificationStamp
        val project = source.project
        val manager = if (project != null && !project.isDisposed) PsiDocumentManager.getInstance(project) else null
        // The live PSI file is updated incrementally when the document is committed and
        // already reflects the editor text, so reuse it instead of re-parsing the whole
        // document on every keystroke.
        if (manager != null && manager.isCommitted(document) && manager.getDocument(source) === document) {
            if (stamp != snapshotStamp || snapshot !== source) {
                snapshotStamp = stamp
                snapshot = source
            }
            return source
        }
        if (stamp == snapshotStamp) return snapshot
        ensureCommitted(source, document)
        if (manager != null && manager.isCommitted(document) && manager.getDocument(source) === document) {
            snapshotStamp = stamp
            snapshot = source
            return source
        }
        val documentText = document.immutableCharSequence.toString()
        val parsed = if (source.text == documentText) {
            source
        } else {
            runCatching {
                PsiFileFactory.getInstance(source.project)
                    .createFileFromText(source.name, source.fileType, documentText)
            }.getOrNull()
        }
        snapshotStamp = stamp
        snapshot = parsed
        return parsed
    }

    /** Commits pending edits so the live PSI matches the document before lookups run. */
    fun ensureCommitted() {
        val source = sourceFile ?: return
        ensureCommitted(source, editor.document)
    }

    private fun ensureCommitted(source: PsiFile, document: com.intellij.openapi.editor.Document) {
        val project = source.project ?: return
        if (project.isDisposed) return
        val manager = PsiDocumentManager.getInstance(project)
        if (manager.isCommitted(document)) return
        val application = ApplicationManager.getApplication()
        // Committing is a write action; caret/document listeners run on EDT.
        if (application.isDispatchThread) {
            runCatching {
                application.runWriteAction {
                    if (!project.isDisposed && !manager.isCommitted(document)) {
                        manager.commitDocument(document)
                    }
                }
            }
        }
    }

    fun isInComment(file: PsiFile, offset: Int): Boolean {
        var element: PsiElement? = file.findElementAt(
            offset.coerceIn(0, (editor.document.textLength - 1).coerceAtLeast(0))
        )
        while (element != null) {
            if (element is PsiFile) break
            if (isCommentElement(element)) return true
            element = element.parent
        }
        return false
    }

    fun isCommentElement(element: PsiElement): Boolean {
        if (element is PsiComment) return true
        return isCommentElement(elementTypeName(element), element.javaClass.simpleName)
    }

    fun isCommentElement(name: String, className: String): Boolean =
        name.contains("COMMENT", ignoreCase = true) || className.contains("Comment", ignoreCase = true)

    /** True when [offset] sits inside a comment described by [markers] prefix-to-suffix pairs. */
    fun isInMarkerComment(text: CharSequence, offset: Int, markers: List<Pair<String, String>>): Boolean {
        if (markers.isEmpty() || text.isEmpty()) return false
        val safe = offset.coerceIn(0, text.length - 1)
        var i = 0
        val length = text.length
        while (i < length) {
            val c = text[i]
            if (c == '\'' || c == '"' || c == '`') {
                val triple = i + 2 < length && text[i + 1] == c && text[i + 2] == c
                val delimiter = if (triple) c.toString().repeat(3) else c.toString()
                i += delimiter.length
                while (i < length) {
                    if (text.startsWith(delimiter, i)) { i += delimiter.length; break }
                    if (!triple && (text[i] == '\n' || text[i] == '\r')) break
                    if (text[i] == '\\') i++
                    i++
                }
                continue
            }
            var matched = false
            for ((prefix, suffix) in markers) {
                if (prefix.isEmpty() || !text.startsWith(prefix, i)) continue
                val bodyStart = i + prefix.length
                val bodyEnd: Int
                val next: Int
                if (suffix.isEmpty()) {
                    val lineEnd = indexOfChar(text, '\n', bodyStart).let { if (it < 0) length else it }
                    bodyEnd = lineEnd
                    next = lineEnd
                } else {
                    val close = indexOfText(text, suffix, bodyStart)
                    bodyEnd = if (close < 0) length else close
                    next = if (close < 0) length else close + suffix.length
                }
                if (safe in i until (bodyEnd.coerceAtLeast(i + prefix.length))) return true
                i = next.coerceAtLeast(i + prefix.length)
                matched = true
                break
            }
            if (!matched) i++
        }
        return false
    }

    private fun indexOfChar(text: CharSequence, ch: Char, from: Int): Int {
        for (i in from until text.length) if (text[i] == ch) return i
        return -1
    }

    private fun indexOfText(text: CharSequence, s: String, from: Int): Int {
        if (s.isEmpty()) return from
        var i = from
        while (i <= text.length - s.length) {
            var k = 0
            while (k < s.length && text[i + k] == s[k]) k++
            if (k == s.length) return i
            i++
        }
        return -1
    }

    fun matchesPsiType(element: PsiElement, requested: String): Boolean =
        elementTypeName(element) == requested || element.javaClass.simpleName == requested

    fun elementTypeName(element: PsiElement): String {
        val raw = element.node?.elementType?.toString() ?: return ""
        return raw.substringAfterLast(':')
    }

    fun psiData(
        file: PsiFile,
        requestedNames: Set<String> = emptySet(),
        requestedTexts: Set<String> = emptySet(),
        requestedElements: Set<String> = emptySet()
    ): PsiData {
        val stamp = editor.document.modificationStamp
        val cached = dataCache
        if (cached != null && dataStamp == stamp && dataFile === file &&
            dataNames == requestedNames && dataTexts == requestedTexts && dataElements == requestedElements
        ) return cached
        val leavesByName = HashMap<String, MutableList<PsiElement>>()
        val leavesByText = HashMap<String, MutableList<PsiElement>>()
        val elements = ArrayList<PsiElement>()
        val wantLeaves = requestedNames.isNotEmpty() || requestedTexts.isNotEmpty()
        val wantElements = requestedElements.isNotEmpty()
        val classTargets = requestedElements.filter { it.isNotEmpty() && (it.endsWith("Impl") || it[0].isUpperCase() && it.any(Char::isLowerCase)) }.toSet()
        // Walk the AST nodes directly: PSI-element visitor allocates an adapter for every
        // node and parses every element type string, which costs ~100ms on a 10k-line file.
        val root = file.node ?: return PsiData(emptyMap(), emptyMap(), emptyList())
        fun visit(node: com.intellij.lang.ASTNode) {
            val rawType = node.elementType.toString()
            if (rawType.contains("COMMENT", ignoreCase = true)) return
            val child = node.firstChildNode
            if (child == null) {
                if (wantLeaves && node.textLength > 0) {
                    val name = rawType.substringAfterLast(':')
                    if (name in requestedNames) {
                        leavesByName.getOrPut(name) { ArrayList() }.add(node.psi)
                    }
                    if (requestedTexts.isNotEmpty()) {
                        val text = node.text
                        if (text in requestedTexts) {
                            leavesByText.getOrPut(text) { ArrayList() }.add(node.psi)
                        }
                    }
                }
                return
            }
            if (wantElements) {
                val name = rawType.substringAfterLast(':')
                if (name in requestedElements) {
                    elements.add(node.psi)
                } else if (classTargets.isNotEmpty() && node.textLength > 0) {
                    val psi = node.psi
                    if (psi is com.intellij.psi.PsiComment) return
                    if (psi.javaClass.simpleName in classTargets) elements.add(psi)
                }
            }
            var next = child
            while (next != null) {
                visit(next)
                next = next.treeNext
            }
        }
        visit(root)
        val data = PsiData(leavesByName, leavesByText, elements)
        dataStamp = stamp
        dataFile = file
        dataCache = data
        dataNames = requestedNames
        dataTexts = requestedTexts
        dataElements = requestedElements
        return data
    }

    class PsiData(
        val leavesByName: Map<String, List<PsiElement>>,
        val leavesByText: Map<String, List<PsiElement>>,
        val elements: List<PsiElement>
    )

    private var dataStamp = Long.MIN_VALUE
    private var dataFile: PsiFile? = null
    private var dataCache: PsiData? = null
    private var dataNames: Set<String> = emptySet()
    private var dataTexts: Set<String> = emptySet()
    private var dataElements: Set<String> = emptySet()
}
