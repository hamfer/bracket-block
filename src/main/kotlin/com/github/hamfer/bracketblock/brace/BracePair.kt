package com.github.hamfer.bracketblock.brace

import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.util.Key

/**
 * A matched pair of braces with everything needed to highlight the scope.
 *
 * [leftBrace] carries the opening brace (offset is inclusive), [rightBrace] the
 * closing brace (offset is the exclusive end of its text).
 */
class BracePair(
    leftText: String,
    rightText: String,
    leftOffset: Int,
    rightOffset: Int,
    val categoryId: String? = null
) {
    constructor(leftText: String, rightText: String, leftOffset: Int, rightOffset: Int) :
        this(leftText, rightText, leftOffset, rightOffset, null)

    val leftBrace: Brace = Brace(leftText, leftOffset)
    val rightBrace: Brace = Brace(rightText, rightOffset)

    companion object {
        val CATEGORY_KEY: Key<String> = Key.create("bracketblock.pair.category")
    }
}

var RangeHighlighter.bracketCategoryId: String?
    get() = getUserData(BracePair.CATEGORY_KEY)
    set(value) {
        putUserData(BracePair.CATEGORY_KEY, value)
    }
