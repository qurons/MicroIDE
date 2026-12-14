package com.microide.feature.editor.advanced

import com.microide.feature.editor.highlight.CppLexer
import com.microide.feature.editor.highlight.LexState
import com.microide.feature.editor.highlight.TokenType

enum class SymbolKind { FUNCTION, VARIABLE }

/** A navigable symbol with its 0-based line (MI-033 symbol navigation feasibility). */
data class Symbol(val name: String, val kind: SymbolKind, val line: Int)

/**
 * Extracts symbols from C/C++ source using {@link CppLexer}: a function is an identifier immediately followed
 * by `(`; a typed declaration (`int x;`) is a variable. Heuristic (not a full parser) — sufficient to drive a
 * symbol list / "go to symbol" and to feed {@link SymbolCompletionProvider}.
 */
object SymbolIndex {

    private val declarationTypes = setOf(TokenType.TYPE, TokenType.KEYWORD)
    private val nameTypes = setOf(TokenType.IDENTIFIER, TokenType.FUNCTION, TokenType.ARDUINO_BUILTIN)

    fun from(text: String): List<Symbol> {
        val symbols = ArrayList<Symbol>()
        var state = LexState.DEFAULT
        text.split("\n").forEachIndexed { lineIndex, line ->
            val lineTokens = CppLexer.tokenizeLine(line, state)
            state = lineTokens.endState
            val tokens = lineTokens.tokens
            for (i in tokens.indices) {
                val token = tokens[i]
                if (token.type !in nameTypes) continue
                val name = line.substring(token.start, token.end)
                if (name.isEmpty()) continue
                val next = tokens.getOrNull(i + 1)
                val nextWord = next?.let { line.substring(it.start, it.end) }
                when {
                    nextWord == "(" -> symbols.add(Symbol(name, SymbolKind.FUNCTION, lineIndex))
                    i > 0 && tokens[i - 1].type in declarationTypes &&
                        (nextWord == ";" || nextWord == "=" || nextWord == ",") ->
                        symbols.add(Symbol(name, SymbolKind.VARIABLE, lineIndex))
                }
            }
        }
        return symbols
    }

    fun names(text: String): List<String> = from(text).map { it.name }.distinct()
}
