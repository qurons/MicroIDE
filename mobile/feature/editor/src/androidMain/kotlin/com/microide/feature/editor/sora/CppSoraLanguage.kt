package com.microide.feature.editor.sora

import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import com.microide.feature.editor.highlight.CppLexer
import com.microide.feature.editor.highlight.LexState
import com.microide.feature.editor.highlight.TokenType

/**
 * Sora [io.github.rosemoe.sora.lang.Language] backed by the shared [CppLexer], so both MI-030 candidates
 * highlight with identical rules and the benchmark compares the editor engines, not the tokenizers.
 * Sora runs [SimpleAnalyzeManager.analyze] on its own background thread.
 */
internal class CppSoraLanguage : EmptyLanguage() {
    private val analyzer = CppAnalyzeManager()
    override fun getAnalyzeManager(): AnalyzeManager = analyzer
    override fun useTab(): Boolean = false
}

private class CppAnalyzeManager : SimpleAnalyzeManager<Unit>() {

    override fun analyze(text: StringBuilder, delegate: Delegate<Unit>): Styles {
        val builder = MappedSpans.Builder(1024)
        val normal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)
        var state = LexState.DEFAULT
        var line = 0
        var lineStart = 0
        val length = text.length
        while (lineStart <= length && !delegate.isCancelled) {
            var lineEnd = text.indexOf("\n", lineStart)
            if (lineEnd < 0) lineEnd = length
            val result = CppLexer.tokenizeLine(text.subSequence(lineStart, lineEnd), state)
            builder.addIfNeeded(line, 0, normal)
            for (token in result.tokens) {
                builder.addIfNeeded(line, token.start, TextStyle.makeStyle(SoraColorIds.of(token.type)))
                builder.addIfNeeded(line, token.end, normal)
            }
            state = result.endState
            line++
            lineStart = lineEnd + 1
        }
        builder.determine(maxOf(0, line - 1))
        return Styles(builder.build())
    }
}

/** Maps shared token types onto Sora's built-in color slots (colors themselves come from SyntaxColors). */
internal object SoraColorIds {
    fun of(type: TokenType): Int = when (type) {
        TokenType.KEYWORD -> EditorColorScheme.KEYWORD
        TokenType.TYPE -> EditorColorScheme.IDENTIFIER_VAR
        TokenType.PREPROCESSOR -> EditorColorScheme.ANNOTATION
        TokenType.ARDUINO_BUILTIN -> EditorColorScheme.HTML_TAG
        TokenType.FUNCTION -> EditorColorScheme.FUNCTION_NAME
        TokenType.NUMBER -> EditorColorScheme.ATTRIBUTE_NAME
        TokenType.STRING, TokenType.CHAR -> EditorColorScheme.LITERAL
        TokenType.COMMENT -> EditorColorScheme.COMMENT
        TokenType.OPERATOR -> EditorColorScheme.OPERATOR
        TokenType.IDENTIFIER, TokenType.PUNCTUATION -> EditorColorScheme.TEXT_NORMAL
    }
}
