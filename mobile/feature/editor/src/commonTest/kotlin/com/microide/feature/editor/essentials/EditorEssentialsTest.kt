package com.microide.feature.editor.essentials

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EditorEssentialsTest {

    @Test
    fun lineIndexBasics() {
        assertEquals(3, LineIndex.lineCount("a\nb\nc"))
        assertEquals(listOf("1", "2", "3"), LineIndex.gutterLabels("a\nb\nc"))
        assertEquals(1 to 1, LineIndex.offsetToLineCol("ab\ncd", 4))
        assertEquals(4, LineIndex.lineColToOffset("ab\ncd", 1, 1))
        assertEquals(0 to 0, LineIndex.offsetToLineCol("abc", 0))
    }

    @Test
    fun autoIndentCopiesLeadingAndAddsBlockIndent() {
        // caret at end of a line that opens a block -> leading + one indent unit
        assertEquals("    ", AutoIndent.indentFor("void setup(){", 13, 4))
        // caret at the end of an already-indented line without a trailing '{' -> keep its leading whitespace
        assertEquals("  ", AutoIndent.indentFor("  int x;\n", 8, 4))
        assertEquals("\t", AutoIndent.indentFor("if (x){", 7, 4, useTabs = true))
    }

    @Test
    fun findReplaceCountsAndReplaces() {
        assertEquals(2, FindReplace.findAll("foo bar foo", "foo").size)
        val (replaced, count) = FindReplace.replaceAll("foo bar foo", "foo", "X")
        assertEquals("X bar X", replaced)
        assertEquals(2, count)
        assertEquals(2, FindReplace.findAll("Foo foo", "foo", caseSensitive = false).size)
        assertEquals(0, FindReplace.findAll("abc", "z").size)
        val (first, firstCount) = FindReplace.replaceFirst("foo foo", "foo", "X")
        assertEquals("X foo", first)
        assertEquals(1, firstCount)
    }

    @Test
    fun bracketMatching() {
        assertEquals(1, BracketMatcher.match("{}", 0))
        assertEquals(6, BracketMatcher.match("(a(b)c)", 0))
        assertEquals(0, BracketMatcher.match("(a(b)c)", 6))
        assertNull(BracketMatcher.match("(", 0)) // unbalanced
        assertNull(BracketMatcher.match("abc", 0)) // not a bracket
    }

    @Test
    fun tabExpansionAlignsToTabStops() {
        assertEquals("    x", Tabs.expandTabs("\tx", 4))
        assertEquals("a   b", Tabs.expandTabs("a\tb", 4))
        assertEquals("no tabs", Tabs.expandTabs("no tabs", 4))
    }
}
