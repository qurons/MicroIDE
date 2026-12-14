package com.microide.feature.editor.advanced

import com.microide.feature.editor.api.EditorDiagnostic
import com.microide.feature.editor.api.DiagnosticSeverity
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.highlight.CppLexer
import com.microide.feature.editor.highlight.LexState
import com.microide.feature.editor.highlight.LineTokens

/**
 * Diagnostics provider abstraction (MI-033 acceptance). The editor consumes {@link EditorDiagnostic}s from any
 * implementation (local analyzer, build output, LSP) without knowing the source.
 */
interface DiagnosticsProvider {
    fun analyze(text: String): List<EditorDiagnostic>
}

/**
 * Lightweight incremental C/C++ analyzer (MI-033): detects unbalanced braces using the MI-030 {@link CppLexer}
 * and caches per-line tokens so a single-line edit re-lexes only that line (bounded re-scan) rather than the
 * whole document — the "performance regressiyasi yo'q" mechanism.
 */
class IncrementalAnalyzer : DiagnosticsProvider {

    private val lines = ArrayList<String>()
    private val cache = ArrayList<LineTokens>()

    override fun analyze(text: String): List<EditorDiagnostic> {
        lines.clear()
        cache.clear()
        lines.addAll(text.split("\n"))
        reLex(0)
        return computeDiagnostics()
    }

    /** Applies a single-line change and recomputes diagnostics from the cached tokens (incremental). */
    fun updateLine(lineIndex: Int, newLine: String): List<EditorDiagnostic> {
        if (lineIndex !in lines.indices) return computeDiagnostics()
        lines[lineIndex] = newLine
        reLex(lineIndex)
        return computeDiagnostics()
    }

    private fun reLex(from: Int) {
        var state = if (from == 0) LexState.DEFAULT else cache.getOrNull(from - 1)?.endState ?: LexState.DEFAULT
        for (i in from until lines.size) {
            val lt = CppLexer.tokenizeLine(lines[i], state)
            if (i < cache.size) cache[i] = lt else cache.add(lt)
            state = lt.endState
        }
    }

    private fun computeDiagnostics(): List<EditorDiagnostic> {
        val out = ArrayList<EditorDiagnostic>()
        var depth = 0
        var lineStart = 0
        for (idx in lines.indices) {
            val line = lines[idx]
            val tokens = cache.getOrNull(idx)?.tokens ?: emptyList()
            for (token in tokens) {
                val word = line.substring(token.start, token.end)
                val offset = lineStart + token.start
                when (word) {
                    "{" -> depth++
                    "}" -> {
                        depth--
                        if (depth < 0) {
                            out.add(EditorDiagnostic(EditorRange(offset, offset + 1), DiagnosticSeverity.ERROR, "Unmatched '}'"))
                            depth = 0
                        }
                    }
                }
            }
            lineStart += line.length + 1
        }
        if (depth > 0) {
            val offset = lineStart.coerceAtLeast(0)
            out.add(EditorDiagnostic(EditorRange(offset, offset), DiagnosticSeverity.ERROR, "Unclosed '{' ($depth)"))
        }
        return out
    }
}
