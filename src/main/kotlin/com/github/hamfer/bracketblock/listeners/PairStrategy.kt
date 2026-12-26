package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.brace.BracePair

/** A resolved candidate before the listener applies settings, filters and selection. */
data class PairCandidate(
    val categoryId: String,
    val pair: BracePair,
    val priority: Int = PairPriority.DELIMITER
) {
    val spanLength: Int get() = pair.rightBrace.offset - pair.leftBrace.offset
}

object PairPriority {
    const val DELIMITER = 0
    const val STRING = 100
}

/** One isolated way of finding pair candidates around the caret. */
interface PairStrategy {
    fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate>
}

/** Creates a strategy for one listener instance (and therefore its document/PSI cache). */
fun interface PairStrategyFactory {
    fun create(context: ListenerContext): PairStrategy
}
