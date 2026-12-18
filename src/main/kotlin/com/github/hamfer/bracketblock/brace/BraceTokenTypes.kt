package com.github.hamfer.bracketblock.brace

import com.intellij.lang.Language
import com.intellij.psi.tree.IElementType

/** Synthetic token types used for pairs that come from raw document text (string literals). */
object BraceTokenTypes {
    val DOUBLE_QUOTE = IElementType("DOUBLE_QUOTE", Language.ANY)
}
