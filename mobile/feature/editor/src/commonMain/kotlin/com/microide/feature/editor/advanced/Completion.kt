package com.microide.feature.editor.advanced

import com.microide.feature.editor.highlight.CppLexer

enum class CompletionKind { KEYWORD, TYPE, FUNCTION, VARIABLE, SNIPPET }

/** A completion suggestion (MI-033). */
data class CompletionItem(val label: String, val insertText: String, val detail: String = "", val kind: CompletionKind)

/** Input to completion: full text + caret offset; [prefix] is the identifier being typed. */
data class CompletionContext(val text: String, val caretOffset: Int) {
    fun prefix(): String {
        val end = caretOffset.coerceIn(0, text.length)
        var i = end
        while (i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '_')) i--
        return text.substring(i, end)
    }
}

/**
 * Completion provider abstraction (MI-033 acceptance: "Completion/diagnostics provider abstraction mavjud").
 * The editor UI depends only on this, so keyword, symbol-index, or an external LSP-backed provider can be
 * composed without touching the editor core.
 */
interface CompletionProvider {
    suspend fun complete(context: CompletionContext): List<CompletionItem>
}

class KeywordCompletionProvider : CompletionProvider {
    override suspend fun complete(context: CompletionContext): List<CompletionItem> {
        val prefix = context.prefix()
        if (prefix.isEmpty()) return emptyList()
        val items = mutableListOf<CompletionItem>()
        CppLexer.keywords.filter { it.startsWith(prefix) }.forEach { items.add(CompletionItem(it, it, "keyword", CompletionKind.KEYWORD)) }
        CppLexer.types.filter { it.startsWith(prefix) }.forEach { items.add(CompletionItem(it, it, "type", CompletionKind.TYPE)) }
        CppLexer.arduinoBuiltins.filter { it.startsWith(prefix) }.forEach { items.add(CompletionItem(it, it, "arduino", CompletionKind.FUNCTION)) }
        return items.sortedBy { it.label }
    }
}

/** Completes from a lazily-supplied list of project symbols (see {@link SymbolIndex}). */
class SymbolCompletionProvider(private val symbols: () -> List<String>) : CompletionProvider {
    override suspend fun complete(context: CompletionContext): List<CompletionItem> {
        val prefix = context.prefix()
        if (prefix.isEmpty()) return emptyList()
        return symbols().distinct().filter { it.startsWith(prefix) }.map { CompletionItem(it, it, "symbol", CompletionKind.VARIABLE) }
    }
}

class CompositeCompletionProvider(private val providers: List<CompletionProvider>) : CompletionProvider {
    override suspend fun complete(context: CompletionContext): List<CompletionItem> =
        providers.flatMap { it.complete(context) }.distinctBy { it.label }.sortedBy { it.label }
}
