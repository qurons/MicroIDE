package com.microide.feature.editor.api

/**
 * Editor adapter boundary (TAD §4.5, ADR-0006). Feature code talks to the editor only through this
 * interface, so the engine (Compose text field, Sora Editor, WebView...) can be replaced without touching
 * project, build or tab logic. All offsets are UTF-16 char indices into the document text.
 */
interface CodeEditorController {
    /** Number of lines in the current document (≥ 1; an empty document has one line). */
    val lineCount: Int

    fun setDocument(document: EditorDocument)

    /** Snapshot of the current text. O(n) — do not call per frame. */
    fun currentText(): String

    fun replaceText(range: EditorRange, text: String)

    fun setDiagnostics(items: List<EditorDiagnostic>)

    fun setTheme(theme: EditorTheme)

    fun currentSelection(): EditorRange?

    /** @return true if an edit was undone. */
    fun undo(): Boolean

    /** @return true if an edit was redone. */
    fun redo(): Boolean

    /** Scrolls so that zero-based [line] is visible. */
    fun scrollToLine(line: Int)

    /** Optional live callback fired when the user edits text directly inside the native editor view. */
    fun setOnContentChanged(listener: (() -> Unit)?) {}
}

data class EditorDocument(
    val path: String,
    val text: String,
    val language: EditorLanguage = EditorLanguage.fromPath(path),
)

enum class EditorLanguage {
    CPP, PLAIN;

    companion object {
        private val cppExtensions = setOf("ino", "c", "cc", "cpp", "cxx", "h", "hh", "hpp", "hxx")

        fun fromPath(path: String): EditorLanguage =
            if (path.substringAfterLast('.', "").lowercase() in cppExtensions) CPP else PLAIN
    }
}

/** Half-open range `[start, end)`. */
data class EditorRange(val start: Int, val end: Int) {
    init {
        require(start in 0..end) { "Invalid range [$start, $end)" }
    }

    val length: Int get() = end - start
    val isCollapsed: Boolean get() = start == end
}

enum class DiagnosticSeverity { ERROR, WARNING, INFO }

data class EditorDiagnostic(val range: EditorRange, val severity: DiagnosticSeverity, val message: String)

enum class EditorTheme { LIGHT, DARK }
