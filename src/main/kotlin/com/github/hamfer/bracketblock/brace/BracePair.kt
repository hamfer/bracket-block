package com.github.hamfer.bracketblock.brace

import com.intellij.psi.tree.IElementType

/**
 * A matched pair of braces with everything needed to highlight the scope.
 *
 * [leftBrace] carries the opening brace (offset is inclusive), [rightBrace] the
 * closing brace (offset is the exclusive end of its text).
 */
class BracePair(
    leftType: IElementType,
    rightType: IElementType,
    leftText: String,
    rightText: String,
    leftOffset: Int,
    rightOffset: Int
) {
    val leftBrace: Brace = Brace(leftType, leftText, leftOffset)
    val rightBrace: Brace = Brace(rightType, rightText, rightOffset)
}
