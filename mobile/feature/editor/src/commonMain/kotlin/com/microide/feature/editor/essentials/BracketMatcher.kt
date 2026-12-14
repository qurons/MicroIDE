package com.microide.feature.editor.essentials

/**
 * Bracket matching for the editor (MI-032). Given a caret offset on a bracket, returns the index of its
 * matching bracket using depth counting, or null if the caret is not on a bracket / the pair is unbalanced.
 */
object BracketMatcher {

    private val openToClose = mapOf('(' to ')', '{' to '}', '[' to ']')
    private val closeToOpen = mapOf(')' to '(', '}' to '{', ']' to '[')

    fun match(text: String, offset: Int): Int? {
        if (offset !in text.indices) return null
        val c = text[offset]
        return when {
            openToClose.containsKey(c) -> scanForward(text, offset, c, openToClose.getValue(c))
            closeToOpen.containsKey(c) -> scanBackward(text, offset, c, closeToOpen.getValue(c))
            else -> null
        }
    }

    private fun scanForward(text: String, start: Int, open: Char, close: Char): Int? {
        var depth = 0
        for (i in start until text.length) {
            when (text[i]) {
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }

    private fun scanBackward(text: String, start: Int, close: Char, open: Char): Int? {
        var depth = 0
        for (i in start downTo 0) {
            when (text[i]) {
                close -> depth++
                open -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }
}
