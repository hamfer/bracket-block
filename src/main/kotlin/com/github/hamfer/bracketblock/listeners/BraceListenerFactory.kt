package com.github.hamfer.bracketblock.listeners

import com.github.hamfer.bracketblock.listeners.lang.*
import com.github.hamfer.bracketblock.settings.LanguageSymbolSettings
import com.intellij.lang.Language
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile

/**
 * Registry of language listeners.
 *
 * There is no language→listener map: every listener declares the languages it handles
 * ([BraceListenerMeta.supportedLanguages]) and knows how to build itself
 * ([BraceListenerMeta.create]). Adding a language means adding one entry to
 * [listenerMetas] — nothing else changes.
 *
 * A listener is only used when one of its languages is registered in the running IDE.
 * JavaScript and TypeScript, for example, need a JetBrains IDE with the JavaScript
 * plugin; without it those files fall back to [DefaultBraceListener] and their
 * settings group is not shown.
 */
object BraceListenerFactory {

    /** Every listener, most specific first. The fallback is not listed; it is implicit. */
    internal val listenerMetas: List<BraceListenerMeta> = listOf(
        JavaBraceListener.Companion,
        KotlinBraceListener.Companion,
        HtmlBraceListener.Companion,
        XmlBraceListener.Companion,
        JsonBraceListener.Companion,
        YamlBraceListener.Companion,
        TomlBraceListener.Companion,
        PythonBraceListener.Companion,
        PhpBraceListener.Companion,
        SqlBraceListener.Companion,
        CBraceListener.Companion,
        CppBraceListener.Companion,
        CSharpBraceListener.Companion,
        RustBraceListener.Companion,
        RubyBraceListener.Companion,
        ScalaBraceListener.Companion,
        CssBraceListener.Companion,
        GoBraceListener.Companion,
        GroovyBraceListener.Companion,
        MarkdownBraceListener.Companion,
        JavaScriptTypeScriptBraceListener.Companion,
        ReactBraceListener.Companion,
        VueBraceListener.Companion
    )

    /**
     * One symbol-pair settings list per listener, fallback included. This is the
     * persistence view: a language that is not installed keeps its stored flags.
     */
    val allSymbolSettings: List<LanguageSymbolSettings> =
        listenerMetas.map { it.symbolSettings } + DefaultBraceListener.symbolSettings

    /** The groups the settings UI offers: installed languages only, default always last. */
    val availableSymbolSettings: List<LanguageSymbolSettings>
        get() = listenerMetas.filter { isInstalled(it) }.map { it.symbolSettings } +
            DefaultBraceListener.symbolSettings

    fun createListener(editor: Editor, psiFile: PsiFile?): BraceListener {
        val extension = psiFile?.name?.substringAfterLast('.', "")?.lowercase()
        if (extension in setOf("jsx", "tsx") && isInstalled(ReactBraceListener.Companion)) {
            return ReactBraceListener(editor, psiFile)
        }
        if (extension == "vue" && isInstalled(VueBraceListener.Companion)) {
            return VueBraceListener(editor, psiFile)
        }
        val languageId = psiFile?.language?.id
        if (languageId != null) {
            listenerMetas.firstOrNull { meta ->
                isInstalled(meta) && meta.supportedLanguages.any { languageIdMatches(languageId, it) }
            }?.let { return it.create(editor, psiFile) }
        }
        // Languages without their own listener use the default one.
        return DefaultBraceListener(editor, psiFile)
    }

    /** True when at least one of the listener's languages is registered in this IDE. */
    internal fun isInstalled(meta: BraceListenerMeta): Boolean =
        isInstalled(meta.supportedLanguages)

    /** True when any of [languageIds] is registered in this IDE. */
    internal fun isInstalled(languageIds: Set<String>): Boolean =
        languageIds.any { supported ->
            Language.getRegisteredLanguages().any { registered -> languageIdMatches(registered.id, supported) }
        }

    /**
     * A registered or file language id belongs to a supported id when they are equal,
     * or when the id is a space-separated variant ("ECMAScript 6" matches "ecmascript").
     * Plain prefix matching would make "JavaScript" match "java".
     */
    internal fun languageIdMatches(languageId: String, supportedId: String): Boolean =
        languageId.equals(supportedId, ignoreCase = true) ||
            languageId.startsWith("$supportedId ", ignoreCase = true)
}
