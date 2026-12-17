package com.microide.feature.editor.sora

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.microide.feature.editor.api.CodeEditorController
import com.microide.feature.editor.api.EditorDiagnostic
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.editor.highlight.SyntaxColors
import com.microide.feature.editor.highlight.TokenType
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SubscriptionReceipt
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

/** Candidate B: Sora Editor (Android View, LGPL-2.1) embedded via `AndroidView`. Android only. */
object SoraEditorEngine : EditorEngine {
    override val id = "sora"
    override val displayName = "Sora Editor 0.24.7"
    override val license = "LGPL-2.1 (dynamically linked AAR)"

    override fun createController(): CodeEditorController = SoraEditorController()

    @Composable
    override fun Content(controller: CodeEditorController, modifier: Modifier) {
        val sora = controller as SoraEditorController
        AndroidView(
            factory = { context ->
                CodeEditor(context).apply {
                    setEditorLanguage(CppSoraLanguage())
                    typefaceText = Typeface.MONOSPACE
                    setTextSize(13f)
                    isLineNumberEnabled = true
                    setPinLineNumber(true)
                    isWordwrap = false
                    tag = sora
                    sora.attach(this)
                }
            },
            update = { view ->
                val previous = view.tag as? SoraEditorController
                if (previous !== sora) {
                    previous?.detach(view)
                    view.tag = sora
                    sora.attach(view)
                }
            },
            onRelease = { view ->
                (view.tag as? SoraEditorController)?.detach(view)
                sora.detach(view)
                view.release()
            },
            modifier = modifier,
        )
    }
}

class SoraEditorController : CodeEditorController {

    private var view: CodeEditor? = null
    private var contentChangeReceipt: SubscriptionReceipt<ContentChangeEvent>? = null
    private var onContentChanged: (() -> Unit)? = null
    private var suppressChangeCallback: Boolean = false
    private var pendingText: String = ""
    private var theme: EditorTheme = EditorTheme.LIGHT

    internal fun attach(editor: CodeEditor) {
        contentChangeReceipt?.unsubscribe()
        view = editor
        applyTheme(editor)
        suppressChangeCallback = true
        try {
            editor.setText(pendingText)
        } finally {
            suppressChangeCallback = false
        }
        contentChangeReceipt = editor.subscribeAlways(ContentChangeEvent::class.java) {
            if (!suppressChangeCallback) {
                onContentChanged?.invoke()
            }
        }
    }

    internal fun detach(editor: CodeEditor) {
        if (view === editor) {
            contentChangeReceipt?.unsubscribe()
            contentChangeReceipt = null
            pendingText = editor.text.toString()
            view = null
        }
    }

    override fun setOnContentChanged(listener: (() -> Unit)?) {
        onContentChanged = listener
    }

    /** Direct access for the Android benchmark harness (typing via the editor's own input path). */
    val editorView: CodeEditor? get() = view

    override val lineCount: Int
        get() = view?.text?.lineCount ?: (pendingText.count { it == '\n' } + 1)

    override fun setDocument(document: EditorDocument) {
        pendingText = document.text
        suppressChangeCallback = true
        try {
            view?.setText(document.text)
        } finally {
            suppressChangeCallback = false
        }
    }

    override fun currentText(): String = view?.text?.toString() ?: pendingText

    override fun replaceText(range: EditorRange, text: String) {
        val v = view
        if (v == null) {
            pendingText = pendingText.replaceRange(range.start, range.end, text)
        } else {
            v.text.replace(range.start, range.end, text)
        }
    }

    override fun setDiagnostics(items: List<EditorDiagnostic>) {
        // MI-033: map to Sora DiagnosticsContainer. Not needed for the engine comparison.
    }

    override fun setTheme(theme: EditorTheme) {
        this.theme = theme
        view?.let(::applyTheme)
    }

    override fun currentSelection(): EditorRange? =
        view?.cursor?.let { EditorRange(it.left, it.right) }

    override fun undo(): Boolean {
        val v = view ?: return false
        if (!v.canUndo()) return false
        v.undo()
        return true
    }

    override fun redo(): Boolean {
        val v = view ?: return false
        if (!v.canRedo()) return false
        v.redo()
        return true
    }

    override fun scrollToLine(line: Int) {
        val v = view ?: return
        v.jumpToLine(line.coerceIn(0, v.text.lineCount - 1))
    }

    private fun applyTheme(editor: CodeEditor) {
        val colors = SyntaxColors.of(theme)
        val scheme = EditorColorScheme().apply {
            setColor(EditorColorScheme.WHOLE_BACKGROUND, colors.background.toArgb())
            setColor(EditorColorScheme.TEXT_NORMAL, colors.text.toArgb())
            setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, colors.gutterBackground.toArgb())
            setColor(EditorColorScheme.LINE_NUMBER, colors.gutterText.toArgb())
            setColor(EditorColorScheme.CURRENT_LINE, colors.currentLine.toArgb())
            TokenType.entries.forEach { type ->
                val id = SoraColorIds.of(type)
                if (id != EditorColorScheme.TEXT_NORMAL) setColor(id, colors.colorOf(type).toArgb())
            }
        }
        editor.colorScheme = scheme
    }
}
