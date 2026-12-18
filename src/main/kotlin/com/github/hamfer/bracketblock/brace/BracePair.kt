package com.github.hamfer.bracketblock.brace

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
    rightOffset: Int
) {
    val leftBrace: Brace = Brace(leftText, leftOffset)
    val rightBrace: Brace = Brace(rightText, rightOffset)
}
