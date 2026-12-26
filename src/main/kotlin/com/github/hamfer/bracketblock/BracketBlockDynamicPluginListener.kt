package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.highlighter.render.HighlightRenderer
import com.github.hamfer.bracketblock.listeners.BracketBlockCaretListener
import com.github.hamfer.bracketblock.listeners.disposeAllEditorListeners
import com.intellij.ide.plugins.DynamicPluginListener
import com.intellij.ide.plugins.IdeaPluginDescriptor
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.EditorFactory

/**
 * Cleans up live editor listeners, highlighters and static caches when the plugin is
 * unloaded or updated without restarting the IDE. On enable/install, attaches listeners
 * to editors that were already open.
 */
class BracketBlockDynamicPluginListener : DynamicPluginListener {

    private fun isThisPlugin(pluginDescriptor: IdeaPluginDescriptor): Boolean =
        pluginDescriptor.pluginId.idString == "com.github.hamfer.bracketblock"

    override fun beforePluginUnload(pluginDescriptor: IdeaPluginDescriptor, isUpdate: Boolean) {
        if (!isThisPlugin(pluginDescriptor)) return
        cleanup()
    }

    override fun pluginUnloaded(pluginDescriptor: IdeaPluginDescriptor, isUpdate: Boolean) {
        if (!isThisPlugin(pluginDescriptor)) return
        cleanup()
    }

    override fun pluginLoaded(pluginDescriptor: IdeaPluginDescriptor) {
        if (!isThisPlugin(pluginDescriptor)) return
        ApplicationManager.getApplication().invokeLater {
            EditorFactory.getInstance().allEditors.forEach { editor ->
                if (!editor.isDisposed) {
                    val listener = BracketBlockCaretListener(editor)
                    listener.refresh()
                }
            }
        }
    }

    private fun cleanup() {
        runCatching { disposeAllEditorListeners() }
        runCatching { HighlightRenderer.clearCaches() }
    }
}
