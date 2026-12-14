package com.microide.feature.editor.essentials

/**
 * Auto-indent for the editor (MI-032). When Enter is pressed at [caretOffset], the new line inherits the
 * current line's leading whitespace, plus one indent unit if the line opens a block with `{`. Pure so the
 * behaviour is unit-tested independent of the IME/keyboard.
 */
object AutoIndent {

    fun indentUnit(tabWidth: Int, useTabs: Boolean = false): String =
        if (useTabs) "\t" else " ".repeat(tabWidth.coerceAtLeast(0))

    fun indentFor(text: String, caretOffset: Int, tabWidth: Int, useTabs: Boolean = false): String {
        val caret = caretOffset.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', caret - 1) + 1
        val lineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd.coerceAtLeast(lineStart))
        val leading = line.takeWhile { it == ' ' || it == '\t' }
        val extra = if (line.trimEnd().endsWith("{")) indentUnit(tabWidth, useTabs) else ""
        return leading + extra
    }
}
