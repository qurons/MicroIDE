package com.microide.feature.editor.essentials

/**
 * Line/offset mapping for the editor (MI-032 line numbers + cursor position). Offsets are UTF-16 char
 * indices (matching {@link com.microide.feature.editor.api.CodeEditorController}); lines/columns are 0-based.
 */
object LineIndex {

    fun lineCount(text: String): Int = text.count { it == '\n' } + 1

    /** 1-based labels for the gutter (e.g. ["1","2","3"]). */
    fun gutterLabels(text: String): List<String> = (1..lineCount(text)).map(Int::toString)

    fun offsetToLineCol(text: String, offset: Int): Pair<Int, Int> {
        val clamped = offset.coerceIn(0, text.length)
        var line = 0
        var col = 0
        for (i in 0 until clamped) {
            if (text[i] == '\n') {
                line++
                col = 0
            } else {
                col++
            }
        }
        return line to col
    }

    fun lineColToOffset(text: String, line: Int, col: Int): Int {
        var currentLine = 0
        var index = 0
        while (index < text.length && currentLine < line) {
            if (text[index] == '\n') currentLine++
            index++
        }
        return (index + col).coerceIn(0, text.length)
    }
}
