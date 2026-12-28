package com.github.hamfer.bracketblock.listeners.strategies

import com.github.hamfer.bracketblock.brace.BracePair
import com.github.hamfer.bracketblock.listeners.ListenerContext
import com.github.hamfer.bracketblock.listeners.PairCandidate
import com.github.hamfer.bracketblock.listeners.PairPriority
import com.github.hamfer.bracketblock.listeners.PairStrategy
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * Resolves PSI delimiter pairs and PSI-backed structured elements.
 * Indexes the file once per document stamp and reuses it for every caret lookup.
 */
class PsiDelimiterStrategy(
    private val context: ListenerContext,
    private val pairs: Map<String, List<Pair<String, String>>>,
    anglePairAncestorMarkers: Set<String> = emptySet(),
    private val tagPairTargets: Set<String> = emptySet(),
    pairAncestorMarkers: Map<String, Set<String>> = emptyMap()
) : PairStrategy {

    private data class IndexedPair(
        val candidate: PairCandidate,
        val leftOffset: Int,
        val rightOffset: Int
    )

    private class PsiIndex(val pairs: List<IndexedPair>)

    private val angleValidator = AnglePairValidator(anglePairAncestorMarkers)
    private val pairValidators: Map<String, AnglePairValidator> =
        pairAncestorMarkers.mapValues { AnglePairValidator(it.value) }
    private var indexStamp = Long.MIN_VALUE
    private var indexFile: PsiFile? = null
    private var cachedIndex: PsiIndex? = null

    override fun findCandidates(context: ListenerContext, offset: Int): Sequence<PairCandidate> {
        val file = context.psi.psiFile() ?: return emptySequence()
        val enabled = context.currentState().getEnabledCategoryIds(context.symbolSettings)
        if (enabled.isEmpty()) return emptySequence()
        val index = psiIndex(file)
        // Leaf walk already drops comment subtrees, so delimiters inside comments never
        // reach the index; no per-candidate comment lookup is needed.
        return index.pairs.asSequence()
            .filter { it.candidate.categoryId in enabled && context.containsCaret(offset, it.leftOffset, it.rightOffset) }
            .map { it.candidate }
    }

    private fun psiIndex(file: PsiFile): PsiIndex {
        val stamp = context.editor.document.modificationStamp
        val cached = cachedIndex
        if (cached != null && indexStamp == stamp && indexFile === file) return cached

        val requestedNames = HashSet<String>()
        val requestedTexts = HashSet<String>()
        val requestedElements = HashSet<String>()
        for ((category, symbolPairsForCategory) in pairs) {
            if (category in STRING_CATEGORIES) continue
            for ((leftName, rightName) in symbolPairsForCategory) {
                if (leftName.startsWith(PSI_PREFIX) && rightName.startsWith(PSI_PREFIX)) {
                    if (leftName == rightName) requestedElements.add(leftName.removePrefix(PSI_PREFIX))
                    continue
                }
                val byText = leftName.startsWith(PSI_TEXT_PREFIX) && rightName.startsWith(PSI_TEXT_PREFIX)
                val leftKey = if (byText) leftName.removePrefix(PSI_TEXT_PREFIX) else leftName
                val rightKey = if (byText) rightName.removePrefix(PSI_TEXT_PREFIX) else rightName
                if (byText && leftName == rightName) {
                    leftKey.split('|').ifEmpty { listOf(leftKey) }.forEach { requestedElements.add(it) }
                    continue
                }
                if (leftName == rightName) continue
                val leftLookup = leftKey.substringAfterLast(':')
                val rightLookup = rightKey.substringAfterLast(':')
                if (byText) {
                    requestedTexts.add(leftKey)
                    requestedTexts.add(rightKey)
                } else {
                    requestedNames.add(leftLookup)
                    requestedNames.add(rightLookup)
                }
            }
        }
        val data = context.psi.psiData(file, requestedNames, requestedTexts, requestedElements)
        val indexed = ArrayList<IndexedPair>()
        for ((category, symbolPairsForCategory) in pairs) {
            if (category in STRING_CATEGORIES) continue
            for ((leftName, rightName) in symbolPairsForCategory) {
                if (leftName.startsWith(PSI_PREFIX) && rightName.startsWith(PSI_PREFIX)) {
                    if (leftName != rightName) continue
                    val target = leftName.removePrefix(PSI_PREFIX)
                    for (element in data.elements) {
                        if (!context.psi.matchesPsiType(element, target)) continue
                        val pair = resolveStructuredPair(element, target) ?: continue
                        indexed.add(indexedPair(category, pair))
                    }
                    continue
                }
                val byText = leftName.startsWith(PSI_TEXT_PREFIX) && rightName.startsWith(PSI_TEXT_PREFIX)
                val leftKey = if (byText) leftName.removePrefix(PSI_TEXT_PREFIX) else leftName
                val rightKey = if (byText) rightName.removePrefix(PSI_TEXT_PREFIX) else rightName
                // Language-qualified leaf names (e.g. "JS:LT") match against elementTypeName's
                // suffix, so look them up by the bare token name.
                val leftLookup = leftKey.substringAfterLast(':')
                val rightLookup = rightKey.substringAfterLast(':')
                // A same-name PSI_TEXT spec can be backed by several aliases (e.g. XML_TAG
                // and HTML_TAG); each alias contributes its own structured pairs.
                if (byText && leftName == rightName) {
                    val rawNames = leftKey.split('|').ifEmpty { listOf(leftKey) }
                    for (raw in rawNames) {
                        for (element in data.elements) {
                            if (!context.psi.matchesPsiType(element, raw)) continue
                            val pair = resolveStructuredPair(element, raw) ?: continue
                            // Vue/HTML tag elements name both blocks; resolveStructuredPair
                            // picks the first tag, so keep every pair the resolver found.
                            indexed.add(indexedPair(category, pair))
                        }
                    }
                    continue
                }
                if (leftName == rightName) continue
                val leftLeaves = if (byText) data.leavesByText[leftKey].orEmpty() else data.leavesByName[leftLookup].orEmpty()
                val rightLeaves = if (byText) data.leavesByText[rightKey].orEmpty() else data.leavesByName[rightLookup].orEmpty()
                if (leftLeaves.isEmpty() || rightLeaves.isEmpty()) continue
                val relevantLeaves = (leftLeaves + rightLeaves)
                    .distinctBy { it.textRange.startOffset }
                    .sortedBy { it.textRange.startOffset }
                val stack = ArrayDeque<PsiElement>()
                val sameKey = leftKey == rightKey
                for (leaf in relevantLeaves) {
                    val key = if (byText) leaf.text else context.psi.elementTypeName(leaf)
                    val isLeft = key == leftLookup
                    val isRight = key == rightLookup
                    if (!isLeft && !isRight) continue
                    val opening: PsiElement
                    val closing: PsiElement
                    if (sameKey) {
                        if (stack.isEmpty()) {
                            stack.addLast(leaf)
                            continue
                        }
                        opening = stack.removeLast()
                        closing = leaf
                    } else if (isLeft) {
                        stack.addLast(leaf)
                        continue
                    } else {
                        opening = stack.removeLastOrNull() ?: continue
                        closing = leaf
                    }
                    if (category == "angle_brackets" &&
                        opening.text == "<" &&
                        closing.text == ">" &&
                        !angleValidator.accepts(context, file, opening.textRange.startOffset, closing.textRange.endOffset)
                    ) continue
                    val validator = pairValidators[category]
                    if (validator != null &&
                        !validator.accepts(context, file, opening.textRange.startOffset, closing.textRange.endOffset)
                    ) continue
                    indexed.add(
                        indexedPair(
                            category,
                            BracePair(
                                opening.text,
                                closing.text,
                                opening.textRange.startOffset,
                                closing.textRange.endOffset
                            )
                        )
                    )
                }
            }
        }
        return PsiIndex(indexed).also {
            cachedIndex = it
            indexStamp = stamp
            indexFile = file
        }
    }

    private fun indexedPair(category: String, pair: BracePair): IndexedPair =
        IndexedPair(
            PairCandidate(category, pair, PairPriority.DELIMITER),
            pair.leftBrace.offset,
            pair.rightBrace.offset
        )

    private fun resolveStructuredPair(element: PsiElement, target: String): BracePair? {
        if (target in tagPairTargets) return resolveXmlTagPair(element, context.editor)
        return genericStructuredPair(element)
    }

    private fun genericStructuredPair(element: PsiElement): BracePair? {
        val start = element.textRange.startOffset
        val end = element.textRange.endOffset
        val open = element.firstChild ?: return null
        val close = element.lastChild ?: return null
        if (open === close || open.textRange.startOffset >= close.textRange.endOffset) return null
        return BracePair(open.text, close.text, start, end)
    }

    companion object {
        private const val PSI_PREFIX = "PSI:"
        private const val PSI_TEXT_PREFIX = "PSI_TEXT:"
        private val STRING_CATEGORIES = setOf("single_quotes", "double_quotes", "triple_quotes", "triple_single_quotes", "backticks")
    }
}
