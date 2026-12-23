package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/** Validates that `<`/`>` are paired syntax rather than comparison operators. */
class AnglePairValidator(private val ancestorMarkers: Set<String>) {
    fun accepts(context: ListenerContext, file: PsiFile, leftOffset: Int, rightOffset: Int): Boolean {
        if (ancestorMarkers.isEmpty()) return false
        fun allowed(element: PsiElement): Boolean {
            val rawName = context.psi.elementTypeName(element).uppercase()
            val className = element.javaClass.name.uppercase()
            return ancestorMarkers.any { marker -> rawName.contains(marker) || className.contains(marker) }
        }
        val safeLeft = leftOffset.coerceIn(0, (context.editor.document.textLength - 1).coerceAtLeast(0))
        var element = file.findElementAt(safeLeft)
        while (element != null && element !is PsiFile) {
            if (allowed(element)) return true
            element = element.parent
        }
        val safeRight = rightOffset.coerceIn(0, (context.editor.document.textLength - 1).coerceAtLeast(0))
        var right = file.findElementAt(safeRight)
        while (right != null && right !is PsiFile) {
            if (allowed(right)) return true
            right = right.parent
        }
        return false
    }
}
