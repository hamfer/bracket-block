package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.github.hamfer.bracketblock.settings.PluginSettingsState
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/** Shared read-only input for a listener instance and its strategies. */
data class ListenerContext(
    val editor: Editor,
    val psiFile: PsiFile?,
    val symbolSettings: LanguageSymbolSettings,
    val stateProvider: () -> PluginSettingsState,
    val psi: DocumentPsiContext = DocumentPsiContext(editor, psiFile),
    val commentMarkers: List<Pair<String, String>> = emptyList()
) {
    fun currentState(): PluginSettingsState = stateProvider()
    fun documentText(): CharSequence = editor.document.immutableCharSequence
    fun isInComment(offset: Int): Boolean {
        val file = psi.psiFile()
        if (file != null && psi.isInComment(file, offset)) return true
        if (commentMarkers.isEmpty()) return false
        return psi.isInMarkerComment(documentText(), offset, commentMarkers)
    }


    fun containsCaret(offset: Int, leftOffset: Int, rightOffset: Int): Boolean =
        if (editor.settings.isBlockCursor) {
            offset in leftOffset until rightOffset
        } else {
            offset in (leftOffset + 1) until rightOffset
        }
}
