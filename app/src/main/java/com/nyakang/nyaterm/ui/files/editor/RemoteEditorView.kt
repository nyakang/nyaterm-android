package com.nyakang.nyaterm.ui.files.editor

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.nyakang.nyaterm.core.files.RemoteEditorController
import com.nyakang.nyaterm.core.files.RemoteEditorState
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.ScrollEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.text.LineSeparator
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.eclipse.tm4e.core.registry.IThemeSource

internal object EditorLanguages {
    private var initialized = false
    @Synchronized fun prepare(context: Context) {
        if (initialized) return
        FileProviderRegistry.getInstance().addFileProvider(AssetsFileResolver(context.applicationContext.assets))
        val themes = ThemeRegistry.getInstance()
        for (name in listOf("dark", "light")) {
            context.assets.open("editor/$name.json").use { input ->
                themes.loadTheme(ThemeModel(IThemeSource.fromInputStream(input, "$name.json", null), name).apply { isDark = name == "dark" })
            }
        }
        GrammarRegistry.getInstance().loadGrammars("editor/languages.json")
        initialized = true
    }
    fun scope(path: String): String? = when (path.substringAfterLast('.').lowercase()) {
        "sh", "bash", "zsh" -> "source.shell"
        "json", "jsonc" -> "source.json"
        "yaml", "yml" -> "source.yaml"
        "xml", "svg" -> "text.xml"
        "js", "mjs", "cjs" -> "source.js"
        else -> if (path.substringAfterLast('/') in listOf(".bashrc", ".zshrc", ".profile", ".bash_profile")) "source.shell" else null
    }
}

internal class NyaCodeEditor(context: Context) : CodeEditor(context) {
    var appliedRevision = -1
    var appliedDocumentId: String? = null
    var applying = false
    var appliedTheme: Boolean? = null
    var languagePath: String? = null
}

@Composable
internal fun RemoteEditorView(
    state: RemoteEditorState,
    controller: RemoteEditorController,
    dark: Boolean,
    background: Int,
    foreground: Int,
    accent: Int,
    wordWrap: Boolean,
    onView: (CodeEditor?) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            NyaCodeEditor(context).apply {
                setTextSize(14f)
                typefaceText = Typeface.MONOSPACE
                typefaceLineNumber = Typeface.MONOSPACE
                tabWidth = 4
                isLineNumberEnabled = true
                subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                    if (!applying) controller.contentChanged(this)
                }
                subscribeEvent(SelectionChangeEvent::class.java) { _, _ ->
                    if (!applying) controller.position(cursor.left, offsetX, offsetY, this)
                }
                subscribeEvent(ScrollEvent::class.java) { _, _ ->
                    if (!applying) controller.position(cursor.left, offsetX, offsetY, this)
                }
                onView(this)
            }
        },
        update = { view ->
            val doc = state.document ?: return@AndroidView
            controller.attachSnapshot(state.id, view) {
                com.nyakang.nyaterm.core.files.EditorContentSnapshot(
                    view.text.toString(), view.cursor.left, view.offsetX, view.offsetY)
            }
            view.applying = true
            try {
                if (view.appliedTheme != dark) {
                    ThemeRegistry.getInstance().setTheme(if (dark) "dark" else "light")
                    view.colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
                    view.appliedTheme = dark
                }
                view.colorScheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, background)
                view.colorScheme.setColor(EditorColorScheme.TEXT_NORMAL, foreground)
                view.colorScheme.setColor(EditorColorScheme.SELECTION_INSERT, accent)
                if (view.languagePath != doc.target.path) {
                    view.setEditorLanguage(EditorLanguages.scope(doc.target.path)?.let { TextMateLanguage.create(it, false).apply { useTab(false); tabSize = 4 } })
                    view.languagePath = doc.target.path
                }
                if (view.appliedRevision != state.revision || view.appliedDocumentId != state.id) {
                    view.setText(doc.text)
                    view.lineSeparator = if (doc.text.contains("\r\n")) LineSeparator.CRLF else if ('\r' in doc.text && '\n' !in doc.text) LineSeparator.CR else LineSeparator.LF
                    val position = view.text.indexer.getCharPosition(doc.selection.coerceIn(0, view.text.length))
                    view.setSelection(position.line, position.column, false)
                    view.appliedRevision = state.revision
                    view.appliedDocumentId = state.id
                    view.post {
                        view.scroller.startScroll(0, 0, doc.scrollX.coerceIn(0, view.scrollMaxX), doc.scrollY.coerceIn(0, view.scrollMaxY), 0)
                        view.invalidate()
                    }
                }
                view.isEditable = !state.saving && !state.loading &&
                    !doc.baseline.symbolicLink && !doc.sanitizedReadOnly
                view.isWordwrap = wordWrap
            } finally { view.applying = false }
        },
        onRelease = { view ->
            controller.detachSnapshot(view)
            controller.flush()
            onView(null)
            view.release()
        },
    )
}
