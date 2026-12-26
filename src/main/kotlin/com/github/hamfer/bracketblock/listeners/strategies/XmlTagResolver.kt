package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.brace.BracePair
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiRecursiveElementWalkingVisitor

internal fun psiElementTypeName(element: PsiElement): String =
    element.node?.elementType?.toString()?.substringAfterLast(':') ?: ""

internal fun psiElementLeaves(element: PsiElement): List<PsiElement> {
    val result = ArrayList<PsiElement>()
    element.accept(object : PsiRecursiveElementWalkingVisitor() {
        override fun visitElement(current: PsiElement) {
            if (current.firstChild == null && current.textLength > 0) result.add(current)
            super.visitElement(current)
        }
    })
    return result.sortedBy { it.textRange.startOffset }
}

/** Resolves an XML/HTML tag PSI element to its opening and closing tag delimiters. */
internal fun resolveXmlTagPair(element: PsiElement, editor: Editor): BracePair? {
    val start = element.textRange.startOffset
    val end = element.textRange.endOffset
    val leaves = psiElementLeaves(element)
    val openEnd = leaves.firstOrNull {
        psiElementTypeName(it).startsWith("XML_TAG_END") && it.textRange.startOffset > start
    } ?: return null
    val openingName = leaves.firstOrNull {
        (psiElementTypeName(it).startsWith("XML_NAME") || psiElementTypeName(it) == "XML_TAG_NAME") &&
            it.textRange.startOffset > start &&
            it.textRange.endOffset <= openEnd.textRange.startOffset
    }?.text ?: return null
    val closeStart = leaves.filter {
        psiElementTypeName(it).startsWith("XML_END_TAG_START") && it.textRange.startOffset >= openEnd.textRange.endOffset
    }.lastOrNull { closingToken ->
        leaves.firstOrNull {
            (psiElementTypeName(it).startsWith("XML_NAME") || psiElementTypeName(it) == "XML_TAG_NAME") &&
                it.textRange.startOffset >= closingToken.textRange.endOffset
        }?.text == openingName
    } ?: return null
    val closeName = leaves.firstOrNull {
        (psiElementTypeName(it).startsWith("XML_NAME") || psiElementTypeName(it) == "XML_TAG_NAME") &&
            it.textRange.startOffset >= closeStart.textRange.endOffset
    } ?: return null
    val closeEnd = leaves.firstOrNull {
        psiElementTypeName(it).startsWith("XML_TAG_END") && it.textRange.startOffset >= closeName.textRange.endOffset
    } ?: return null
    val text = editor.document.immutableCharSequence
    return BracePair(
        text.subSequence(start, openEnd.textRange.endOffset).toString(),
        text.subSequence(closeStart.textRange.startOffset, closeEnd.textRange.endOffset).toString(),
        start,
        end
    )
}
