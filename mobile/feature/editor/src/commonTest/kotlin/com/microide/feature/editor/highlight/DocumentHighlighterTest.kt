package com.microide.feature.editor.highlight

import com.microide.feature.editor.lab.SampleSources
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocumentHighlighterTest {

    /** Reference: full non-incremental lexing. */
    private fun fullLex(text: String): List<List<Token>> {
        var state = LexState.DEFAULT
        return text.split('\n').map { line ->
            CppLexer.tokenizeLine(line, state).also { state = it.endState }.tokens
        }
    }

    private fun assertMatchesFull(highlighter: DocumentHighlighter, text: String) {
        assertEquals(fullLex(text), highlighter.highlight(text).map { it.tokens })
    }

    @Test
    fun firstPassLexesEveryLine() {
        val h = DocumentHighlighter()
        val text = SampleSources.generate(200)
        assertMatchesFull(h, text)
        assertEquals(200, h.lastRelexedLineCount)
    }

    @Test
    fun typingInOneLineRelexesOnlyThatLine() {
        val h = DocumentHighlighter()
        val lines = SampleSources.generate(1_000).split('\n').toMutableList()
        h.highlight(lines.joinToString("\n"))

        lines[500] = lines[500] + " int added;"
        assertMatchesFull(h, lines.joinToString("\n"))
        assertEquals(1, h.lastRelexedLineCount)
    }

    @Test
    fun insertingAndDeletingLinesKeepsResultsCorrect() {
        val h = DocumentHighlighter()
        val lines = SampleSources.generate(300).split('\n').toMutableList()
        h.highlight(lines.joinToString("\n"))

        lines.add(150, "int inserted = 0x10;")
        assertMatchesFull(h, lines.joinToString("\n"))
        assertTrue(h.lastRelexedLineCount <= 2, "relexed ${h.lastRelexedLineCount}")

        lines.removeAt(10)
        assertMatchesFull(h, lines.joinToString("\n"))
    }

    @Test
    fun openingBlockCommentRelexesFollowingLinesUntilClosed() {
        val h = DocumentHighlighter()
        val lines = MutableList(100) { "int v$it = $it;" }
        h.highlight(lines.joinToString("\n"))

        lines[10] = "/* opened"
        assertMatchesFull(h, lines.joinToString("\n"))
        assertEquals(90, h.lastRelexedLineCount) // everything after is now comment

        lines[20] = "closed */"
        assertMatchesFull(h, lines.joinToString("\n"))
        assertTrue(h.lastRelexedLineCount < 90)
    }

    @Test
    fun handlesEmptyDocumentAndClear() {
        val h = DocumentHighlighter()
        assertEquals(1, h.highlight("").size)
        h.clear()
        assertMatchesFull(h, "a\nb")
    }
}
