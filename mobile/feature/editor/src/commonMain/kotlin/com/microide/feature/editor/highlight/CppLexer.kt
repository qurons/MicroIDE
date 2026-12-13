package com.microide.feature.editor.highlight

/** Token categories for C/C++/Arduino highlighting (EDIT-FR-002). Whitespace is not emitted. */
enum class TokenType {
    KEYWORD, TYPE, PREPROCESSOR, ARDUINO_BUILTIN, FUNCTION, IDENTIFIER,
    NUMBER, STRING, CHAR, COMMENT, OPERATOR, PUNCTUATION,
}

/** Token inside one line: `[start, end)` are column offsets in that line. */
data class Token(val start: Int, val end: Int, val type: TokenType)

/** Lexer state carried from one line to the next. */
enum class LexState { DEFAULT, BLOCK_COMMENT }

class LineTokens(val tokens: List<Token>, val startState: LexState, val endState: LexState)

/**
 * Line-oriented C/C++ lexer. Each line is tokenised from the state the previous line ended in, which makes
 * incremental re-highlighting possible ([DocumentHighlighter]).
 *
 * Known limitations (acceptable for highlighting, not for parsing): raw string literals `R"(...)"`,
 * line-continuation `\` inside macros/strings, digraphs/trigraphs and user-defined literals are not modelled.
 */
object CppLexer {

    val keywords: Set<String> = setOf(
        "alignas", "alignof", "and", "asm", "auto", "break", "case", "catch", "class", "const", "constexpr",
        "const_cast", "continue", "decltype", "default", "delete", "do", "dynamic_cast", "else", "enum",
        "explicit", "export", "extern", "false", "final", "for", "friend", "goto", "if", "inline", "mutable",
        "namespace", "new", "noexcept", "not", "nullptr", "operator", "or", "override", "private",
        "protected", "public", "register", "reinterpret_cast", "return", "sizeof", "static",
        "static_assert", "static_cast", "struct", "switch", "template", "this", "throw", "true", "try",
        "typedef", "typeid", "typename", "union", "using", "virtual", "volatile", "while", "xor", "NULL",
    )

    val types: Set<String> = setOf(
        "void", "bool", "char", "short", "int", "long", "float", "double", "signed", "unsigned", "wchar_t",
        "char8_t", "char16_t", "char32_t", "size_t", "int8_t", "uint8_t", "int16_t", "uint16_t", "int32_t",
        "uint32_t", "int64_t", "uint64_t", "byte", "word", "boolean", "String",
    )

    val arduinoBuiltins: Set<String> = setOf(
        "setup", "loop", "pinMode", "digitalWrite", "digitalRead", "analogRead", "analogWrite",
        "analogReference", "delay", "delayMicroseconds", "millis", "micros", "Serial", "Serial1", "Wire",
        "SPI", "HIGH", "LOW", "INPUT", "OUTPUT", "INPUT_PULLUP", "LED_BUILTIN", "attachInterrupt",
        "detachInterrupt", "digitalPinToInterrupt", "tone", "noTone", "map", "constrain", "random",
        "randomSeed", "PROGMEM", "F",
    )

    private const val OPERATOR_CHARS = "+-*/%=&|^!~<>?:"
    private const val PUNCTUATION_CHARS = "{}[]();,."

    fun tokenizeLine(line: CharSequence, startState: LexState = LexState.DEFAULT): LineTokens {
        val tokens = ArrayList<Token>()
        val n = line.length
        var i = 0
        var state = startState

        if (state == LexState.BLOCK_COMMENT) {
            val close = indexOf(line, "*/", 0)
            if (close < 0) {
                if (n > 0) tokens += Token(0, n, TokenType.COMMENT)
                return LineTokens(tokens, startState, LexState.BLOCK_COMMENT)
            }
            tokens += Token(0, close + 2, TokenType.COMMENT)
            i = close + 2
            state = LexState.DEFAULT
        }

        var onlyWhitespaceSoFar = i == 0
        var includeDirective = false

        while (i < n) {
            val c = line[i]
            when {
                c.isWhitespace() -> {
                    i++
                    continue
                }

                c == '/' && i + 1 < n && line[i + 1] == '/' -> {
                    tokens += Token(i, n, TokenType.COMMENT)
                    i = n
                }

                c == '/' && i + 1 < n && line[i + 1] == '*' -> {
                    val close = indexOf(line, "*/", i + 2)
                    if (close < 0) {
                        tokens += Token(i, n, TokenType.COMMENT)
                        state = LexState.BLOCK_COMMENT
                        i = n
                    } else {
                        tokens += Token(i, close + 2, TokenType.COMMENT)
                        i = close + 2
                    }
                }

                c == '#' && onlyWhitespaceSoFar -> {
                    var j = i + 1
                    while (j < n && (line[j] == ' ' || line[j] == '\t')) j++
                    val nameStart = j
                    while (j < n && isIdentifierPart(line[j])) j++
                    tokens += Token(i, j, TokenType.PREPROCESSOR)
                    includeDirective = line.subSequence(nameStart, j).toString() == "include"
                    i = j
                }

                c == '<' && includeDirective -> {
                    val close = indexOf(line, ">", i + 1)
                    val end = if (close < 0) n else close + 1
                    tokens += Token(i, end, TokenType.STRING)
                    i = end
                }

                c == '"' -> {
                    val end = quotedEnd(line, i, '"')
                    tokens += Token(i, end, TokenType.STRING)
                    i = end
                }

                c == '\'' -> {
                    val end = quotedEnd(line, i, '\'')
                    tokens += Token(i, end, TokenType.CHAR)
                    i = end
                }

                c.isDigit() || (c == '.' && i + 1 < n && line[i + 1].isDigit()) -> {
                    val end = numberEnd(line, i)
                    tokens += Token(i, end, TokenType.NUMBER)
                    i = end
                }

                isIdentifierStart(c) -> {
                    var j = i + 1
                    while (j < n && isIdentifierPart(line[j])) j++
                    val word = line.subSequence(i, j).toString()
                    tokens += Token(i, j, classifyWord(word, line, j))
                    i = j
                }

                c in OPERATOR_CHARS -> {
                    var j = i + 1
                    while (j < n && j - i < 3 && line[j] in OPERATOR_CHARS && !startsComment(line, j)) j++
                    tokens += Token(i, j, TokenType.OPERATOR)
                    i = j
                }

                c in PUNCTUATION_CHARS -> {
                    tokens += Token(i, i + 1, TokenType.PUNCTUATION)
                    i++
                }

                else -> i++
            }
            onlyWhitespaceSoFar = false
        }
        return LineTokens(tokens, startState, state)
    }

    private fun classifyWord(word: String, line: CharSequence, end: Int): TokenType = when (word) {
        in keywords -> TokenType.KEYWORD
        in types -> TokenType.TYPE
        in arduinoBuiltins -> TokenType.ARDUINO_BUILTIN
        else -> if (nextNonSpace(line, end) == '(') TokenType.FUNCTION else TokenType.IDENTIFIER
    }

    private fun startsComment(line: CharSequence, i: Int): Boolean =
        line[i] == '/' && i + 1 < line.length && (line[i + 1] == '/' || line[i + 1] == '*')

    private fun quotedEnd(line: CharSequence, start: Int, quote: Char): Int {
        var j = start + 1
        while (j < line.length) {
            when (line[j]) {
                '\\' -> j += 2
                quote -> return j + 1
                else -> j++
            }
        }
        return line.length // unterminated literal: highlight to end of line
    }

    private fun numberEnd(line: CharSequence, start: Int): Int {
        val n = line.length
        var j = start
        if (line[j] == '0' && j + 1 < n && (line[j + 1] == 'x' || line[j + 1] == 'X')) {
            j += 2
            while (j < n && (line[j].isHexDigit() || line[j] == '\'')) j++
        } else if (line[j] == '0' && j + 1 < n && (line[j + 1] == 'b' || line[j + 1] == 'B')) {
            j += 2
            while (j < n && (line[j] == '0' || line[j] == '1' || line[j] == '\'')) j++
        } else {
            while (j < n && (line[j].isDigit() || line[j] == '.' || line[j] == '\'')) j++
            if (j < n && (line[j] == 'e' || line[j] == 'E')) {
                var k = j + 1
                if (k < n && (line[k] == '+' || line[k] == '-')) k++
                if (k < n && line[k].isDigit()) {
                    j = k
                    while (j < n && line[j].isDigit()) j++
                }
            }
        }
        while (j < n && line[j] in "uUlLfF") j++
        return j
    }

    private fun nextNonSpace(line: CharSequence, from: Int): Char? {
        var j = from
        while (j < line.length && (line[j] == ' ' || line[j] == '\t')) j++
        return if (j < line.length) line[j] else null
    }

    private fun indexOf(line: CharSequence, needle: String, from: Int): Int {
        var i = from
        val last = line.length - needle.length
        while (i <= last) {
            var k = 0
            while (k < needle.length && line[i + k] == needle[k]) k++
            if (k == needle.length) return i
            i++
        }
        return -1
    }

    private fun isIdentifierStart(c: Char) = c == '_' || c in 'a'..'z' || c in 'A'..'Z'
    private fun isIdentifierPart(c: Char) = isIdentifierStart(c) || c in '0'..'9'
    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
