package com.github.hamfer.bracketblock.listeners

import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.PsiRecursiveElementWalkingVisitor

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
        if (PsiDocumentManager.getInstance(source.project).getDocument(source) === editor.document) return source
        val stamp = editor.document.modificationStamp
        if (stamp == snapshotStamp) return snapshot
        val documentText = editor.document.immutableCharSequence.toString()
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

    fun documentText(): CharSequence = editor.document.immutableCharSequence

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
                val quote = c
                val triple = i + 2 < length && text[i + 1] == quote && text[i + 2] == quote
                val delimiter = if (triple) quote.toString().repeat(3) else quote.toString()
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

    fun collectLeaves(file: PsiFile): List<PsiElement> {
        val result = ArrayList<PsiElement>()
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element.firstChild == null) {
                    if (element.textLength > 0 && !isCommentElement(element)) result.add(element)
                }
                super.visitElement(element)
            }
        })
        return result.sortedBy { it.textRange.startOffset }
    }

    fun collectElements(file: PsiFile): List<PsiElement> {
        val result = ArrayList<PsiElement>()
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (isCommentElement(element)) return
                result.add(element)
                super.visitElement(element)
            }
        })
        return result
    }

    fun matchesPsiType(element: PsiElement, requested: String): Boolean =
        elementTypeName(element) == requested || element.javaClass.simpleName == requested

    fun elementTypeName(element: PsiElement): String {
        val raw = element.node?.elementType?.toString() ?: return ""
        return raw.substringAfterLast(':')
    }

    fun psiData(file: PsiFile): PsiData {
        val stamp = editor.document.modificationStamp
        val cached = dataCache
        if (cached != null && dataStamp == stamp && dataFile === file) return cached
        val leaves = collectLeaves(file)
        val elements = collectElements(file)
        val data = PsiData(
            leaves = leaves,
            leavesByName = leaves.groupBy(::elementTypeName),
            leavesByText = leaves.groupBy { it.text },
            elements = elements
        )
        dataStamp = stamp
        dataFile = file
        dataCache = data
        return data
    }

    class PsiData(
        val leaves: List<PsiElement>,
        val leavesByName: Map<String, List<PsiElement>>,
        val leavesByText: Map<String, List<PsiElement>>,
        val elements: List<PsiElement>
    )

    private var dataStamp = Long.MIN_VALUE
    private var dataFile: PsiFile? = null
    private var dataCache: PsiData? = null
}
