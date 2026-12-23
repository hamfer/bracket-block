package com.github.hamfer.bracketblock.listeners

import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.util.Key

/** Marks a document whose editor (the settings preview) manages its own highlighting. */
val PREVIEW_DOCUMENT_KEY: Key<Boolean> = Key.create("bracketblock.preview.document")

/** Disposes every listener created for editors of this plugin instance. */
internal fun disposeAllEditorListeners() {
    BracketBlockCaretListener.disposeAllListeners()
}

class BracketBlockEditorFactoryListener : EditorFactoryListener {
    private val bracketBlockEditorCaretListenerMap = HashMap<Editor, BracketBlockCaretListener>()

    override fun editorCreated(event: EditorFactoryEvent) {
        if (event.editor.document.getUserData(PREVIEW_DOCUMENT_KEY) == true) return
        val previous = bracketBlockEditorCaretListenerMap.put(
            event.editor,
            BracketBlockCaretListener(event.editor)
        )
        previous?.dispose()
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        bracketBlockEditorCaretListenerMap.remove(event.editor)?.dispose()
    }
}