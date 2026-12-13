package com.microide.feature.editor.highlight

import kotlin.test.Test
import kotlin.test.assertEquals

class CppLexerTest {

    private fun lex(line: String, state: LexState = LexState.DEFAULT) = CppLexer.tokenizeLine(line, state)

    private fun types(line: String) = lex(line).tokens.map { line.substring(it.start, it.end) to it.type }

    @Test
    fun classifiesKeywordsTypesBuiltinsAndFunctions() {
        assertEquals(
            listOf(
                "void" to TokenType.TYPE,
                "blink" to TokenType.FUNCTION,
                "(" to TokenType.PUNCTUATION,
                "uint8_t" to TokenType.TYPE,
                "pin" to TokenType.IDENTIFIER,
                ")" to TokenType.PUNCTUATION,
                "{" to TokenType.PUNCTUATION,
                "return" to TokenType.KEYWORD,
                ";" to TokenType.PUNCTUATION,
                "}" to TokenType.PUNCTUATION,
            ),
            types("void blink(uint8_t pin) { return; }"),
        )
        assertEquals(TokenType.ARDUINO_BUILTIN, lex("digitalWrite(LED_BUILTIN, HIGH);").tokens[0].type)
        assertEquals(TokenType.FUNCTION, lex("foo (1)").tokens[0].type)
    }

    @Test
    fun preprocessorAndIncludePath() {
        assertEquals(
            listOf("#include" to TokenType.PREPROCESSOR, "<Arduino.h>" to TokenType.STRING),
            types("#include <Arduino.h>"),
        )
        assertEquals("#  define" to TokenType.PREPROCESSOR, types("  #  define X 1").first())
        // '#' not at line start is not a directive; '<' outside #include is an operator.
        assertEquals(TokenType.OPERATOR, lex("a < b").tokens[1].type)
    }

    @Test
    fun stringsAndCharsWithEscapes() {
        assertEquals(
            listOf("\"a\\\"b\"" to TokenType.STRING, ";" to TokenType.PUNCTUATION),
            types("\"a\\\"b\";"),
        )
        assertEquals(listOf("'\\n'" to TokenType.CHAR), types("'\\n'"))
        assertEquals(listOf("\"open" to TokenType.STRING), types("\"open"))
    }

    @Test
    fun numberLiterals() {
        listOf("42", "0x1F", "0b1010", "3.5f", "1e3", "115200UL", ".5", "1'000'000").forEach { n ->
            assertEquals(listOf(n to TokenType.NUMBER), types(n), n)
        }
    }

    @Test
    fun lineAndBlockComments() {
        assertEquals(listOf("x" to TokenType.IDENTIFIER, "// c" to TokenType.COMMENT), types("x // c"))
        assertEquals(
            listOf("/* a */" to TokenType.COMMENT, "y" to TokenType.IDENTIFIER),
            types("/* a */ y"),
        )
        assertEquals(TokenType.OPERATOR, lex("a/b").tokens[1].type)
        assertEquals(TokenType.COMMENT, lex("a+/*x*/b").tokens[2].type)
    }

    @Test
    fun blockCommentStateCarriesAcrossLines() {
        val first = lex("int a; /* start")
        assertEquals(LexState.BLOCK_COMMENT, first.endState)

        val middle = lex("still comment", first.endState)
        assertEquals(listOf(Token(0, 13, TokenType.COMMENT)), middle.tokens)
        assertEquals(LexState.BLOCK_COMMENT, middle.endState)

        val last = lex("end */ int b;", middle.endState)
        assertEquals(Token(0, 6, TokenType.COMMENT), last.tokens.first())
        assertEquals(TokenType.TYPE, last.tokens[1].type)
        assertEquals(LexState.DEFAULT, last.endState)
    }

    @Test
    fun emptyLinesAndUnknownCharacters() {
        assertEquals(emptyList(), lex("").tokens)
        assertEquals(LexState.BLOCK_COMMENT, lex("", LexState.BLOCK_COMMENT).endState)
        assertEquals(listOf("x" to TokenType.IDENTIFIER), types("@ x §"))
    }

    @Test
    fun tokensAreOrderedAndNonOverlapping() {
        val text = SampleSourcesFixture.text
        var state = LexState.DEFAULT
        text.split('\n').forEach { line ->
            val result = lex(line, state)
            var previousEnd = 0
            result.tokens.forEach { t ->
                check(t.start >= previousEnd && t.end > t.start && t.end <= line.length) { "Bad token $t in '$line'" }
                previousEnd = t.end
            }
            state = result.endState
        }
    }
}

private object SampleSourcesFixture {
    val text = com.microide.feature.editor.lab.SampleSources.generate(400)
}
