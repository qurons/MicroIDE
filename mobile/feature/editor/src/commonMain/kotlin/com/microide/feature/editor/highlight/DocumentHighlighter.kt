package com.microide.feature.editor.highlight

/**
 * Incremental document highlighter. On each call it reuses results for the unchanged prefix and — once the
 * lexer state converges — the unchanged suffix of the previous version, so a keystroke re-lexes only the
 * edited lines (plus any lines whose comment state changed).
 *
 * Not thread-safe; owned by one editor instance.
 */
class DocumentHighlighter {

    private var lines: List<String> = emptyList()
    private var results: List<LineTokens> = emptyList()

    /** Lines lexed by the most recent [highlight] call — exposed for tests and benchmarks. */
    var lastRelexedLineCount: Int = 0
        private set

    fun highlight(text: String): List<LineTokens> = highlightLines(text.split('\n'))

    fun highlightLines(newLines: List<String>): List<LineTokens> {
        val oldLines = lines
        val oldResults = results
        val maxCommon = minOf(oldLines.size, newLines.size)

        var prefix = 0
        while (prefix < maxCommon && oldLines[prefix] == newLines[prefix]) prefix++

        var suffix = 0
        while (suffix < maxCommon - prefix &&
            oldLines[oldLines.size - 1 - suffix] == newLines[newLines.size - 1 - suffix]
        ) {
            suffix++
        }

        val out = ArrayList<LineTokens>(newLines.size)
        var state = LexState.DEFAULT
        for (i in 0 until prefix) {
            out += oldResults[i]
            state = oldResults[i].endState
        }

        var relexed = 0
        val shift = oldLines.size - newLines.size
        var i = prefix
        while (i < newLines.size) {
            val oldIndex = i + shift
            if (i >= newLines.size - suffix && oldResults[oldIndex].startState == state) {
                // Identical line text and identical start state ⇒ identical tokens for the rest of the file.
                for (j in i until newLines.size) out += oldResults[j + shift]
                break
            }
            val lineTokens = CppLexer.tokenizeLine(newLines[i], state)
            out += lineTokens
            state = lineTokens.endState
            relexed++
            i++
        }

        lines = newLines
        results = out
        lastRelexedLineCount = relexed
        return out
    }

    fun clear() {
        lines = emptyList()
        results = emptyList()
        lastRelexedLineCount = 0
    }
}
